# Code Review — backend „Typer" (fantasy-football)

> ⚠️ **ARCHIWUM, nie lista zadań.** Wszystko, co niżej opisano jako problem, zostało
> naprawione — rate-limit, CORS, lost-update na punktach i blokada optymistyczna mają
> dziś swoje akapity w `CLAUDE.md`. Ten plik zostaje jako zapis stanu z dnia audytu
> i uzasadnień, które z niego wynikły. **Co jest otwarte, mówi wyłącznie `todo.md`.**

> Audyt wykonany na gałęzi `master` (commit `039068d`). Zakres: cały moduł
> backendowy (Spring Boot 4.1 / Spring Modulith / Java 25). Przeanalizowano
> warstwę bezpieczeństwa, auth, rdzeń typowania, scoring, sync z API-Football,
> schemat bazy i konfigurację. Mock API-Football potraktowano pobocznie.

---

## Podsumowanie wykonawcze

Kod jest **dojrzały jak na etap MVP** i wyraźnie prowadzony z myślą o architekturze:
granice modułów są egzekwowane testem Modulith, komunikacja między modułami idzie
przez publiczne API i zdarzenia, a nie po tabelach. Warstwa domenowa (encje z
fabrykami, brak setterów, enkapsulacja) i reguły scoringu są czyste i dobrze
przetestowane jednostkowo + E2E na Testcontainers. To nie jest tutorialowy CRUD —
widać przemyślane decyzje (dual scoring, idempotencja, forward-compat na kursy).

Największe ryzyka są **operacyjne, nie strukturalne**: (1) brak jakiegokolwiek
rate-limitingu i ochrony przed enumeracją kont / brute-force na `/api/auth/*`,
mimo że dokumentacja go zapowiada; (2) możliwy **lost-update na `User.points`**
przy równoległym rozliczaniu wielu meczów tego samego usera; (3) brak konfiguracji
CORS przy zapowiadanych klientach web/mobile; (4) brak blokady optymistycznej
(`@Version`) na encjach zapisywanych przez współbieżne procesy sync. Żaden z tych
problemów nie jest architektonicznie trudny do naprawienia — to raczej „ostatnia
mila" przed produkcją. Testy pokrywają logikę domenową bardzo dobrze, ale warstwa
sync i orkiestracja auth pozostają w praktyce nietestowane.

## Ocena ogólna (1–10)

| Obszar          | Ocena | Uzasadnienie w skrócie |
|-----------------|:-----:|------------------------|
| Architektura    | **9** | Wzorcowy modulith; jasne granice, porty/adaptery, zero cross-module FK. |
| Bezpieczeństwo  | **6** | Solidny fundament (resource server, hasła poza systemem), ale brak rate-limit, CORS, enumeracja kont. |
| Jakość kodu     | **8** | Czytelny, spójny, mały dług; drobne code smells i duplikacje. |
| Testy           | **7** | Świetne unit + E2E rdzenia; luka w sync/scheduling i web-auth. |

---

## Problemy krytyczne

### K1. Brak rate-limitingu i ochrony przed brute-force/enumeracją na `/api/auth/**` — **Wysoki**
**Pliki:** `config/SecurityConfig.java:27`, `users/internal/web/AuthController.java`,
`users/internal/AuthService.java:22-41`.

Endpointy `/api/auth/register`, `/login`, `/refresh` są `permitAll` i nie mają
żadnego throttlingu. `CLAUDE.md` §3 deklaruje Redis „rate-limit", ale w kodzie nie
ma go nigdzie (`grep` po `RateLimit`/`Bucket` = tylko klasa wyjątku z API-Football).
Konsekwencje:
- **Brute-force haseł** przez `/login` bez limitu prób (Keycloak może mieć własny
  brute-force detection, ale backend go nie wymusza ani nie konfiguruje w realmie w repo).
- **Enumeracja kont**: `AuthService.register` rozróżnia komunikaty
  `"Email is already in use"` vs `"Login is already in use"` (linie 24, 27) — atakujący
  jednym żądaniem ustala, czy dany e-mail/login istnieje. Klasyczny user-enumeration.

**Dlaczego to problem:** aplikacja typerska z rankingami i (post-MVP) walutą jest
celem przejęć kont; nielimitowany `/login` + enumeracja to gotowy scenariusz.

**Sugestia naprawy:**
- Wprowadź filtr rate-limit na `/api/auth/**` (np. Bucket4j na Redisie — pasuje do
  już obecnego `spring-boot-starter-data-redis`), per IP + per login.
- Ujednolić komunikat konfliktu do neutralnego `"Email or login is already in use"`
  (Keycloak i tak zwraca 409 bez rozróżnienia — patrz `KeycloakIdentityProvider:51`).
- Włączyć brute-force protection w realmie Keycloak i dodać to do checklisty §9.

### K2. Możliwy lost-update na `User.points` przy współbieżnym rozliczaniu — **Wysoki**
**Pliki:** `predictions/internal/PredictionScoringApiImpl.java:49-68`,
`users/internal/PointsSyncListener.java:19-29`, `scoring/internal/FixtureResolutionListener.java`.

`applyOutcomes` liczy **absolutny total** usera `sumGlobalPointsByUserId(userId)` w swojej
transakcji i publikuje `UserPointsRecalculatedEvent(total, calculatedAt)`. Listener w
`users` aplikuje wartość tylko gdy `calculatedAt` jest ściśle nowszy (wartownik).

Scenariusz wyścigu: mecze A i B tego samego usera kończą się blisko siebie →
`FixtureResolutionListener` (to `@ApplicationModuleListener` = async) może rozliczać je
**równolegle** na dwóch wątkach. Jeśli transakcja dla B policzy sumę **zanim** commit A
stanie się widoczny (READ_COMMITTED), total dla B nie uwzględni punktów z A — a mimo to
dostanie **nowszy** `calculatedAt`. Wartownik w listenerze przepuści B i **nadpisze**
poprawny total, gubiąc punkty z A na stałe (nic nie retriggeruje przeliczenia).

**Dlaczego to problem:** cicha utrata punktów = rozjazd rankingu, praktycznie
niewykrywalny bez audytu. To dokładnie ta klasa błędów, którą „absolutny total +
wartownik" miał eliminować, ale nie eliminuje przy współbieżności per-user.

**Sugestia naprawy (jedna z):**
- Policz total **w listenerze `users`**, nie w `predictions` — listener czyta świeżo
  zcommitowaną sumę już po commitcie źródłowej transakcji (event chudy niesie tylko
  `userId` + `calculatedAt`; total dolicz po stronie konsumenta z własnego portu),
  albo
- Serializuj przeliczanie per user (np. `SELECT ... FOR UPDATE` na wierszu `users`
  w listenerze, lub pesymistyczny zamek per `userId`), albo
- W `users` rób `UPDATE users SET points = :total WHERE id=:id AND (points_calculated_at
  IS NULL OR points_calculated_at < :calculatedAt)` **plus** okresowy job rekoncyliacyjny.

### K3. Brak konfiguracji CORS — **Wysoki (funkcjonalny)**
**Plik:** `config/SecurityConfig.java` (brak `.cors(...)`), brak `CorsConfigurationSource`.

Deklarowani klienci to web (React) i mobile (RN/Expo). Przeglądarkowy front na innym
originie **nie wywoła** chronionych endpointów — brak `Access-Control-Allow-Origin`
i brak obsługi preflight `OPTIONS`. Mobile (natywny) nie podlega CORS, ale web tak.

**Dlaczego to problem:** to nie jest „nice to have" — bez tego web-klient nie działa,
a łatwo to przeoczyć do integracji frontu.

**Sugestia naprawy:** dodać `CorsConfigurationSource` z whitelistą originów przez
zmienną środowiskową (`app.cors.allowed-origins`), podpiąć `.cors(Customizer.withDefaults())`
w `SecurityConfig`. Domyślnie pusto/lokalny origin; prod przez env.

---

## Problemy techniczne (wg modułów/warstw)

### Bezpieczeństwo / auth (`users`, `config`)

**T1 — Kompensacja rejestracji może cicho osierocić tożsamość — Średni.**
`AuthService.register:32-38`: gdy `userRepository.save` rzuci, wołany jest
`identityProvider.deleteUser`, który (`KeycloakIdentityProvider:82-93`) łapie *każdy*
`RuntimeException` i tylko loguje. Jeśli delete padnie → user istnieje w Keycloak, ale
nie u nas; przy ponownej rejestracji dostanie 409 z KC, a lokalnie go nie ma → user
zablokowany. **Fix:** przy nieudanej kompensacji zapisać „do posprzątania" (outbox/flaga)
albo przynajmniej podnieść alarm metryką, nie tylko `log.error`.

**T2 — Auto-login po rejestracji: 3 zdalne wywołania bez idempotencji — Średni.**
`register` robi `createUser` → `save` → `authenticate` (3 round-tripy do KC/DB, poza
transakcją — słusznie). Ale jeśli `authenticate` padnie po udanym `save`, klient
dostaje błąd mimo że konto **powstało**. Znany kompromis (user zaloguje się ręcznie),
warto zwrócić wtedy 201 z informacją „zarejestrowano, zaloguj się", a nie błąd 5xx.

**T3 — `actuator/health` szczegóły dla dowolnego zalogowanego — Niski.**
`application.yaml`: `show-details: when_authorized`, a autoryzacja to tylko
*authenticated* (brak ról admin). Każdy user zobaczy szczegóły health (stan DB/Redis).
**Fix:** ograniczyć do roli/`management.endpoint.health.roles` albo `never` na prodzie.

**T4 — Walidacja hasła tylko długościowa, literówki w komunikatach — Niski.**
`RegisterRequest.java:20-23`: `@Size(min=8,max=100)` bez polityki złożoności (poleganie
na realmie KC, który w repo nie jest wersjonowany). Komunikaty: literówka `"cannot bo null"`
POPRAWIONA (2026-07-06); zostaje mylące `"... cannot be null"` przy `@NotBlank` (blank ≠
null). **Fix:** dopracować komunikaty, a politykę hasła świadomie oddelegować do KC
i to udokumentować.

**T5 — Swagger/`v3/api-docs` `permitAll` domyślnie — Niski.**
`SecurityConfig:26`. Dokumentacja mówi „wyłącz na prodzie env-em", ale default = odsłonięte.
Rozważ profilowe wyłączenie zamiast polegać na ręcznym ustawieniu zmiennej.

**Dobra robota (bezpieczeństwo):** hasła nie są przechowywane; backend to czysty resource
server walidujący JWT przez `issuer-uri`; podział endpointów public/user-scoped jest
precyzyjny i **przetestowany** (`SecurityRulesTest`). Pułapka matcherów `/api/fixtures/*`
(1 segment public) vs `/api/fixtures/*/my-prediction` (2 segmenty → authenticated) jest
poprawnie rozegrana, a `PUT .../prediction` jest chroniony, bo reguły `permitAll` dotyczą
wyłącznie `GET`. Interceptor logujący API-Football **nigdy nie loguje klucza** (tylko
rate-limit) — wzorowo.

### Predictions / scoring

**T6 — Brak walidacji spójności strzelec↔drużyna i CARDS w warstwie zapisu — Średni.**
`PredictionCommandService.validatePlayers:54-61` sprawdza tylko, że gracz jest w
*którymkolwiek* z dwóch składów (`squadPlayerApiIds` łączy oba zespoły). To zgodne z
opisem, ale nie ma walidacji górnej granicy goli (np. „999:0" przejdzie — `@PositiveOrZero`
bez `@Max`). **Fix:** dodać rozsądny `@Max` na `homeGoals/awayGoals` w
`SavePredictionRequest` (obrona przed absurdalnymi/atakującymi danymi w kolumnie INTEGER).

**T7 — Duplikacja definicji „scoring goal" (encja vs JPQL) — Średni (spójność).**
`FixtureEvent.isScoringGoal()` (linia 83) wyklucza `Own Goal`/`Missed Penalty`; ta sama
reguła jest **powielona jako string** w `FixtureEventRepository.countSeasonGoalsByPlayer`
(`e.type='Goal' and detail not in ('Own Goal','Missed Penalty')`). Dwa źródła prawdy dla
tej samej reguły domenowej — rozjadą się przy zmianie (np. dojdzie „Penalty Shootout").
**Fix:** trzymać zestaw wykluczanych detali w jednym miejscu (stałe już są na encji —
użyć ich w zapytaniu przez parametr, albo skomentować w CLAUDE.md że to świadoma
duplikacja z powodu ograniczeń JPQL).

**T8 — `predictionResult` liczy „resolved" po dowolnej niezerowej predykcji — Niski.**
`PredictionQueryService.predictionResult:81` uznaje wynik za gotowy, gdy *którakolwiek*
predykcja usera ma `result != PENDING`. Przy częściowym rozliczeniu (teoretycznie
niemożliwym, bo `applyOutcomes` robi wszystkie naraz w jednej transakcji) mogłoby to dać
niekompletny widok. Dziś bezpieczne dzięki atomowości `applyOutcomes`, ale zależność jest
niejawna. **Fix:** albo sprawdzać, że *wszystkie* są rozliczone, albo dodać komentarz w
CLAUDE.md o gwarancji atomowości.

**Dobra robota (scoring):** `ResolutionEngine` jest czystą funkcją (łatwo testowalną),
`RulesetPoints.pointsFor` poprawnie zeruje VOID i mapuje outcome→punkty, a
`applyOutcomes` jest re-runnable (nadpisuje outcome). Rozdział „scoring nie pisze po
tabeli predictions, tylko woła `PredictionScoringApi`" jest konsekwentnie utrzymany.

### Football / sync

**T9 — Brak `@Version` na `Fixture`; joby sync mogą nakładać się JUŻ DZIŚ — Średni/Wysoki.**
`FixtureSyncWriter.applyFinished` czyta `finishAnnounced()` i warunkowo publikuje event.
**KOREKTA po weryfikacji z konfiguracją:** `application.yaml` ma `spring.threads.virtual.
enabled: true`, więc Boot NIE stawia domyślnego 1-wątkowego `ThreadPoolTaskScheduler`,
tylko `SimpleAsyncTaskScheduler` na wątkach wirtualnych — różne metody `@Scheduled`
(`LiveFixtureSyncService` co 60s i `FixtureWindowSyncService` co 15m) **mogą wykonywać się
równolegle już teraz**, bez żadnej zmiany konfiguracji. TOCTOU nie jest więc hipotetyczny:
dwie transakcje mogą zobaczyć `!finishAnnounced()` i opublikować `FixtureFinishedEvent`
dwukrotnie (rescore jest idempotentny, więc skutek jest łagodny — zdublowana praca
i zdarzenia, nie błędne punkty). **Fix:** dodać `@Version` do `Fixture` i/lub upsert
warunkowy.

**T10 — Brak indeksu wspierającego czysty range po `kickoff_at` — Niski/Średni.**
`FixtureRepository.countByLeagueForKickoffRange` filtruje po `kickoff_at` bez wiodącej
kolumny `season_id`. Istniejący `idx_fixtures_season_kickoff (season_id, kickoff_at)` nie
pomoże czystemu `WHERE kickoff_at >= ? AND < ?` (wiodąca kolumna to `season_id`). Przy
wzroście danych = seq scan. **KOREKTA:** `findLivePollCandidates` (wymieniany tu wcześniej)
jest w praktyce pokryty istniejącym `idx_fixtures_status` (V3, linia 80) — filtruje głównie
po `status`, a to dla LIVE/UPCOMING-po-kickoffie wystarczająco selektywne. **Fix:** dodać
`CREATE INDEX idx_fixtures_kickoff_at ON fixtures (kickoff_at)` (w nowej migracji).

**T11 — `resultSnapshot`/`fixtureSquads` ładują eventy i liczą agregaty per żądanie — Niski.**
`FootballApiImpl.fixtureSquads:85-108` na każde wywołanie robi 3 zapytania (gracze + 2
agregaty sezonowe goli/asyst) i sortuje w pamięci. Dla katalogu publicznego (bez cache)
to potencjalny hot-path. **Fix:** rozważyć cache (Redis/Caffeine) na składy i statystyki
sezonowe — infra Redis już jest, a `CLAUDE.md` §3 wymienia cache.

**Dobra robota (sync):** obsługa błędów jest spójna — `ApiFootballRateLimitException`
przerywa cykl (`return`), pozostałe wyjątki są logowane per-element i **nie** wywracają
całego batcha. `createFixture` waliduje kompletność payloadu i pomija niekompletne mecze
z logiem. DTO≠encja jest twardo trzymane.

### Baza danych / migracje

**T12 — Predykcje bez FK do `users` i brak kaskady przy anonimizacji — Informacyjny.**
`user_predictions.user_id` to UUID bez FK (świadoma decyzja modulith, §2a). Skutek: przy
usuwaniu/anonimizacji konta (RODO, §8) predykcje trzeba czyścić ręcznie — nie ma tego
mechanizmu w kodzie (brak jakiegokolwiek flow „delete/anonymize user"). To **zaplanowana,
lecz jeszcze niezaimplementowana** funkcja; warto ją mieć na radarze zanim wejdzie prod.

**T13 — Spójność strefy czasu.** `hibernate.jdbc.time_zone: UTC`, kolumny `TIMESTAMPTZ`,
a `app.display-zone` używana tylko do interpretacji parametru `date` — **poprawnie i
konsekwentnie**. Dobra decyzja. (Brak uwag — odnotowane jako plus.)

**Dobra robota (schema):** composite unique i partial-unique na `user_predictions`
(fixture/season) + CHECK-i scope/typ są dokładnie takie, jak wymaga logika; indeksy na
FK obecne; `NUMERIC` dla kursów/mnożników (nie float). Seed default rulesetu w migracji.

### API / dokumentacja

**T14 — Trzy osobne klasy `ApiError` (users/football/predictions) — Niski (DRY).**
Zdublowany kształt błędu w każdym module. W modulith to akceptowalne (brak web-typów w
`shared`), ale warto rozważyć wspólny kontrakt błędu (choćby udokumentować, że format
jest celowo powielony dla niezależności modułów).

**T15 — Niespójny handler wyjątków między modułami — Niski.**
`AuthExceptionHandler` ma fallback `@ExceptionHandler(Exception.class)` → 500 z maskowanym
komunikatem (dobrze). `PredictionExceptionHandler` **nie ma** takiego fallbacku — nieznany
wyjątek poleci domyślną ścieżką Springa (potencjalnie z większą ilością detali w body).
**Fix:** ujednolicić — dodać bezpieczny catch-all też w predictions/football.

**Dobra robota (API):** kody statusów są przemyślane (404/409/422/400 rozróżnione,
`UNPROCESSABLE_CONTENT` zgodnie z RFC 9110), Swagger opisany adnotacjami z globalnym
schematem `bearer-jwt`.

---

## Jakość kodu i refaktoryzacja

- **Bardzo dobry poziom bazowy.** Encje bez publicznych setterów, mutacje przez metody
  domenowe (`applyScoring`, `announceFinished`, `applyPoints`), fabryki per typ predykcji.
  Serwisy krótkie, metody prywatne małe i nazwane sensownie. Zero komentarzy — zgodnie z
  konwencją §12, a kod faktycznie się samoopisuje.
- **Konsekwencja portów/adapterów.** Każdy cross-module dostęp idzie przez port z lokalnym
  rekordem (`FixturePort.FixtureView`, `GroupContextPort.GroupRef`), co realnie umożliwia
  wydzielenie serwisu. To rzadkość na tym etapie — mocna strona.
- **Drobne duplikacje logiki `isLocked`.** `PredictionCommandService.isLocked` i
  `PredictionQueryService.isLocked` są identyczne (kickoff vs `Clock`). Rozważ wyciągnięcie
  do wspólnego, testowalnego helpera w module (bez przeciekania do `shared`).
- **`PredictionQueryService.competitionFixtures`** jest najdłuższą metodą i miesza kilka
  odpowiedzialności (filtr grupy, mapowanie, filtrowanie stanu, budowa karty) z lokalnym
  `record Scored`. Czytelne, ale na granicy — kandydat do rozbicia, gdy dojdą kolejne filtry.
- **N+1 (łagodny) w grupach.** `GroupsApiImpl.groupsForUserAndLeague` → dla każdej grupy
  `group.getRuleset()` jest `LAZY` (`Group.java:29`) → dodatkowy select per grupa. Przy
  kilku grupach usera nieistotne, ale to klasyczny N+1; `@EntityGraph`/`join fetch` w
  zapytaniu repo usunąłby problem czysto.
- **Martwy/nieużywany zapas.** Sporo DTO w `client/dto/**` (coach, transfer, odds, standing,
  player statistics, prediction) nie ma jeszcze konsumentów w mapperach/sync — to świadomy
  „komplet 22 endpointów" (§10a), ale formalnie dziś to nieużywany kod. Warto mieć świadomość
  przy liczeniu pokrycia.

---

## Testy — co brakuje

**Stan mocny:** logika domenowa i rdzeń są dobrze pokryte — `ResolutionEngineTest`,
`ScoringServiceTest`, `RulesetPointsTest`, `PredictionCommandServiceTest`,
`PredictionQueryServiceTest`, `CompetitionFixturesQueryTest`, kontrolery w standalone
MockMvc, `SecurityRulesTest` (realny łańcuch filtrów), `ModularityTests` (granice) oraz
**E2E `ScoringIntegrationTest`** na Testcontainers. To solidny fundament.

**Luki (priorytetowo):**
1. **Orkiestracja sync/scheduling nieprzetestowana.** **KOREKTA po weryfikacji:**
   `FixtureSyncWriterTest` ISTNIEJE i pokrywa dokładnie przejścia statusów (FINISHED →
   announce+event tylko raz, rerun idempotentny, zmiana sygnatury → corrected event,
   CANCELLED tylko na przejściu) — mock repo + weryfikacja publikacji zdarzeń, czyli to,
   co ten punkt pierwotnie rekomendował. Bez testów pozostają serwisy orkiestrujące:
   `LiveFixtureSyncService`, `FixtureWindowSyncService` (okno + sweep korekt),
   `ReferenceSyncService`/`ReferenceSyncWriter`. Dodać testy tych serwisów (mock
   gateway/writer, ścieżki rate-limit i błędów per element).
2. **Współbieżność scoringu (K2).** Brak testu na wyścig przeliczania punktów per user —
   dopisać test z dwoma równoległymi `applyOutcomes`/eventami dla jednego usera.
3. **Warstwa web auth.** Jest `AuthServiceTest`, ale brak MockMvc dla `AuthController`
   (mapowanie 201/401/409/400/502, kształt `ApiError`, brak PII w body).
4. **`ApiFootballClient` obsługa błędów.** Ścieżki 429→`ApiFootballRateLimitException`,
   `hasErrors()`, pusty body — brak testów (np. MockRestServiceServer).
5. **`FootballApiImpl` logika snapshotu/składów.** Wyliczanie strzelców/asyst/kartek
   (karny liczy się, samobój/niestrzelony nie) — kluczowe dla scoringu, testowane tylko
   pośrednio przez E2E; warto test jednostkowy na tej metodzie.

---

## Rekomendacje — kolejność działań

**Najpierw (przed jakąkolwiek ekspozycją publiczną):**
1. **K1** — rate-limit na `/api/auth/**` (Bucket4j/Redis) + ujednolicenie komunikatu
   konfliktu (anty-enumeracja) + brute-force w realmie KC.
2. **K3** — dodać CORS (whitelist originów przez env) — inaczej web-front nie ruszy.
3. **K2** — usunąć wyścig na `User.points` (przeliczanie w listenerze `users` albo
   serializacja per user).

**Zaraz potem:**
4. **T9** — `@Version` na `Fixture` — pilniejsze, niż pierwotnie oceniono: przy
   `spring.threads.virtual.enabled=true` joby `@Scheduled` mogą nakładać się już dziś
   (patrz korekta w T9).
5. **T1/T2** — dopracować kompensację i ścieżkę błędu auto-loginu w rejestracji.
6. **T15** — bezpieczny catch-all w handlerach predictions/football.
7. **Testy sync** (luka #1) i test wyścigu scoringu (luka #2).

**Dług średnioterminowy:**
8. **T10** indeks na `kickoff_at`; **T7** deduplikacja reguły „scoring goal";
   **T11** cache składów/statystyk na Redisie; **T12** zaprojektować anonimizację usera
   (RODO) zanim wejdzie prod; **T3/T5** utwardzić actuator/swagger na prodzie.

---

## Mocne strony projektu

- **Architektura modulith egzekwowana testem** — nie deklaratywna, tylko realnie pilnowana
  (`ApplicationModules.verify()`), z portami/adapterami gotowymi pod wydzielenie serwisów.
  Football rzeczywiście jest trzymany najczystszym z modułów, zgodnie z założeniem.
- **Zero cross-module FK / referencje po `apiId`** + zdarzenia chude — spójna, konsekwentna
  realizacja „projektuj tak, jakby jutro miał wyjechać na osobny serwis".
- **Dojrzały model bezpieczeństwa auth** (model B: backend fronts Keycloak za interfejsem
  `IdentityProvider`, hasła nigdy u nas, JWT resource server, precyzyjny podział public/
  user-scoped przetestowany).
- **Higiena danych finansowych/czasowych** — `NUMERIC`/`BigDecimal` dla kursów, `TIMESTAMPTZ`
  + Hibernate UTC, forward-compat na kursy bez łamiącej migracji.
- **Idempotencja i odporność sync** — przerywanie na rate-limit, izolacja błędów per element,
  sygnatura wyniku do detekcji korekt (VAR/walkower), re-runnable scoring.
- **Sekrety poza repo** — wszystko przez `${ENV}`, `.env`/realm w `.gitignore` z jasnym
  uzasadnieniem, `docker-compose` używa `:?set up` (fail-fast na brak sekretu).
- **Pokrycie rdzenia testami** łącznie z E2E na Testcontainers — realna weryfikacja schematu
  V1–V5 + `ddl-auto: validate` + pełnego rozliczenia meczu.

---

## Założenia / pytania otwarte (nie zgadywałem)

- **Rate-limit / cache Redis:** `CLAUDE.md` §3 je zapowiada, w kodzie ich nie ma. Zakładam,
  że to jeszcze-niezrobione, a nie przeoczenie w audycie — jeśli są planowane w osobnym
  wątku, K1/T11 są już „na mapie".
- **Polityka hasła i brute-force:** realm Keycloaka nie jest wersjonowany w repo (świadomie,
  §9). Nie mogłem zweryfikować, czy KC egzekwuje złożoność/lockout — stąd rekomendacja to
  potwierdzić, nie twierdzenie że jest źle.
- **CORS:** zakładam, że przed backendem nie stoi API gateway domykający CORS; jeśli stoi,
  K3 spada do „Niski/informacyjny".
- **Ranking składów:** wg `CLAUDE.md` §10b faza 2 finalny ranking kandydatów (gole+asysty
  malejąco) robi warstwa web (`FixtureController`), a `FootballApiImpl` sortuje tylko po
  drużynie/numerze — nie traktuję rozbieżności jako buga, przyjmując tę dokumentację.

---

## Aneks: analiza pogłębiona (druga iteracja)

Druga tura audytu weszła w warstwy pominięte za pierwszym razem: mappery,
kalkulator sygnatury wyniku, mapowanie statusów meczu, konfigurację klientów HTTP,
DTO tokenów oraz jakość testów. Poniżej nowe ustalenia (numeracja `D#`).

### D1 — Klient Keycloak bez timeoutów (resilience) — **Średni**
**Plik:** `users/internal/identity/keycloak/KeycloakClientConfig.java:19-22`.

`keycloakRestClient` budowany jest gołym `RestClient.builder().baseUrl(...).build()` —
**bez connect/read timeout**. Kontrast z `ApiFootballClientConfig:25-29`, gdzie timeouty
są ustawione jawnie (`JdkClientHttpRequestFactory` + connect/read z properties).

**Dlaczego to problem:** backend „fronts Keycloak" — *każde* `/register`/`/login`/`/refresh`
oraz każde pobranie tokenu service-account zależy od KC. Jeśli Keycloak zawiśnie
(nie odrzuci połączenia, tylko przestanie odpowiadać), żądania auth będą wisieć do
domyślnego timeoutu socketu (potencjalnie bardzo długo). Wirtualne wątki chronią przed
wyczerpaniem puli, ale użytkownik i tak dostaje „wiszący" request, a łańcuch
rejestracji (3 wywołania KC) mnoży ekspozycję.

**Fix:** zbudować `keycloakRestClient` tak samo jak API-Football — z
`JdkClientHttpRequestFactory` i jawnym connect (~5s) / read (~10s) timeoutem, najlepiej
z `KeycloakProperties`. Rozważyć krótki retry na `obtainServiceAccountToken`.

### D2 — Nieznany kod statusu → cichy fallback `UPCOMING` + regresja statusu — **Średni**
**Pliki:** `football/FixtureStatus.java:25-31`, `football/internal/domain/Fixture.java:104-116`,
`FixtureMapper.java:27-40`.

`FixtureStatus.fromShort` na nieznany kod zwraca `UPCOMING` (zamiast oznaczyć jako
„nieznany"). `Fixture.updateFromApi` **bezwarunkowo** nadpisuje `status` przy każdym syncu.
Skutki, gdy API zwróci kod spoza mapy (nowy status, literówka, zmiana w API-Football):
- mecz zakończony może dostać `status=UPCOMING` w kolumnie → trafia z powrotem do
  `findLivePollCandidates` (`status=UPCOMING and kickoff<=now`) i jest odpytywany co 60s
  w nieskończoność (marnowanie limitu API), dopóki API nie wróci do znanego kodu;
- ryzyko oscylacji `CANCELLED↔FINISHED` przy niestabilnym API → VOID↔scored predykcji.

Predykcje same w sobie **są chronione** (`isLocked` blokuje też przez `now>=kickoff`),
a `finishAnnounced()` jest jednokierunkową zatrzaskiwaną flagą — więc nie ma tu utraty
punktów. Problem jest operacyjny (maskowanie zmian API, marnotrawstwo quoty).

**Fix:** (a) logować nieznany kod na WARN zamiast cicho degradować do `UPCOMING`
(albo osobny stan `UNKNOWN`); (b) nie cofać `status` meczu, który ma `finishedAnnouncedAt`
ustawione (guard w `updateFromApi` lub w writerze).

### D3 — Semantyka liczenia kartek (druga żółta + czerwona) — **Niski / pytanie produktowe**
**Pliki:** `ResultSignatureCalculator.java:22`, `FootballApiImpl.resultSnapshot:124`,
`shared/game/CardsBucket.java`.

Łączna liczba kartek liczona jest jako `count(events where isCard())`. W API-Football
druga żółta skutkująca czerwoną to zwykle **dwa** eventy (`Yellow Card`, potem `Red Card`).
Przy progu `OVER_3 = ≥3` to realnie wpływa na wynik zakładu CARDS: jedno wykluczenie „za
dwie żółte" liczy się jako 2 kartki. Czy to zamierzone? Wymaga decyzji produktowej
(i ewentualnie filtrowania po `detail`, np. „Second Yellow card").

### D4 — Refresh token zwracany w ciele JSON (ryzyko dla web/SPA) — **Średni (security)**
**Pliki:** `users/internal/web/dto/TokenResponse.java`, `AuthController` (`/login`,`/register`,`/refresh`).

`refreshToken` wraca w body odpowiedzi. Dla klienta mobilnego (bezpieczny storage) to OK,
ale dla web (React) trafi do storage dostępnego z JS → **XSS = kradzież refresh tokenu**
(długożyjącego). To standardowy problem SPA.

**Fix:** dla klientów przeglądarkowych rozważyć wydawanie refresh tokenu jako
`HttpOnly; Secure; SameSite` cookie (a nie w body), albo świadomie udokumentować decyzję
i skrócić TTL refresh tokenu w realmie. Minimum: odnotować to jako zaakceptowane ryzyko.

### D5 — `findByLeague_ApiIdAndCurrentTrue` zakłada dokładnie jeden bieżący sezon — **Niski**
**Pliki:** `FixtureWindowSyncService.java:63`, `SeasonRepository`.

Zapytanie zwraca `Optional<Season>`. Jeśli API-Football (błędnie) oznaczy dwa sezony
`current=true`, `upsert` zapisze oba, a to zapytanie rzuci `NonUniqueResultException`,
wywracając cały cykl okna. **Fix:** albo `findFirst...OrderBy year desc`, albo twarda
inwariantność „max jeden current" przy zapisie sezonów.

### D6 — Redundantne zapytania w `GET /api/fixtures/{id}/players` — **Niski**
**Plik:** `FixtureController.java:54-58`.

`players()` woła `footballApi.fixture(id)` tylko po to, by zrobić 404, a potem
`fixtureSquads(id)`, które **wewnętrznie ponownie** ładuje fixture (`findDetailedByApiId`)
plus graczy i dwa agregaty. Efektywnie ~5 zapytań, z czego jedno zbędne. **Fix:** niech
`fixtureSquads` zwraca `Optional`/rzuca własny „not found", eliminując oddzielny
existence-check.

### D7 — N+1 w reference sync — **Niski**
**Plik:** `ReferenceSyncWriter.java:60-95`.

`upsertTeams`/`upsertSquad` robią `findByApiId` w pętli per drużyna/gracz. Dla ~10 drużyn
× ~25 graczy = setki selectów na ligę. Akceptowalne dla joba (startup + cron 4:00), ale
przy większych ligach warto batchować (`findByApiIdIn` + mapa w pamięci).

### Ocena jakości testów (po lekturze kodu testów)

**Wysoka jakość tam, gdzie testy są.** `PredictionCommandServiceTest` używa `Clock.fixed`
(deterministyczny deadline), `ArgumentCaptor` do weryfikacji zapisanych encji, pokrywa
happy-path + wszystkie ścieżki błędów (locked/not-upcoming/not-found/poza-składem/
full-replace). `ScoringIntegrationTest` to prawdziwe E2E: Testcontainers + `@Sql` seed +
asercje `JdbcTemplate` na **realnym stanie bazy** (nie na mockach). To dojrzały zestaw.

**Luki, których pierwsza tura nie wypunktowała precyzyjnie:**
- E2E scoringu testuje **jeden** scenariusz (EXACT_HIT + SCORER HIT, total=4). Brak
  integracyjnego pokrycia: `WINNER_HIT`, `MISS`, **VOID/cancellation**, korekta wyniku
  (rescore po zmianie sygnatury) i **propagacja do `User.points`** (`PointsSyncListener`
  jest testowany tylko jednostkowo, bez pełnej ścieżki zdarzenia).
- Zero testów integracyjnych na **wyścig** przeliczania punktów (patrz K2) — a to
  najpoważniejszy zidentyfikowany błąd logiczny.
- **KOREKTA:** `FixtureStatusTest` ISTNIEJE i pokrywa także fallback nieznanego kodu →
  `UPCOMING` (test `fromShort_fallsBackToUpcomingForUnknownCode`) — D2 dotyczy więc
  samego zachowania, nie braku testu. Bez pokrycia pozostaje regresja statusu
  zakończonego meczu (guard na `finishedAnnouncedAt` z D2) oraz krawędzie mapperów
  `Fixture`/`FixtureEvent` poza próbkami z `MapperSamplesTest`.

### Nowe pozytywy z drugiej tury
- **Timeouty i bezpieczne domyślne w properties.** `ApiFootballProperties`/
  `FootballSyncProperties` mają kompaktowe konstruktory z sensownymi defaultami i
  `List.copyOf` (niemutowalność) — czysto.
- **Mappery są null-safe** (obronne `!= null ? ... : null`, `Optional` na eventach z
  niekompletnym payloadem) — sync nie wywali się na brakującym polu z API.
- **`ResultSignatureCalculator`** poprawnie sortuje pary strzelec-asysta (niezależność od
  kolejności eventów) i deleguje regułę „scoring goal" do encji — dobra dekompozycja.
- **`FixtureController.CANDIDATE_ORDER`** realizuje dokładnie udokumentowany ranking
  (gole+asysty malejąco → pozycja ATT→MID→DEF→GK → numer) jako jeden czytelny komparator.

### Aktualizacja priorytetów po drugiej turze
Do bloku „Zaraz potem" dołączają **D1** (timeouty Keycloak — tania, wysokowartościowa
naprawa) i **D4** (refresh token — decyzja o modelu dla web). **D2** wchodzi do długu
średnioterminowego razem z T9 (twardnienie ścieżki sync). D3 wymaga najpierw decyzji
produktowej, dopiero potem kodu.

---

## Aneks II: analiza pogłębiona (trzecia iteracja)

Trzecia tura: warstwa transportowa klienta (gateweye, paginacja), adaptery scoringu,
SQL repozytoriów, deklaracje granic modułów, migracje V1/V5, obsługa flagi `current`
sezonu oraz commitowany mock API-Football (Node).

### D8 — Paginacja API-Football nie jest obsługiwana (utajony bug + martwy kod) — **Średni (utajony)**
**Pliki:** `client/Paging.java:5-7`, `client/ApiFootballClient.java:20-44`,
`gateway/FixtureApiClient.java`, `gateway/TeamApiClient`, `SquadApiClient`, `LeagueApiClient`.

API-Football paginuje odpowiedzi i podaje `paging: {current, total}`. W kodzie:
- `Paging.hasMorePages()` **istnieje, ale nie jest wołane nigdzie** — to martwy kod, który
  zdradza, że autor był świadomy paginacji, lecz jej nie dokończył.
- `ApiFootballClient.get` i wszystkie gateweye biorą wyłącznie `.response()` z **pierwszej
  strony** i zwracają ją dalej. Gdy `paging.total > 1`, reszta danych jest **po cichu
  gubiona** — bez logu, bez wyjątku.

**Dlaczego dziś nie boli, a mimo to jest groźne:** obecne zapytania są wąskie
(`/fixtures` z oknem 7 dni na jedną ligę, `/players/squads?team`, `/fixtures/events?fixture`,
`/teams?league&season`, `/leagues?id`) — realnie mieszczą się w jednej stronie, a
**mock zawsze zwraca `paging:{current:1,total:1}`** (patrz `mock-api-football/src/server.js`
`failureBody` i handlery), więc **żaden test tego nie wykryje**. Ale każde poszerzenie
(zdjęcie filtra dat, liga z setkami meczów, dołożenie zasobu typu `/players` czy `/odds`,
które paginują po 20/stronę) **milcząco obetnie dane** — a cache traktujemy jako źródło
prawdy, więc obcięcie propaguje się w typy i scoring.

**Fix:** albo w `ApiFootballClient` dodać wariant „pobierz wszystkie strony" (pętla po
`current` do `!paging.hasMorePages()`, z poszanowaniem rate-limitu i twardym cap na liczbę
stron), albo — jako minimum jednego commita — **logować WARN, gdy `paging.total() > 1`,
a czytamy tylko stronę 1**, żeby obcięcie przestało być niewidzialne. Przy okazji usunąć
martwy `hasMorePages()`, jeśli świadomie zostaje jednostronicowo.

### D9 — Brak twardej inwariantności „jeden bieżący sezon na ligę" — **Niski**
**Pliki:** `SeasonRepository.java:11` (`findByLeague_ApiIdAndCurrentTrue` → `Optional`),
`mapper/SeasonMapper.java:15-17`, migracja `V3` (`seasons`: brak partial-unique na `current`).

Zapytanie zakłada co najwyżej jeden `current=true` per liga, ale nic w schemacie tego nie
gwarantuje (jest tylko `unique(league_id, year)`). W praktyce ryzyko jest niskie, bo
`/leagues?id=X` zwraca **wszystkie** sezony, więc `SeasonMapper.update` zresetuje `current`
starego sezonu przy każdym syncu (self-heal). Ale gdyby API kiedyś zwróciło dwa `current`,
zapytanie rzuci `NonUniqueResultException` i wywróci cały cykl okna. **Fix (opcjonalny,
tanio):** partial-unique `CREATE UNIQUE INDEX ... ON seasons(league_id) WHERE current`
— zamienia utajony błąd runtime na twardy, wcześnie wykrywalny błąd zapisu.

### D10 — Moduły `leaderboard` i `notifications` to puste zaślepki — **Informacyjny**
`leaderboard/**` i `notifications/**` zawierają wyłącznie `package-info.java` (brak logiki).
To zgodne z roadmapą (§10 TODO), ale warto mieć świadomość, że `User.points` +
`UserPointsRecalculatedEvent` produkują dane, których **nikt jeszcze nie konsumuje** do
rankingu. Redis jest w stacku, ale leaderboardów nie ma — to następny duży klocek, nie luka.

### Nowe pozytywy z trzeciej tury (i to mocne)

- **Granice modułów deklarowane jawnie**, nie tylko wykrywane. Każdy `package-info` ma
  `@ApplicationModule(allowedDependencies = {...})`: `football → {shared}` (najczystszy,
  kandydat #1 do wyjścia — dokładnie jak zakłada §2a), `predictions → {shared, football,
  groups, users}`, `scoring → {shared, predictions, football, groups}`. To twarda,
  wersjonowana umowa architektoniczna pilnowana testem — rzadka dojrzałość.
- **Trwałe, at-least-once dostarczanie zdarzeń.** `V1` tworzy `event_publication`
  (Spring Modulith JDBC) z partial-indexem na niezakończone publikacje i statusami
  (PUBLISHED/PROCESSING/COMPLETED/FAILED/RESUBMITTED). Zdarzenia przeżywają restart i są
  resubmitowane — a listenery (`PointsSyncListener` z wartownikiem `calculatedAt`,
  scoring idempotentny) są odporne na redelivery. To spełnia wprost wymóg §2a.4
  (idempotentne, at-least-once) — nie na słowo, tylko infrastrukturalnie.
- **Adaptery scoringu są cienkie i poprawne.** `FootballResultsAdapter` mapuje
  `status==FINISHED` na `finished()` i broni się `!= null ? : 0` na golach; preferencja
  `score.fulltime` nad `goals` (w `resultSnapshot`) realizuje regułę „AET/PEN po 90 min"
  z §5 — subtelność, którą łatwo przeoczyć, a tu jest zrobiona.
- **`sumGlobalPointsByUserId`** = `coalesce(sum(...),0)` po wszystkich predykcjach usera —
  poprawny „absolutny total" pod wartownik z §10b (VOID=0 nie psuje sumy).
- **`fixturesByIds` batchuje po 20 z separatorem `-`** dokładnie pod limit
  `/fixtures?ids=` API-Football (`IDS_BATCH_SIZE=20` w `LiveFixtureSyncService`). Zgodność
  z kontraktem zewnętrznym API jest przemyślana.

### Uwaga metodologiczna
Zwrot z kolejnych tur maleje — trzecia iteracja potwierdziła głównie **jakość** warstw
peryferyjnych i dołożyła jedno realne (choć utajone) ryzyko: **D8 (paginacja)**. Obszary
nietknięte w szczegółach, bo niskiego ryzyka i powtarzalne względem już ocenionych:
pozostałe mappery referencyjne (League/Team/Player — ten sam null-safe wzorzec co
Fixture), `ClockConfig`/`OpenApiConfig` (trywialne beany), `MeGroupsController` (cienki,
deleguje do portu), encje `League/Team/Player/Season` (standardowe, bez setterów). Jeśli
zależy Ci na audycie któregoś z nich punkt po punkcie — wskaż, wejdę głębiej właśnie tam.

# Gotowość produkcyjna — zadania dla Claude Code

> Wynik przeglądu z 2026-09-24, zrobionego pod pierwsze wdrożenie. Każda pozycja ma **gdzie**, **dlaczego**,
> **co zrobić** i **kiedy uznać za zrobione**, więc da się ją wziąć bez odtwarzania przeglądu.
> Zamkniętą pozycję **odhacz tutaj**. Jeśli zostawia regułę wartą pamiętania, **dopisz ją do `CLAUDE.md`**
> w odpowiednim paragrafie. Kroniki nie prowadzimy (ta sama zasada co w `docs/todo.md`).
> Gdy wszystko jest odhaczone, plik znika, a `docs/todo.md` wraca do roli jedynej listy.

---

## Zanim zaczniesz

Obowiązuje całe `CLAUDE.md`. Przy tych zadaniach najczęściej wypadają z pamięci:

- **Zero komentarzy w kodzie.** Logi, komunikaty wyjątków i nazwy testów piszemy po angielsku, prozę po polsku (§12).
- **Migracje edytujemy w miejscu, ale tylko do pierwszego deployu** (§6). Zmiana schematu wymaga `docker compose down -v` lokalnie.
  Zadanie O-5 niżej zamyka ten tryb. Po wdrożeniu każda zmiana schematu to **nowy plik `V9+`**.
- **Nowy endpoint** wymaga trzech rzeczy: adnotacji springdoc, reguły w `SecurityConfig` i wpisu w `SecurityRulesTest`.
- **Granice modułów** (§2): nie dokładaj zależności „dla wygody”. `ModularityTests` łapie typy, ale **nie łapie cykli beanów**
  (§11, 2026-09-07). Po zmianie wiązań wymagane jest `contextLoads` z Dockerem.
- **Testy:** `./gradlew test` potrzebuje Dockera. Liczbę przejść czytaj z `build/test-results/test/*.xml`.
  Mock ma własne `npm test` w `mock-api-football/`.
- **Podmiany skryptem sprawdzaj licznikiem** (`\r?\n`, `grep -c`), bo repo bywa w CRLF (§12).
- **Jeden commit na zadanie.** Wiadomość w stylu repo: tryb rozkazujący w temacie, a w treści *dlaczego*, nie *co*.
- Zadanie oznaczone **⚖️ decyzja** nie rusza bez odpowiedzi usera. Przedstaw warianty, rekomendację i poczekaj.

## Kolejność

| ID | Co | Waga | ⚖️ |
|---|---|---|---|
| P0-1 | `page=1` wysyłane do endpointów bez paginacji | **bloker** | |
| P0-2 | Utrata punktów przy równoległym rozliczaniu | **bloker** | część (b) |
| P0-3 | Zdarzenia Modulitha bez ponawiania i bez sprzątania | **bloker** | |
| P0-4 | E-mail nienormalizowany (wielkość liter) | **bloker** | |
| P0-5 | Compose: restart, pamięć, logi, czas zamykania | **bloker** | |
| P0-6 | Profil `prod`: fail-fast na brakującej konfiguracji | wysoka | |
| P1-1 | Fan-out listenerów vs pula połączeń | wysoka | |
| P1-2 | Wszystkie joby `fixedDelay` na jednym wątku | średnia | |
| P1-3 | Rate-limit per IP na `/api/auth/refresh` (CGNAT) | średnia | ⚖️ |
| P1-4 | SMTP wołany wewnątrz transakcji | średnia | |
| P1-5 | Naruszenie unikatu → 500 zamiast 409 | niska | |
| P2-1 | Dane z `/fixtures?ids=` zamiast osobnych zapytań | średnia | ⚖️ |
| P2-2 | Tańsze przemiatanie korekt i tabel | niska | |
| P2-3 | Mecz `ABD` i `PST`: void i ponowne otwarcie typów | niska | ⚖️ |
| O-* | Rzeczy poza kodem (dla człowieka) | — | |

---

## P0 — blokery startu

### P0-1 · `page=1` psuje `/fixtures` na prawdziwym API

- [x] zrobione

**Gdzie:**
- `football/internal/client/ApiFootballClient.java` (`getAllPages`, `withPage`);
- test `ApiFootballClientTest` (linie z `teams?league=1001&page=1`);
- mock `mock-api-football/src/handlers.js` (`paginate`).

**Dlaczego:**
- `getAllPages` dokleja `page` **także do pierwszego żądania**.
- Prawdziwe API-Football na `/fixtures` (i `/leagues`) odpowiada wtedy **HTTP 200** z `errors: {"page": "The Page field do not exist."}`.
  Potwierdzone w zewnętrznych projektach, które trafiły na ten sam błąd.
- `getAllPages` obsługuje `/fixtures` ×3 (okno, harmonogram sezonu, `ids`), `/standings`, `/teams` i `/players`. Tylko `/players` na pewno paginuje.
- Skutek na produkcji: brak meczów, brak pollingu na żywo, brak tabel i drużyn. Aplikacja wstaje pusta.
- Mock przyjmuje `page` wszędzie, a test wręcz wymusza `page=1`, więc wszystko jest zielone.

**Co zrobić:**
1. W `getAllPages` pierwsze żądanie idzie **bez** parametru `page`. `page=N` dokładamy wyłącznie dla N ≥ 2 i tylko wtedy,
   gdy `paging.total` z poprzedniej odpowiedzi to przewiduje. Limit `max-pages` i WARN o obcięciu zostają bez zmian.
2. Popraw `ApiFootballClientTest`:
   - pierwsze żądanie jest bez `page`;
   - odpowiedź jednostronicowa daje **dokładnie jedno** żądanie bez `page`;
   - odpowiedź wielostronicowa daje strony `2..N` z `page`.
3. Mock ma odwzorować dostawcę. `/fixtures` i `/leagues` z parametrem `page` zwracają HTTP 200 z
   `errors: {"page": "The Page field do not exist."}`. Dopisz test w `mock-api-football/test`.
   Pozostałych endpointów nie zmieniaj „na zapas” — brzmienie dla `/standings` i `/teams` nie jest potwierdzone.
4. Dopisz akapit do `CLAUDE.md` §10 obok reguły „Zasób listowy → ZAWSZE `getAllPages`”: pierwsza strona nigdy nie niesie `page`, i dlaczego.

**Gotowe, gdy:**
- `./gradlew test` i `npm test` (mock) są zielone;
- na stacku dev z mockiem okno meczów zapełnia `fixtures`;
- mock odrzuca `/fixtures?page=1` tak jak dostawca.

---

### P0-2 · Punkty giną przy równoległym rozliczaniu meczów

- [x] (a) serializacja rozliczeń
- [x] (b) ⚖️ nocne uzgadnianie i odbudowa rankingu — decyzja: pełny nocny przebieg (2026-09-24)

**Gdzie:**
- `predictions/internal/PredictionScoringApiImpl.applyOutcomes` (suma w tej samej transakcji, ok. linii 78–79);
- `predictions/internal/SeasonMarketResolver.publishPoints` (drugi publikujący `UserPointsRecalculatedEvent`);
- `ranks/internal/RankService.recalculate`.

**Dlaczego:**
- To problem K2 z dawnego przeglądu kodu (`review.md`, usunięty 2026-10-17, jest w historii gita) i **nie jest zamknięty**. §13 załatwił wyścig *sprawdź-potem-zapisz* w listenerze,
  a nie *nieaktualną sumę* u źródła.
- Mecze A i B kończą się w tej samej minucie; `@ApplicationModuleListener` jest asynchroniczny, więc oba rozliczenia biegną równolegle.
- Każde liczy `sumGlobalPointsByUserIds` **przed commitem drugiego** (READ COMMITTED). Obie sumy nie widzą drugiego meczu.
- Wartownik w `users` i Lua w `leaderboard` wpuszczają tę z późniejszym `calculatedAt`, więc punkty z drugiego meczu giną.
- Stan wyrównuje się dopiero przy następnym rozliczeniu tego gracza, a po ostatniej kolejce sezonu nie wyrówna się nigdy.
- `RankService.recalculate` ma ten sam wzorzec:
  - dwa pierwsze przeliczenia gracza kolidują na PK `player_ranks`, listener pada, patrz P0-3;
  - późniejsze nadpisują się nieaktualnym oknem i potrafią zdublować wpis w `rank_changes`.

**Co zrobić — (a):**
1. W `UserPredictionRepository` dodaj natywne zapytanie blokujące `pg_advisory_xact_lock(:key)` na stałym kluczu
   (nazwana stała, np. wyprowadzona z napisu `"points-settlement"`).
2. Wołaj je **jako pierwszą instrukcję** w `applyOutcomes` i w `SeasonMarketResolver` przed `publishPoints`.
   Chodzi o transakcję, w której powstaje suma. `calculatedAt` bierz **po** uzyskaniu blokady.
   - Blokada trwa do commitu, więc następne rozliczenie czyta sumę, w której poprzednie już jest.
   - Rozliczeń jest kilkadziesiąt na dobę, więc globalna serializacja nic nie kosztuje.
3. W `RankService.recalculate` weź **per-userową** blokadę transakcyjną, np. `pg_advisory_xact_lock(hashtext(:userId))`
   przez natywne zapytanie w repozytorium `ranks`, zanim przeczytasz okno. Zamyka to wyścig na `first(...)` i nadpisywanie oknem.
4. Test integracyjny (Testcontainers): dwa mecze tego samego gracza rozliczane **równolegle**
   (dwa wątki i zatrzask na starcie). Po obu `users.points` i wynik w Redisie równają się sumie z `user_predictions`.
   Test ma być czerwony bez poprawki. Sprawdź to, cofając ją na chwilę.
5. Dopisz regułę do `CLAUDE.md` §5 (akapit o `UserPointsRecalculatedEvent`): suma powstaje pod blokadą doradczą, i dlaczego.

**Co zrobić — (b), ⚖️ dopytaj przed implementacją:**
- Dziś nie ma nic, co naprawia rozjazd już powstały. Ranking w Redisie nie ma też ścieżki odbudowy — pusty Redis znaczy pusty
  ranking do następnego rozliczenia każdego gracza.
- `leaderboard` nie może wziąć punktów z `users` (§2: `UsersApi` nigdy nie oddaje punktów), więc źródłem musi być `predictions`.
- Proponowany wariant: nocny job w `predictions` pod tą samą blokadą liczy sumy paczkami i publikuje `UserPointsRecalculatedEvent`
  dla każdego gracza z rozliczonymi typami. Wszyscy odbiorcy są idempotentni.
- Przed tym trzeba zrobić P1-1, inaczej nocny przebieg sam zatka pulę.
- Wariant tańszy: publikacja tylko dla graczy rozliczonych w ostatnich N dniach plus ręczny trigger do pełnej odbudowy.

---

### P0-3 · Zdarzenia Modulitha nie są ponawiane ani sprzątane

- [x] zrobione

**Gdzie:** `application.yaml` (brak jakiejkolwiek konfiguracji `spring.modulith.events.*`); nowy komponent w `config`.

**Dlaczego:**
- Nieudany listener zostawia publikację niedokończoną, a nic jej nie ponawia. Przyczyną może być timeout puli (P1-1),
  chwilowy brak Redisa, kolizja PK w `ranks` albo deploy w trakcie rozliczenia (Docker ubija kontener po 10 s).
- Mecz już ogłoszony jako `FINISHED` **nie wraca** do rozliczenia inną drogą, więc zostaje nierozliczony na zawsze.
- Jednocześnie zakończone publikacje zostają w tabeli (domyślny `completion-mode: update`).
- Każde rozliczenie dokłada ~4 wiersze na gracza plus zdarzenia z pełnymi listami graczy (`FixtureSettled`, `FixtureGoalDetected`),
  więc `event_publication` rośnie bez końca.

**Właściwości dostępne w użytej wersji (Spring Modulith 2.1.0, sprawdzone w `spring-configuration-metadata.json`):**
- `spring.modulith.events.completion-mode` — `update` (domyślnie), `delete` albo `archive`;
- `spring.modulith.events.republish-outstanding-events-on-restart` — domyślnie `false`;
- `spring.modulith.events.staleness.{processing,published,resubmitted,check-intervall}` — oznaczają zawieszone publikacje jako `FAILED`;
- API: `IncompleteEventPublications.resubmitIncompletePublications(ResubmissionOptions)`,
  `FailedEventPublications.resubmit(ResubmissionOptions)` i `CompletedEventPublications.deletePublicationsOlderThan(Duration)`;
- `ResubmissionOptions.defaults().withMinAge(...).withBatchSize(...).withMaxInFlight(...)`.

**Co zrobić:**
1. `completion-mode: delete`. Historia zakończonych publikacji do niczego nam nie służy, a `archive` dalej rośnie.
2. Ustaw `staleness.processing` (np. 15 min), żeby publikacja osierocona przez ubity proces przeszła w `FAILED`.
3. Scheduled job (np. co 5 min) ponawia `FAILED` i niedokończone starsze niż kilka minut, z małym `maxInFlight`.
   Każdy listener jest idempotentny (§2a.4), więc ponowienie jest bezpieczne. **Sprawdź to przy każdym listenerze**, zanim włączysz job.
   Szczególnie uważnie przejrzyj `PredictionNotifier`: ponowienie `FixtureGoalDetected` wyśle push drugi raz.
   Jeśli nie da się tego obronić, ogranicz ponawianie filtrem (`withFilter`) do zdarzeń bez skutków zewnętrznych i napisz to w `CLAUDE.md`.
4. `republish-outstanding-events-on-restart: true` **tylko jeśli** job z pkt 3 nie pokrywa startu. Nie rób obu naraz bez powodu.
5. Test: listener, który pada za pierwszym razem, zostaje dokończony przez job (Testcontainers, `Awaitility`).
6. Dopisz do `CLAUDE.md` §2a (pkt 4) albo §5, jak działa ponawianie i czego nie wolno w listenerze (efekt zewnętrzny bez idempotencji).

**Gotowe, gdy:** tabela `event_publication` nie rośnie w trakcie testu E2E rozliczenia, a upadły listener kończy się sam.

---

### P0-4 · Adres e-mail nie jest normalizowany

- [x] zrobione

**Gdzie:**
- DTO w `users/internal/web/dto` (`EmailCodeStartRequest`, `EmailCodeVerifyRequest`, `ChangeEmailStartRequest`,
  `ChangeEmailVerifyRequest`, `ConfirmCurrentEmailRequest`);
- `VerifiedIdentity` z `JwksIdentityVerifier`;
- `AccountService.resolveUser` (`findByEmail`);
- `EmailCodeService`, `EmailCodeSendBudget` (klucz Redisa), `AccountUpdateService`;
- `V2__users.sql` (`uq_users_email`).

**Dlaczego:**
- `Jan@gmail.com` i `jan@gmail.com` to dziś **dwa konta**. Klawiatura telefonu potrafi dać wielką literę na początku, więc gracz
  „traci” konto z punktami.
- Linkowanie Google/Apple po e-mailu też się mija.
- Limit 5 kodów na godzinę na adres obchodzi się wariantami wielkości liter, co pozwala zasypać komuś skrzynkę.

**Co zrobić:**
1. Jedna funkcja normalizująca `strip().toLowerCase(Locale.ROOT)` w `users`, wołana **na każdym wejściu adresu**:
   - wszystkie DTO powyżej;
   - adres z `id_token` (Google/Apple);
   - `subject` tożsamości `EMAIL`, bo to on **jest** adresem (§7a pkt 2).
   Klucz Redisa w `EmailCodeSendBudget` i licznik prób biorą adres już znormalizowany.
2. Schemat: unikat na `users.email` zamień na unikalny indeks na `lower(email)`. Edycja w miejscu w `V2`, dopóki O-5 nie zamknie trybu.
   To samo dotyczy `user_identities (provider, subject)` dla `EMAIL`: normalizacja przy zapisie wystarcza, indeks jest siatką.
3. Testy:
   - start kodu z `Jan@Gmail.com` i weryfikacja z `jan@gmail.com` logują na **to samo** konto;
   - Google z `JAN@gmail.com` linkuje się do konta z kodu;
   - limit wysyłek liczy warianty jako jeden adres.
4. Dopisz regułę do `CLAUDE.md` §7a.

---

### P0-5 · Compose nie jest gotowy na serwer

- [x] zrobione

**Gdzie:** `docker-compose.yml`, `Dockerfile`.

**Dlaczego:**
- `app`, `postgres` i `redis` **nie mają `restart:`** (ma je tylko `caddy`). Po restarcie hosta albo OOM aplikacja sama nie wstanie.
- JVM ma `-XX:MaxRAMPercentage=75` bez limitu pamięci kontenera, czyli ~6 GB z 8 GB na CX33, obok Postgresa i Redisa.
- Logi Dockera (`json-file`) nie są rotowane.
- Docker daje procesowi 10 s na zamknięcie, a Spring łagodnie zamyka się do 30 s. Asynchroniczne listenery giną w pół kroku, patrz P0-3.

**Co zrobić:**
1. `restart: unless-stopped` dla `postgres`, `redis` i `app`.
2. Limit pamięci dla `app` (np. `mem_limit: 2g`), żeby 75% liczyło się od limitu, nie od hosta. Rozważ też limit dla `redis`
   z `--maxmemory` i polityką `noeviction`: ranking **nie może** być wyrzucany.
3. `logging: {driver: json-file, options: {max-size: "20m", max-file: "5"}}` dla wszystkich usług (kotwica YAML).
4. `stop_grace_period: 45s` dla `app`. Sprawdź, czy `spring.lifecycle.timeout-per-shutdown-phase` i czekanie na zadania
   asynchroniczne (`spring.modulith.default-async-termination`, dziś 2 s, oraz `spring.task.execution.shutdown.*`) mieszczą się w tym czasie.
5. Opisz w `CLAUDE.md` §9 limity pamięci i czas zamykania. Sprawdź, że `docker compose config` przechodzi dla profili `dev` i `proxy`.

---

### P0-6 · Profil `prod`: odmowa startu przy brakującej konfiguracji

- [x] zrobione

**Dlaczego:**
- Dziś brakujący klucz RSA daje tylko WARN i klucz tymczasowy.
- Brak SMTP kończy się po cichu `MAIL_HOST=mailpit`/`localhost`, czyli logowanie kodem nie działa.
- Ligi domyślnie wskazują mock (`1001,1002`), a Swagger jest domyślnie włączony.
- `.env.example` (kopiowany jako wzór) ma `AUTH_COOKIE_SECURE=false` i `COMPOSE_PROFILES=dev`.

**Co zrobić:**
1. `application-prod.yaml` (aktywowany `SPRING_PROFILES_ACTIVE=prod`) wyłącza springdoc i wymusza `cookie.secure=true`.
2. Walidator startowy działający tylko w profilu `prod`. Wstawanie przerywa czytelny błąd, gdy:
   - pusty `AUTH_RSA_PRIVATE_KEY`;
   - `AUTH_ISSUER` zawiera `.local`;
   - `MAIL_HOST` to `mailpit` albo `localhost`;
   - `FOOTBALL_SYNC_LEAGUES` zawiera id mocka;
   - pusty `API_FOOTBALL_KEY`;
   - pusty `GOOGLE_CLIENT_IDS` i `APPLE_CLIENT_IDS` naraz.
   Test jednostkowy bez Dockera.
3. `.env.production.example` z bezpiecznymi wartościami i komentarzami (`COMPOSE_PROFILES=proxy`, `SPRING_PROFILES_ACTIVE=prod`,
   SES, `AUTH_COOKIE_SECURE=true`) oraz wpis w `CLAUDE.md` §8/§9.

---

## P1 — poważne

### P1-1 · Rozliczenie jednego meczu odpala tysiące listenerów naraz

- [x] zrobione

**Dlaczego:**
- `applyOutcomes` publikuje `UserPointsRecalculatedEvent` **na gracza**, a nasłuchują go cztery moduły (users, leaderboard, ranks, achievements).
  Każdy listener to osobny wątek wirtualny i osobna transakcja.
- Executor nie ma limitu, a Hikari ma `maximum-pool-size: 10`.
- Przy kilku tysiącach graczy i kilku meczach kończących się naraz pula się dławi. Dzieje się to dokładnie wtedy, gdy wszyscy otwierają
  aplikację po gwizdku. Listenery padają na timeout połączenia, patrz P0-3.

**Co zrobić:**
1. `spring.task.execution.simple.concurrency-limit` (np. 8) — ogranicza równoległe listenery asynchroniczne.
   Sprawdź, że nie dotyka `@Async` przy starcie (`ReferenceSyncService`, `ApiFootballAccountProbe`).
2. Pula Hikari do ~20. Postgres ma domyślnie `max_connections=100`, a instancja jest jedna.
3. Opcjonalnie, ⚖️ jeśli rusza kontrakt zdarzeń: jedno zdarzenie na mecz z listą graczy zamiast N zdarzeń.
   Zmienia to `shared.events`, więc najpierw propozycja.
4. Test obciążeniowy nie jest wymagany. Wystarczy integracyjny: rozliczenie 500 typów kończy się bez błędów połączenia przy limicie z pkt 1.

### P1-2 · Wszystkie joby `fixedDelay` idą na jednym wątku

- [x] zrobione

**Dlaczego:**
- Przy `spring.threads.virtual.enabled=true` Spring używa `SimpleAsyncTaskScheduler`. Jego dokumentacja mówi wprost:
  *„Scheduling with a fixed delay enforces execution on a single scheduler thread”*.
- Polling na żywo (60 s) czeka za statystykami, składami, tabelami i oknem meczów.
- `ApiFootballRateLimitInterceptor` potrafi uśpić ten wątek do 75 s, a push „GOL!” przychodzi z opóźnieniem.

**Co zrobić:**
- Odpytywanie na żywo przenieś na `fixedRate` albo na własny, osobny scheduler, żeby nie czekało za pozostałymi.
- Zachowaj własność „jedno wywołanie naraz” dla samego pollingu na żywo, bo dwa nakładające się przebiegi to podwójne zapytania.
- Dławik na kliencie zostaje jedynym miejscem pacingu (§10), niczego nie usypiaj w jobach.
- Opisz w `CLAUDE.md` §10.

### P1-3 · ⚖️ Rate-limit per IP obejmuje `/api/auth/refresh`

- [x] decyzja: wariant A (2026-09-24)
- [x] zrobione

**Dlaczego:**
- Dziś to 20 żądań na minutę na IP dla całego `/api/auth/`.
- Sieci komórkowe używają CGNAT, więc wielu graczy dzieli jeden adres, a każdy odświeża token co 15 min.
- Przy starcie część graczy dostanie 429 na odświeżeniu i wypadnie z sesji.

**Warianty:**
- **A (rekomendacja):** wyjęcie `/refresh` z limitu per IP. Wymaga ważnego refresh tokenu i ma rotację z wykrywaniem powtórzeń, więc
  zgadywanie nic nie da.
- **B:** osobny, wyższy limit dla `/refresh`.

Pamiętaj, że `RateLimitedPaths` zasila też dokumentację 429 w OpenAPI (§11, 2026-09-06), więc kontrakt musi pójść za zmianą.

### P1-4 · Mail wysyłany wewnątrz transakcji

- [x] zrobione

**Dlaczego:**
- `EmailCodeService.start`, `startEmailChange` i `startCurrentEmailCheck` są `@Transactional` i wołają `mailSender.send` w środku.
- Połączenie z bazą jest trzymane przez cały round-trip do SMTP, czyli do 3×5 s timeoutu. To łamie §7a pkt 2.

**Co zrobić:**
- Zapis kodu w wąskiej transakcji, wysyłka po commicie.
- Zachowaj kolejność z §11 (2026-09-06): `sendBudget` **przed** `budget.refill` i wystawienie kodu dla zajętego adresu bez wysyłki.
- Ustal, co zwraca endpoint, gdy SMTP padnie po zapisie kodu. Dziś to 500 przez catch-all.
- Testy `EmailCodeService` muszą zostać zielone bez zmiany asercji o `attemptsLeft` i `codeExpired`.

### P1-5 · Podwójne kliknięcie „zapisz typ” daje 500

- [x] zrobione

`DataIntegrityViolationException` (np. dwa równoległe `PUT /prediction` tego samego gracza) wpada w catch-all jako 500.
Zamień to na 409 `ProblemDetail`: w handlerze `predictions` albo globalnie, jeśli ma sens dla wszystkich modułów.
Maskowanie z §8 obowiązuje, bo komunikat Postgresa cytuje wartości. Dodaj test.

---

## P2 — API-Football: koszt i poprawność

### P2-1 · ⚖️ Korzystaj z tego, co `/fixtures?ids=` i tak zwraca

- [x] decyzja: tak, ale dopiero po dry-runie na prawdziwym API (2026-09-24)
- [ ] zrobione — zdarzenia na żywo od 2026-10-13; składy i statystyki z `ids` w kodzie od 2026-10-15
      (gałąź `football/fixture-details-from-ids`, opis w `docs/agent/api-football.md`). Przed wdrożeniem: jedno
      zapytanie `/fixtures?ids=` na prawdziwym kluczu o mecz zakończony i sprawdzenie, że `lineups[].startXI[].player.grid`
      i `statistics[].statistics[].type` mają ten sam kształt co osobne endpointy. Inny kształt = **ciche** puste składy.

**Dlaczego:**
- Odpowiedź na `/fixtures?ids=` (do 20 meczów) niesie przy każdym meczu także `events`, `lineups`, `statistics` i `players`.
- Polling na żywo już z tego endpointu korzysta, ale `FixtureDto` te pola wyrzuca.
- Dziś te same dane idą osobnymi zapytaniami:
  - `FixtureStatisticsSyncService`: ~48 zapytań na mecz, największy pojedynczy koszt;
  - `LineupSyncService`;
  - `eventsByFixture` przy każdym zakończeniu i przy każdym przemiataniu korekt.
- Przy ~6 rozgrywkach dzień meczowy to szacunkowo ~4–4,5 tys. zapytań, z czego ponad połowa do odzyskania.

**Co to otwiera:**
- strzelcy, asysty i kartki w `livePoints` na żywo (dziś celowo zero, §11, 2026-09-05);
- szybszy push o golu z nazwiskiem.

⚖️ Zmienia to reguły w `CLAUDE.md` §7c i §11, które opisują „zdarzenia tylko przy `FINISHED`”, więc zacznij od propozycji.

**Warunki techniczne:**
- najpierw P0-1;
- kształt zagnieżdżonych tablic potwierdź na prawdziwej odpowiedzi (patrz „Dry-run” niżej);
- mock musi je emitować.

### P2-2 · Tańsze przemiatanie korekt i tabel

- [x] zrobione

- `FixtureWindowSyncService.sweepCorrections` pobiera zdarzenia każdego meczu co 15 min przez 2 h, czyli ~8 razy.
  Wystarczy porównać wynik z okna z utrwalonym i dociągać zdarzenia tylko wtedy albo rzadziej. Po P2-1 temat znika.
- `StandingSyncService` chodzi co 30 min także w dni bez meczów. Pomijaj ligę, która od ostatniego przebiegu nie ma meczu
  `FINISHED` ani `LIVE`.

### P2-3 · ⚖️ Mecze przerwane (`ABD`) i przełożone (`PST`)

- [x] decyzja: ABD czeka 3 dni, PST nie odsłania typów (2026-09-24)
- [x] zrobione

- **`ABD` → `CANCELLED` → `VOID`** (`FixtureStatus`). Przerwane mecze bywają dokańczane pod tym samym id, a wtedy przyjdą dwa pushe
  („unieważniony”, a potem „zdobyłeś N”) i dwie korekty rankingu. Warianty:
  - `ABD` jako osobny stan bez rozliczenia przez X dni;
  - obecne zachowanie plus wyciszenie pushy dla `ABD`.
- **`PST`** liczy się jako zablokowany (`PredictionLock`: `!upcoming()`), więc cudze typy są widoczne. Po wyznaczeniu nowej daty
  typowanie otwiera się ponownie, co pozwala skopiować cudze typy. Warianty:
  - nie odsłaniać typów dla `PST`;
  - nie otwierać ponownie raz zablokowanego meczu.

---

## O · Poza kodem — dla człowieka

Claude Code tego nie zrobi, co najwyżej przygotuje skrypt albo opis.

- [ ] **O-1 Plan API-Football.** Darmowy **nie ma bieżącego sezonu** (tylko 2022–2024) i ma 100 zapytań na dobę.
      Minimum to **Pro** (7 500 na dobę, 300 na minutę).
- [x] **O-2 Amazon SES:** domena `fiply.app` zweryfikowana 2026-10-10 w regionie **eu-north-1** (Sztokholm; nowe konto AWS
      jest przypięte do jednego regionu): DKIM, `MAIL FROM` `mail.fiply.app`, DMARC `p=none` w strefie DNS OVH, dane SMTP
      (`fiply-ses-smtp`, polityka inline `ses:SendRawEmail`) w menedżerze haseł, test na Gmaila: SPF, DKIM i DMARC = PASS.
      **Produkcja przyznana 2026-10-11**: 50 000 maili na dobę, 14 na sekundę. Lista wykluczeń
      (Configuration → Suppression list) włączona dla Bounce i Complaint. Ścieżka wniosku: (SES → Account dashboard → Request production access; Transactional,
      `https://fiply.app`, kontakt `contact@fiply.app`). Najlepiej po uruchomieniu strony, bo AWS bywa, że ją sprawdza.
      Bez tego kody logowania idą tylko na zweryfikowane adresy. Tekst do pola „Use case description”:

      ```
      Fiply is a football score prediction app (iOS, Android, web) in pre-launch. Users predict
      match results and compete in private groups; there is no betting or real money.

      We use Amazon SES exclusively for transactional email sent from noreply@fiply.app:
      - 6-digit sign-in codes (passwordless login; the user requests the code themselves),
      - verification codes when a user changes their email address,
      - a link to a personal data export the user requested (GDPR).

      We never send marketing or bulk email and never use purchased lists. Every message is
      triggered by the recipient's own action in the app. Sending is rate-limited per address
      (max 1 code per minute and 5 per hour) and per IP.

      Expected volume: a few hundred emails per day at launch, growing to a few thousand.

      Bounces and complaints: we keep the SES account-level suppression list enabled, monitor
      bounce and complaint rates in the SES reputation dashboard, and investigate any increase.
      The domain is authenticated with DKIM, a custom MAIL FROM domain (mail.fiply.app) and DMARC.
      ```
      Po kilku tygodniach bez problemów: DMARC na `p=quarantine`.
- [#35](https://github.com/fiply-organization/fiply-backend/issues/35) **O-3 Kopie zapasowe Postgresa:** `pg_dump` z cronem na zewnętrzny storage plus snapshoty wolumenu i **jedna próba odtworzenia**.
      Skrypty są w `deploy/` (2026-10-05, przetestowane na kontenerze Postgresa 16); zostaje konfiguracja na serwerze
      — kroki w `docs/DO-USTAWIENIA.md` §2. Redisa kopiować nie trzeba: ranking odbudowuje nocne uzgadnianie punktów,
      a reszta (limity, linki eksportu) jest ulotna z założenia.
- [#36](https://github.com/fiply-organization/fiply-backend/issues/36) **O-4 Monitoring:** uptime, alert na ERROR (np. Sentry) i alert na stan puli API-Football (`ApiFootballHealthIndicator` już go zna).
      **Stan 2026-10-19:** uptime na UptimeRobot (konto usera, co 5 min): `https://api.fiply.app/api/competitions/39/standings`,
      to samo na `dev-api` (publiczny odczyt sięgający bazy; `/actuator/health` nie jest wystawiony na zewnątrz) i `https://fiply.app/`.
      Alert nieudanej kopii bazy na healthchecks.io (`DO-USTAWIENIA.md`, #35). Zostały: alert na ERROR, stan puli API-Football, porządki na serwerze.
- [ ] **O-5 Zamrożenie migracji w dniu deployu.** Zaktualizuj `CLAUDE.md` §6: od teraz „nowy schemat = nowa wersja”.
      Wykreśl z instrukcji `docker compose down -v` dla serwera — tam kasuje bazę.
- [ ] **O-6 CI przed deployem:** `gh workflow run ci.yml` (§12) i zielony wynik z liczbą testów.

## Dry-run na prawdziwym API (po P0-1, przed startem)

Status prowadzi [#37](https://github.com/fiply-organization/fiply-backend/issues/37); lista niżej to opis, co sprawdzić.

Staging z prawdziwym kluczem przez **jeden pełny dzień meczowy**. Sprawdź w logach i w bazie:

- `ApiFootballAccountProbe` loguje plan, `active=true` i zużycie doby.
- `leagues` i `seasons` mają `current` i sensowne flagi `covers_*` dla każdej ligi z `FOOTBALL_SYNC_LEAGUES`.
- `fixtures` pokrywa okno −1/+7 dni, a harmonogram sezonu zawiera przyszłe rundy.
- Mecz przechodzi `NS → 1H → HT → 2H → FT`, jest ogłoszony, rozliczony, a punkty są w `users`, w Redisie i w `player_rank_seasons`.
- `/players` zbiera wszystkie strony, bez WARN-a o obcięciu.
- Nie ma odpowiedzi z `errors`, które trafiły w gołe `ApiFootballException`. Każdy nowy klucz błędu dopisz do klasyfikacji (§10).
- Dzienne zużycie zgadza się z szacunkiem i mieści w planie.
- Przy pierwszym finale po karnych albo pierwszym meczu fazy ligowej LM: brzmienie `comments` (`"Penalty Shootout"`) i opisów tabeli
      (§5, `docs/todo.md` §2) jest takie, jak zakłada kod.

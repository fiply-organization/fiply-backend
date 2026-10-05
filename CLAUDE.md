# CLAUDE.md — kontekst projektu dla agenta

Ten plik mówi **jak** budujemy: architektura, konwencje, decyzje i ich uzasadnienia.
Zapisane tu decyzje są **już podjęte** — nie podważaj ich bez wyraźnej prośby użytkownika.
Sekcja §11 to decyzje **otwarte** — dopytaj, zanim zaimplementujesz.

**Czego tu NIE ma i nie powinno być:** kroniki zrobionych faz ani inwentarza klas
i endpointów. To wyczytasz z kodu szybciej i pewniej, a odpisane do dokumentu zaczyna
kłamać w tygodniu, w którym ktoś zmieni kod i zapomni o pliku.

**Źródła prawdy:**

| Pytanie | Plik |
|---|---|
| Jak budujemy, co zdecydowaliśmy | ten plik |
| Co zostało do zbudowania i w jakiej kolejności | `todo.md` |
| Co trzeba naprawić przed pierwszym wdrożeniem (ma pierwszeństwo) | `prod-readiness.md` |
| Co człowiek musi ustawić sam: zmienne, reset bazy, zmiany w aplikacji, czekające decyzje | `DO-USTAWIENIA.md` |
| Jak działa auth, jakie decyzje za nim stoją | `auth-plan.md` |
| Czego oczekuje front w zakładce „Typy" | `api-widoki.md` + `widoki.pdf` (makiety) |
| Czego front oczekuje w zakładce „Profil" | `api-widoki-profil.md` + `api-widoki-profil.pdf` |
| Przegląd architektury: hub, duplikaty, linie cięcia | `architektura-przeglad.md` (archiwalny) |
| Co jest zaimplementowane | **kod**; requesty ręczne w `http/auth.http`, `http/typing.http` |

Przy rozbieżności `typowanie_opis_techniczny.md` vs `widoki.pdf` wygrywa makieta — ale dopytaj.

---

## 1. Czym jest projekt

Aplikacja typerska piłkarska (prediction game). Użytkownik typuje wyniki meczów
i rynki sezonowe; za trafienia dostaje punkty. Gra toczy się w grupach.
Dane piłkarskie pochodzą z **API-Football** (źródło prawdy, my cache'ujemy).

Klienci: web (React), iOS + Android (React Native + Expo). To repo = **backend**.

---

## 2. Architektura

**Modularny monolit** na Spring Boot 4.1 + **Spring Modulith** (Java 25).
Jeden deployowalny artefakt, twarde granice modułów w środku.

Zasada żelazna: **moduły komunikują się przez publiczne API modułu i zdarzenia
(ApplicationEvents), NIGDY przez wspólne tabele ani wewnętrzne klasy innego
modułu.** `ApplicationModules.verify()` pilnuje tego w testach — naruszenie = czerwony test.

Moduły (`com.typer.<moduł>`); kolumna „zależy od" to **faktyczna** zawartość
`allowedDependencies` w `package-info.java` — jeśli zmieniasz, zmień w obu miejscach:

| moduł | zależy od | odpowiedzialność |
|---|---|---|
| `football` | `shared` | sync + odczyt danych z API-Football; scheduler, cache. Profil I/O-heavy. **Pierwszy kandydat do wydzielenia** — trzymaj najczystiej. |
| `users` | `shared` | profil, punkty, rangi. Tożsamość passwordless (§7a). |
| `groups` | `shared`, `users`, `notifications` | grupy, członkostwo, ligi grupy, `PointRuleset`. Zależność od `users` wyłącznie prezentacyjna (nick/avatar członka); od `notifications` dla pusha do właściciela, gdy ktoś dołączy kodem (§7c). |
| `predictions` | `shared`, `football`, `groups`, `users`, `notifications` | typy usera; walidacja deadline'u, zamrażanie `oddSnapshot`. Warstwa społeczna ekranu meczu. |
| `scoring` | `shared`, `predictions`, `football`, `groups` | rozliczanie po meczu, aktualizacja rankingów. |
| `leaderboard` | `shared`, `users`, `groups`, `friends`, `predictions`, `ranks` | ranking globalny i znajomych na Redis (sorted set punktów **całkowitych**, zasilany `UserPointsRecalculatedEvent`); ranking grupy liczony z sezonów grupy przez `PlayerTallyApi` z `predictions` (§11, 2026-09-28); tabela graczy według rangi przez `RankLadderApi` z `ranks` (§11, 2026-09-29). |
| `friends` | `shared`, `users`, `notifications` | znajomi: zaproszenie, akceptacja, osobisty link. Daje **wyłącznie** zakładkę „Znajomi” w rankingu (decyzja aplikacji 50) — widoczności cudzych typów i profili nie zmienia, ta zostaje przy wspólnej grupie. |
| `notifications` | `shared` | **wyłącznie dostarczanie**: rejestr device-tokenów + wysyłka push. Nie wie nic o meczach ani typach. |
| `ranks` | `shared`, `predictions` | drabinka rang (27 progów) w **sezonach rang** (jesień/wiosna), pasek dywizji, historia awansów/spadków i wykres dnia. Pasek rusza się ze **skutecznością z okna ostatnich 50 rozliczonych typów meczowych** względem oczekiwań dywizji, więc spada tak samo jak rośnie (§11, 2026-09-29). |
| `achievements` | `shared`, `predictions` | odznaki (12 progów na czterech licznikach). Nadawane po rozliczeniu, **bez punktów** — nie zmieniają gry. Pusha o odznace **nie ma** (decyzja aplikacji 71, przyjęta przez usera 2026-10-05), więc moduł nie zależy od `notifications`. |
| `shared` | — | wspólne typy bazowe i typy zdarzeń. BEZ logiki domenowej. |

`config` to nie moduł Modulitha, tylko konfiguracja aplikacji (`SecurityConfig`,
`ClockConfig`, `AppJwtAuthenticationConverter`, `OpenApiConfig`).

**Zależność od `users` jest WYŁĄCZNIE prezentacyjna.** Mają ją `groups`, `predictions`,
`leaderboard` i `friends`, i w każdym z nich sprowadza się do jednego `UsersDirectoryAdapter`, który woła
`UsersApi` po nick i avatar — nic więcej stamtąd nie przechodzi. Jedyny dodatek to `UsersApi.isActive`
(2026-09-28), którym `friends` odmawia zaproszenia do konta, którego nie ma albo które usunięto.
**Tożsamości zalogowanego usera tą drogą NIE bierzemy**: kontekst idzie wprost z `sub` w JWT
(`UUID.fromString(jwt.getSubject())` w adapterach `CurrentUserPort`) — `sub` **jest** `users.id`.
Nie poszerzaj tej zależności „dla wygody"; `notifications` i `scoring` nie zależą od `users`
w ogóle i mają tak zostać.

Dlaczego `predictions` w ogóle tę zależność dostał (decyzja 2026-08-01): przez
`UsersApi.findByIds(...) → UserRef{id, login, avatarUrl}`, bo ranking meczu i porównanie typów
muszą wypisać **cudzy nick i avatar**. Granica jest wąska celowo: `UsersApi` oddaje wyłącznie
dane do wyświetlenia, nigdy punktów ani tożsamości. Rozważany był wariant odwrotny (rankingi
w `leaderboard`) i **został odrzucony** — wymuszałby wystawienie **cudzych predykcji** przez
publiczne API `predictions`, czyli moduł-właściciel reguły „widoczne po locku i tylko dla
współczłonka grupy" oddawałby wrażliwe dane przez granicę, a egzekwowanie reguły
wywędrowałoby gdzie indziej. **Dane i reguła zostają w jednym module.**

Kto czym włada w URL-ach:
`football` → `/api/sports/**`, `/api/competitions/{id}/{standings,leaders,players,teams}`,
`/api/fixtures/{id}/**` (katalog: detal, `players`, `lineups`, `stats`, `form`, `events`);
`predictions` → `/api/fixtures/{id}/{prediction*,predictions/**,ranking}`,
`/api/competitions/{id}/{fixtures,season-markets,season-predictions}`, `/api/competitions/counts`,
`/api/me/{fixtures/days,season-markets,compare/{userId}}`, `/api/users/{userId}/{predictions,stats/**}`
(rozliczone typy i statystyki współczłonka grupy — ta sama reguła widoczności co porównanie, obcy dostaje 404);
`groups` → `/api/groups/**`, `/api/me/groups`;
`notifications` → `/api/me/devices` (`DeviceController`)
i `/api/me/notification-settings` (`NotificationSettingsController`) — **osobne kontrolery celowo**,
żeby żaden nie mapował gołego `/api/me` i nie zagarniał cudzych podścieżek;
`ranks` → `/api/me/rank/**` i `/api/users/{userId}/rank/**` (współczłonek grupy albo ja; obcy dostaje 404);
`friends` → `/api/me/friends/**`;
`leaderboard` → `/api/leaderboard` i `/api/leaderboard/ladder` (tabela rangi); `groups` dodatkowo `/api/scoring-rules` (publiczne, z rulesetu);
`users` → `/api/auth/**`, `/api/avatars` (publiczna lista do wyboru) i `/api/me/account/**`
(`AccountController` — konto zalogowanego gracza; **nie** goły `/api/me`, z tego samego powodu
co przy `notifications`).

**Reguła kierunku, gdy endpoint katalogowy zaczyna znać usera:** `football` zależy wyłącznie
od `shared`, więc nie odfiltruje niczego po typach ani grupach. Taki endpoint **przenosi się
do `predictions`** (tak zawędrowały tam `/api/competitions/{id}/fixtures` i `counts`), a nie
odwrotnie — nie dokładaj `predictions`/`groups` do zależności `football`.

### 2a. Kryteria gotowości modułu do wydzielenia

Modulith to **rampa** do mikroserwisów, nie cel sam w sobie. Zasada nawyku:
**projektuj każdy moduł tak, jakby jutro miał wyjechać na własny serwis.**
Moduł jest gotowy, gdy spełnia wszystkie poniższe:

1. **Własne tabele.** Czyta/pisze tylko swoje — ZERO joinów do tabel innego modułu.
   Cudze dane bierzesz przez jego API albo zdarzenia, nigdy SQL-em po jego tabelach.
2. **Komunikacja przez zdarzenia.** Reakcje na zmiany w innym module idą przez
   `ApplicationEvents` (externalizowalne na broker przez `event_publication`).
3. **Synchroniczne zależności schowane za interfejsem.** Gdzie request/response jest
   nieunikniony („daj fixture po id"), wołaj przez **port zdefiniowany w module wołającym**,
   z **lokalnym rekordem widoku** — żeby podmienić impl na klienta REST/gRPC bez ruszania logiki.
4. **Idempotentne, at-least-once listenery.** Listener znosi duplikaty i zmianę kolejności.
5. **`shared` bez przecieków.** Tylko czyste typy bazowe i typy zdarzeń.
6. **Brak współdzielonego stanu w pamięci** (statyki, wspólny cache) z innym modułem.
7. **Granice zielone w teście.**

### 2b. Ponawianie zdarzeń (2026-09-24)

Punkt 4 wyżej przestał być teorią w dniu, w którym listener zaczął być **ponawiany naprawdę**.
Wcześniej upadły listener zostawiał publikację niedokończoną i nic jej nie podnosiło — a mecz już
ogłoszony jako `FINISHED` nie wraca do rozliczenia inną drogą, więc zostawał nierozliczony na zawsze.
Cztery rzeczy trzymają to dziś razem:

- **Do rejestru trafiają wyłącznie `@ApplicationModuleListener`**
  (`spring.modulith.events.registry-trigger-annotation`). Wysyłki pushy (`@TransactionalEventListener`
  w fazie `AFTER_COMMIT`, §7c) są **poza rejestrem celowo**: push jest *at-most-once*, bo spóźniony
  albo podwójny „GOL!" jest gorszy niż żaden, a zdarzenia `FixtureSettled`/`FixtureGoalDetected`
  z pełną listą graczy przestały puchnąć w tabeli.
- **Upadłą publikację ponawia `config/EventPublicationResubmitter`** co `app.events.resubmit-interval`
  (5 min), gdy jest starsza niż `resubmit-min-age`. Publikację osieroconą przez ubity proces
  (`PUBLISHED`/`PROCESSING`/`RESUBMITTED` dłużej niż `EVENTS_STALE_AFTER`, 15 min) Modulith sam
  przestawia na `FAILED`, więc ten sam job podnosi też to, co przerwał restart —
  `republish-outstanding-events-on-restart` jest **wyłączone**, żeby nie robić tego dwiema drogami.
  Limitu prób **nie ma** celowo: nierozliczony mecz jest gorszy niż powtarzający się ERROR w logu.
- **Zakończona publikacja jest kasowana** (`completion-mode: delete`), więc `event_publication`
  trzyma wyłącznie to, co jeszcze czeka albo padło.
- ⚠️ **Listener ze skutkiem zewnętrznym musi być idempotentny albo odrzucić spóźnione wejście.**
  Takie w rejestrze są dwa: `PredictionNotifier.onScoreChanged` i `onKickedOff` (2026-09-28) — same nie
  wysyłają, ale wyzwalają push o golu i o starcie meczu, więc zdarzenie starsze niż 3 minuty pomijają
  (ponowienie przychodzi najwcześniej po 5).
  Dokładając `@ApplicationModuleListener`, który wysyła maila, push albo cokolwiek poza naszą bazą,
  **zdecyduj to samo**; ponowienie przyjdzie na pewno, pytanie tylko kiedy.

**Listenery asynchroniczne chodzą na ograniczonej puli z kolejką, nie na wątkach wirtualnych**
(2026-09-24). Rozliczenie meczu publikuje `UserPointsRecalculatedEvent` **na gracza**, a słuchają go
cztery moduły — przy kilku tysiącach graczy to tysiące transakcji naraz. Na nieograniczonym executorze
każda brała osobny wątek i czekała na połączenie z puli Hikari, więc listenery padały na timeout
dokładnie wtedy, gdy wszyscy otwierają aplikację po gwizdku (test z 500 graczami: 1968 czekających,
dociera 22). Dziś `config/AsyncConfig` wystawia `ThreadPoolTaskExecutor` z
`spring.task.execution.pool.core-size` (`ASYNC_POOL_SIZE`, 8) i **nieograniczoną kolejką**, a Hikari ma
`DB_POOL_SIZE` (20), żeby dla requestów zostało miejsce obok listenerów. Trzy rzeczy, o których trzeba
wiedzieć:

- ⚠️ **Nie zastępuj tego `spring.task.execution.simple.concurrency-limit`.** Tamten limit **blokuje
  wątek zlecający**, a rozliczenie zleca tysiące zadań z wnętrza własnego slotu (po commicie, w tym
  samym wątku). Kilka meczów kończących się naraz zajmuje wszystkie sloty rozliczeniami, które czekają
  na wolny slot — zakleszczenie. Kolejka nie blokuje nikogo.
- ⚠️ **Bean musi się nazywać także `taskExecutor`.** Gdy definiujemy własny executor, Boot wycofuje
  swój razem z konfiguratorem `@Async`, a Spring szuka wtedy **unikalnego** `TaskExecutor` albo beana
  `taskExecutor`. Unikalnego nie ma (scheduler też jest executorem), więc bez nazwy `@Async` **po cichu
  tworzy nieograniczony `SimpleAsyncTaskExecutor`** — dokładnie ten, przed którym uciekamy. Pilnuje
  tego `SettlementFanOutIntegrationTest`, licząc zadania wykonane na naszej puli.
- Właściwości `spring.task.execution.pool.*` są w dokumentacji Boota opisane jako ignorowane przy
  wątkach wirtualnych — **u nas działają**, bo pulę budujemy jawnie z `ThreadPoolTaskExecutorBuilder`.
  Startowe `@Async` (`ReferenceSyncService`, `ApiFootballAccountProbe`) zajmują na ten czas jeden z ośmiu
  wątków; reszta obsługuje listenery.

---

## 3. Stack

- Spring Boot 4.1.0 (Spring Framework 7) + Spring Modulith, **Java 25**, **Gradle**
- PostgreSQL 16 (dane aplikacji), Flyway (migracje), `ddl-auto: validate`
- Redis 7 — rate-limit, cache **oraz leaderboardy** (`LeaderboardStore`: sorted set + skrypt Lua)
- **Auth passwordless** — backend **sam wystawia i waliduje JWT** (§7a), brak zewnętrznego IdP
- Mail (kod logowania): dev Mailpit, prod Amazon SES SMTP
- Docker Compose (cała infra lokalnie), springdoc-openapi 2.8.6

---

## 4. Model domeny

Pełny docelowy model w `db-uml.txt`. **Poniżej to, co realnie istnieje w bazie** —
migracje `V1`–`V9`, 30 tabel (29 aplikacyjnych + `event_publication` Modulitha):

**Jeden plik migracji na moduł, w kolejności zależności** (uporządkowane 2026-08-02):

- **`V1`** — `event_publication` (Modulith).
- **`V2` (users)** — `users` (z `points_calculated_at`; `login_generated` ma `DEFAULT FALSE`, bo encja
  zawsze zapisuje je jawnie, a ręczny insert to konto założone celowo), `user_identities`, `refresh_tokens`,
  `email_login_codes`.
- **`V3` (football)** — `leagues`, `seasons` (+ pięć flag `covers_*`, §10, i `history_synced_at`),
  `teams` i `players` (+ generowane `search_name`, §10), `fixtures`
  (+ `version` = optimistic locking, `winner_side`, `penalty_home`/`penalty_away`),
  `fixture_events`, `season_team_results` (etap poprzedniego sezonu, §10), `clean_sheet_backlog` (§10),
  `standings`, `player_statistics`,
  `fixture_lineups`, `fixture_lineup_players`, `fixture_statistics`, `fixture_predictions`.
- **`V4` (groups)** — `point_rulesets` (+ seed domyślnego), `groups`, `group_members`,
  `group_leagues` (wiersz na **sezon**, `finished_at` po jego końcu; najwyżej jeden aktywny na rozgrywki),
  `group_season_members` (skład grupy zamrożony w chwili końca sezonu).
- **`V5` (predictions)** — `user_predictions` (+ `max_points` do skuteczności, `fixture_season_year`,
  snapshot sezonu meczu, i `held_at`, typ wstrzymany przez przełożenie, §5), `season_market_results`.
- **`V6` (notifications)** — `device_tokens`, `notification_settings` (przełącznik per rodzaj pusha:
  `match_start`, `match_goals`, `match_results`, `friends`, `groups` — wszystkie `DEFAULT TRUE`).
- **`V7` (ranks)** — `rank_seasons` (sezon rang: daty i `frozen_at`), `player_rank_seasons` (stan gracza
  w sezonie: dywizja, pasek, tarcza, skuteczność, szczyt), `rank_changes` (awanse i spadki) i `rank_days`
  (stan na koniec każdego dnia z typami, do wykresu i do wczorajszej pozycji w tabeli rangi). Wszystkie trzy tabele gracza są **wynikiem przeliczenia
  od zera** (§11, 2026-09-29), więc zmiana wzoru nie wymaga migracji danych.
- **`V8` (achievements)** — `user_achievements` (`UNIQUE (user_id, code)`). **Tabeli odznak NIE MA**
  i nie powinno być: katalog to enum `Achievement`, dokładnie z tego samego powodu co przy
  `season_markets` (§4 wyżej) — tabela byłaby stanem do seedowania, który rozjeżdża się z kodem.
- **`V9` (friends)** — `friendships` (jeden wiersz na parę: zaproszenie ma `accepted_at = NULL`,
  znajomość ma datę; unikat na `(LEAST, GREATEST)` obu id, więc para nie ma dwóch wierszy w dwóch
  kierunkach) i `friend_links` (kod osobistego linku, jeden na gracza, powstaje przy pierwszym odczycie).

Dopisując tabelę, **dopisz ją do pliku swojego modułu** — nie twórz nowej wersji. Nowy moduł
dostaje nowy plik na końcu (tak powstało `V7` razem z modułem `ranks`).

**Planowane, tabel NIE MA** (nie zakładaj, że istnieją): `Country`, `Venue`, `Odds`,
`Bookmaker`, `Injury`, `Transfer`, `TeamStatistics`, `Achievement`, `UserAchievement`,
`UserFavorite{Team,League,Player}`, `Notification`, `CurrencyTransaction`.

**`season_markets` NIE ISTNIEJE i nie powinno** (decyzja 2026-08-01). Rynek sezonowy nie ma
własnego stanu do przechowania: *które* rynki istnieją mówi enum `SeasonMarketType`,
*czy* są dostępne wynika z **kształtu sezonu** (`SeasonInfo`: `singleTable`, `relegationZone`,
`knockout`, `decidedByFinal`) — 6 rynków w lidze (mistrz i spadkowicz, **bez drugiego miejsca**),
6 w pucharze (finał wyłania zwycięzcę i drugie miejsce, ale nikogo nie degraduje), 4 w fazie
grupowej (rank restartuje się w każdej grupie), 8 w rozgrywce z fazą ligową (§11, 2026-09-06),
*deadline* liczy się **per rynek** z tego samego kształtu, a *status* z deadline'u. Persystujemy
wyłącznie **rozstrzygnięcie** — `season_market_results`. Tabela rynków byłaby stanem, który
trzeba seedować i pilnować, żeby nie rozjechał się z enumem.

Kluczowe decyzje modelowe:
- **Season należy do League** → `Standing`/`PlayerStatistics` NIE mają `leagueId`
  (liga wynika z sezonu).
- **`Player.teamId` = denormalizowany „obecny klub"** (nullable). Historia przez
  `PlayerStatistics(season, team)`. `PlayerTeamSeason` to opcja post-MVP.
- **`teams` NIE ma FK do ligi** (drużyna gra w wielu rozgrywkach). Skład rozgrywek
  wyprowadzamy z `fixtures` bieżącego sezonu — działa też dla pucharów bez tabeli.
- **Referencje między modułami po `apiId` football**, nie po naszych UUID-ach:
  `user_predictions.fixture_api_id`, `group_leagues.league_api_id`, ścieżki REST.
  Zero cross-module FK (§2a.1).
- **Sezon identyfikujemy parą `(league_api_id, season_year)`, nie „season apiId"**
  (korekta 2026-08-01). API-Football **nie ma identyfikatorów sezonów** — sezon to
  `(liga, rok)`, i tak też wygląda nasza tabela `seasons` (`UNIQUE(league_id, year)`).
  Pierwotna kolumna `user_predictions.season_api_id` była projektowana zawczasu i nie miała
  czym się wypełnić: jedna wartość na ligę kolidowałaby między latami w partial unique.
  Nie sięgaj po `seasons.id` — to wewnętrzny surogat modułu `football`.
- **Predykcja nie ma kolumny statusu** — stan jest pochodny: saved = wiersz istnieje,
  locked = `now ≥ kickoff`, resolved/void = kolumny `result`/`outcome`.

---

## 5. REGUŁY SCORINGU (serce aplikacji — czytaj uważnie)

**DECYZJA (2026-07-05): MVP = punktacja STAŁA; kursy wracają POST-MVP.**

- **Punktacja stała** (decyzja usera 2026-09-25). Zakłady meczowe z `PointRuleset` (domyślny
  `isDefault = true`, seed w `V4`): dokładny wynik = **4 pkt**; sam poprawny rezultat (zwycięzca/remis)
  = **2 pkt** (nigdy oba naraz); strzelec = **2**; asysta = **2**; kartki = **1**. Pudło = 0, **nigdy ujemne**.
- **Punktacja jest jedna dla wszystkich i API jej nie zmienia** (decyzja usera 2026-09-28). Własnej
  punktacji grupy **nie ma**: zniknęły `/api/groups/{id}/scoring-rules` (odczyt, zapis i reset),
  `groups.ruleset_id` i `pointsPerGroup` w wyniku typu. W `point_rulesets` jest wyłącznie wiersz domyślny,
  a stawki zmienia **migracja**, nie endpoint — nikt, łącznie z właścicielem grupy i adminem, nie przestawi
  ich z aplikacji. Pilnuje tego `OpenApiContractTest` (jedyna operacja ze `scoring-rules` w ścieżce to
  publiczny `GET /api/scoring-rules`). Nie przywracaj żadnego z tych endpointów bez nowej decyzji.
- **Rynki sezonowe mają własną tabelę, niezależną od rulesetu** — `groups.SeasonMarketScoring`,
  `switch` bez `default`, więc nowy rynek bez ceny się nie skompiluje. Cena zależy od rynku i od tego,
  czy rozgrywki rozstrzyga finał (`decidedByFinal`):

  | rynek | liga (np. La Liga) | rozgrywki z finałem (puchar, LM/LE/LK) |
  |---|---|---|
  | `COMPETITION_WINNER` | 30 | 20 (zwycięzca finału) |
  | `RUNNER_UP` | — | 10 (przegrany finalista) |
  | `WORST_RELEGATED` | 15 | — |
  | `LEAGUE_PHASE_WINNER` / `LEAGUE_PHASE_LAST` | — | 30 / 15 (jak mistrz i spadkowicz ligi) |
  | `TOP_SCORER` | 20 | 20 |
  | `TOP_ASSISTS`, `MOST_CLEAN_SHEETS_GK`, `MOST_CLEAN_SHEETS_DEF` | 10 | 10 |

  Tabeli **nie ma w `point_rulesets`** (kolumna `season_market_points` wypadła): rynek płaci wszędzie
  tyle samo. `/api/scoring-rules` pokazuje tabelę
  (`seasonMarkets`), a karta rynku niesie `pointsForHit` policzone dla swoich rozgrywek — aplikacja nie
  składa ceny sama z `decidedByFinal`, bo reguła gry ma jedną implementację (ta sama zasada co przy
  `livePoints`, §11).
- **Kartki (bucket), na cały mecz — obie drużyny razem, każde zdarzenie kartkowe osobno** (decyzja
  usera 2026-09-24, wdrożone 2026-09-28): `NONE` = 0, `ONE_TO_FOUR` = 1–4, `FIVE_OR_MORE` = ≥5
  (dokładnie 5 → `FIVE_OR_MORE`). Wartości są w bazie jako napisy bez CHECK-a, więc zmiana progów
  czy nazw nie ma migracji — **stara baza deweloperska z `UNDER_3`/`OVER_3` wymaga `docker compose down -v`**.
- **Strzelec/asysta:** karny **się liczy**; gol samobójczy i niestrzelony karny **NIE**.
  AET/PEN rozliczane po wyniku z 90 minut (`score.fulltime` → `fulltime_home/away`).
  ⚠️ **Karny z SERII rzutów karnych nie liczy się w ogóle** (2026-09-13). Karny w grze zmienia wynik,
  a konwersja w serii rozstrzyga tylko awans — więc zaliczanie jej strzelcowi przeczyłoby zdaniu
  wyżej: obstawiający dostawałby trafienie za gola, którego nie widać na tablicy, z której liczymy
  zakład na wynik. Rozróżnia je **wyłącznie `fixture_events.comments`** (`"Penalty Shootout"`);
  `detail` mówi w obu przypadkach `Penalty`, a minuta nie pomaga, bo gol w dogrywce **ma się liczyć**.
  Regułę trzyma `FixtureEvent.isScoringGoal()` i **te same zapytania agregujące**
  (`countSeasonGoals`/`countSeasonAssists` dostają `SHOOTOUT_COMMENT` parametrem, tak samo jak
  `NON_SCORING_GOAL_DETAILS`) — trafienie tylko w jedną z tych dwóch ścieżek rozjeżdża kartę meczu
  z koroną strzelców.
  ⚠️ **Nie zweryfikowane na produkcyjnym API** — dokumentacja dostawcy jest za Cloudflare, a mock
  serii karnych nie modeluje (`comments` zawsze `null`). Filtr jest celowo **fail-safe**: jeśli
  dostawca tych zdarzeń nie wysyła albo nazywa je inaczej, nic nie odsiewa i zachowanie zostaje
  dzisiejsze. Przy pierwszym finale po karnych warto zajrzeć w `fixture_events.comments`
  i dopisać brzmienie, jeśli jest inne.
  Ten sam znacznik rysuje oś czasu (2026-09-24): `FixtureEventInfo.period` to `FIRST_HALF`/`SECOND_HALF`/
  `EXTRA_TIME` z minuty i **`PENALTIES` wyłącznie z `comments`**, kopnięcia serii idą na końcu w kolejności
  wykonania (wszystkie mają minutę 120, więc rozstrzyga kolejność zapisu), a `FixtureDetailView` niesie
  karne i `extraTime` ze statusu dostawcy (`ET`/`BT`/`P`/`AET`/`PEN`), bo dogrywka bez zdarzeń po 90.
  minucie inaczej byłaby niewidoczna.
- **Kursy = POST-MVP:** schema jest forward-compatible (`user_predictions.odd_snapshot
  NUMERIC NULL`, `point_rulesets.odd_multiplier NUMERIC NULL`, `odds_bookmaker_api_id NULL`).
  W MVP NIE liczymy punktów z kursów; przejście na `round(oddSnapshot * oddMultiplier)`
  ma się odbyć bez łamiącej migracji.
- **Jedna predykcja na `(user, mecz/sezon, type)` — NIE per grupa** (shared prediction).
  To rozwiązuje farming: globalny wynik liczony raz.
- **4 zakłady meczowe są NIEZALEŻNE** (decyzja 2026-07-28). Wynik nie jest obowiązkowy;
  „tylko strzelec" to poprawny zapis. Kontrakt zapisu: `homeGoals`/`awayGoals` **oba naraz
  albo żadne** (400), **min. jeden z 4 zakładów** (400). Pusty `{}` **NIE kasuje typu** —
  żeby zgubione ciało requestu nie wyczyściło 4/4.
- **Typ można zmienić, ale nie wycofać** (decyzja produktowa 2026-09-24). Pole pominięte w zapisie
  **zostawia zakład, jaki był** — dotyczy i meczu, i rynków sezonowych; `DELETE` typu nie powstanie.
  Przy rynkach sezonowych to nie kosmetyka: od kiedy terminy są per rynek (§11, 2026-09-06), zapis
  rynków finału w lutym nie może zawierać rynków zamkniętych w sierpniu, więc dawne „pominięty =
  usunięty" kasowało graczowi sierpniowe typy. Z tego samego powodu reguła „jeden klub nie może być
  naraz…" sprawdza **stan po zapisie** (zachowane typy plus nowe), a nie samą treść requestu.
- **Punkty liczone raz:** `globalPoints` wg domyślnego rulesetu; scoring zapisuje granularny `outcome`
  (`EXACT_HIT`/`WINNER_HIT`/`HIT`/`MISS`/`VOID`) + `globalPoints` na predykcji; suma zasila
  `User.points` przez event `UserPointsRecalculatedEvent` (**total absolutny**). Punktów grupowych
  osobno od globalnych **nie ma** — grupa różni się tylko tym, kogo i które rozgrywki liczy.
- **„Skuteczność" to punkty zdobyte ÷ maksimum możliwe z rozliczonych typów** (decyzja aplikacji 20, K70,
  wdrożone 2026-09-28; zastępuje „odsetek trafionych" z 2026-08-22). Samo trafienie rezultatu daje więc
  połowę dokładnego wyniku, a nie całe trafienie. Maksimum zapisuje rozliczenie na typie
  (`user_predictions.max_points`, `BetOutcome.maxPoints`): przy zakładzie meczowym to najlepszy wynik
  z rulesetu (`RulesetPoints.maxFor`), przy rynku sezonowym jego cena w tych rozgrywkach. Zapisane, a nie
  liczone na odczycie, bo cena rynku zależy od kształtu rozgrywek, a stawki może kiedyś zmienić migracja —
  stary typ zostaje wtedy z maksimum, z którym go rozliczono. `VOID` i typ nierozliczony wypadają z obu
  stron ułamka; brak rozliczonych typów = `accuracy` **`null`**, nie `0`.
  Kafelek rangi (`RankView.accuracy`) liczy tę samą skuteczność, ale **wyłącznie z typów meczowych
  z okna 50 ostatnich w sezonie rang** (§11, 2026-09-29) — rynki sezonowe do rangi nie wchodzą.
  **Liczba typów na profilu (`ProfileStats.predictions`) ma tę samą podstawę** — tylko rozliczone,
  `WON` + `LOST` (decyzja produktowa 2026-09-24). Wcześniej liczyła każdy postawiony typ, a wiersze
  per rozgrywki tylko rozliczone, więc karta „Liczba typów" nie sumowała się do „Wytypowano łącznie".
  **Najdłuższa seria (`ProfileStats.longestPointsStreak`, decyzja aplikacji z 2026-09-23)** liczy **mecze**,
  nie typy: mecz jest w serii, gdy typy gracza na nim dały razem co najmniej punkt. Kolejność po gwizdku,
  mecz odwołany albo przełożony (same `VOID`) ani się nie liczy, ani serii nie przerywa, a nierozliczony
  jeszcze w niej nie jest. Seria jest życiowa, nie z okna rangi.
- **Dorobek zawodnika w sezonie to SUMA po klubach, nie pojedynczy wiersz** (poprawione 2026-08-30).
  `player_statistics` ma wiersz na `(sezon, klub, zawodnik)`, więc transfer w obrębie jednej ligi
  rozbija dorobek na dwa: bez `group by` 12 + 10 przegrywało z 15 i rynek `TOP_SCORER` (20 pkt)
  rozstrzygał się **na złego zawodnika**, a `/leaders` pokazywało go dwa razy. Każde pytanie
  o sezonowy dorobek grupuje po zawodniku i sumuje. **Transfer między ligami jest już rozdzielony
  z samego modelu** — sezon należy do ligi, więc obie korony liczą się niezależnie i można wygrać
  obie. Klub przy nazwisku to ten, w którym dorobek większy (remis → więcej minut).
- **Rynek może mieć kilku zwycięzców** (decyzja usera 2026-09-24, K24/K25, wdrożone 2026-09-28).
  Na czterech rynkach zawodniczych trafiają **wszyscy zawodnicy z najwyższym dorobkiem** — dawny
  tie-break „mniej minut" zniknął z rozliczenia (został tylko w kolejności `/leaders`). Na
  `WORST_RELEGATED` trafia **każdy bezpośredni spadkowicz**, choć nazwa rynku została, żeby nie łamać
  aplikacji. Bezpośredni = wiersz strefy `RELEGATION` **z tym samym opisem co ostatnie miejsce**:
  `QualificationZone` wrzuca do `RELEGATION` wszystko, co zawiera „relegation", razem z barażem o
  utrzymanie, a tabela nie mówi, jak baraż się skończył — więc barażowicz nie trafia nigdy (decyzja
  usera 2026-09-28). Reguła celowo nie zależy od brzmienia opisów, bo tych u dostawcy nie znamy;
  ⚠️ **jeśli dostawca opisuje baraż tak samo jak spadek, barażowicz trafi** — sprawdź przy pierwszym
  prawdziwym sezonie z barażem. Ostatnie miejsce bez opisu to stare zachowanie: spada tylko ono.
  Konsekwencje w modelu: `season_market_results` ma **wiersz na zwycięzcę** (unikat
  `NULLS NOT DISTINCT` na rynku i zwycięzcy), korekta wyniku zastępuje cały zbiór, a porównanie
  „czy coś się zmieniło" idzie na **zbiorach**, więc inna kolejność wierszy niczego nie przelicza.
  W kontrakcie `SeasonMarketView.results` jest listą, a flaga `winner` w rozkładzie stoi przy każdym z nich.

**Rozliczanie (`scoring`) MUSI być idempotentne** — mecz rozlicza się raz, nawet gdy job
poleci dwa razy. I odporne na korekty wyniku (VAR, walkower): zmiana wyniku po fakcie
(detekcja: `fixtures.result_signature`, SHA-256 z goli + strzelców/asyst + liczby kartek)
przelicza punkty i koryguje rankingi. Mecz odwołany → predykcje `VOID` (0 pkt).

**Mecz przerwany (`ABD`) nie jest odwołany — czeka 3 dni** (decyzja usera 2026-09-24). Przerwane mecze
bywają dokańczane pod tym samym id, a mapowanie `ABD` → `CANCELLED` voidowało je od razu: gracz
dostawał push „unieważniony", a po dograniu drugi, „zdobyłeś N", i dwie korekty rankingu. Dziś `ABD`
to osobny `FixtureStatus.ABANDONED`: nierozliczony (`isSettled()` fałszywe), typowanie zablokowane,
a dokończony mecz przychodzi jako `FT` i rozlicza się **raz**. Po 3 dniach (`ABANDONED_GRACE`,
przemiatanie w `LiveFixtureSyncService.sweepStaleFixtures`) przestajemy czekać: mecz przechodzi na
`CANCELLED` i leci `FixtureCancelledEvent`. ⚠️ **Ta decyzja jest trwała** — `FixtureMapper` nie
przywraca `ABANDONED`, gdy dostawca dalej raportuje `ABD`, bo inaczej każdy dzienny przelot sezonu
cofałby unieważnienie i przemiatanie voidowałoby mecz od nowa. Front dostaje nowy status
(`ABANDONED` w katalogu, `abandoned` na karcie w „Typach").

**Drugie źródło `VOID`: mecz FINISHED bez wyniku.** `FootballResultsPort.MatchResult` trzyma gole
jako **`Integer`, nie `int`** — celowo, żeby „nie znamy wyniku" dało się odróżnić od „padło 0:0".
Gdy oba są `null` (najbardziej prawdopodobne przy `AWD`/`WO`, które mapujemy na FINISHED),
`ScoringService` **voiduje** typy i loguje WARN, zamiast rozliczać je przeciw zmyślonemu 0:0 —
inaczej każdy, kto wytypował 0:0, dostawałby `EXACT_HIT` za mecz bez znanego wyniku.
Nie „upraszczaj" tego z powrotem do `int` z domyślnym zerem; to jest ta sama reguła co §6
„brak danej to `null`, nie `0`".

**Scoring nie pisze po tabeli predictions** — woła `PredictionScoringApi.applyOutcomes(...)`;
`predictions` persystuje i publikuje event punktowy. `users` aplikuje punkty tylko wtedy,
gdy `calculatedAt` z eventu jest **ściśle nowszy** niż `points_calculated_at` (wartownik
przeciw zdarzeniom nie po kolei).

⚠️ **Suma, którą niesie event, powstaje pod blokadą doradczą** (2026-09-24). Wartownik chroni
odbiorcę, ale nie naprawi sumy, która była nieaktualna już u źródła: dwa mecze kończące się w tej
samej minucie rozliczały się równolegle, każde liczyło sumę **przed commitem drugiego** (READ
COMMITTED), a wartownik przepuszczał późniejszą, czyli tę bez pierwszego meczu. Punkty ginęły do
następnego rozliczenia gracza, a po ostatniej kolejce na zawsze. Dziś `applyOutcomes` bierze
`pg_advisory_xact_lock(hashtext('points-settlement'))` **pierwszą instrukcją**, a `SeasonMarketResolver`
tę samą blokadę przed `publishPoints`, więc następne rozliczenie czyta sumę z poprzednim w środku,
a `calculatedAt` powstaje dopiero po jej uzyskaniu. Blokada jest globalna, bo rozliczeń jest
kilkadziesiąt na dobę. `RankService.recalculate` bierze osobną, **per gracz**, zanim przeczyta typy —
inaczej dwa pierwsze przeliczenia kolidowały na unikacie `player_rank_seasons`, a późniejsze nadpisywały
się nieaktualnym stanem. **Każdy nowy kod, który publikuje `UserPointsRecalculatedEvent`, liczy sumę pod
tą samą blokadą**; pilnuje tego `ConcurrentSettlementIntegrationTest`.

**Co noc wszystkie sumy są publikowane od nowa** (decyzja usera 2026-09-24, `PointsReconciliation`,
`predictions.points-reconciliation.cron`, domyślnie 04:45). Blokada zamyka przyczynę rozjazdu, ale
nie naprawia rozjazdu już powstałego, a ranking w Redisie nie miał żadnej ścieżki odbudowy: pusty
Redis znaczył pusty ranking aż do następnego rozliczenia **każdego** gracza z osobna. Job idzie
paczkami po 200 graczy z rozliczonymi typami (klucz `user_id`, bez `OFFSET`), każdą paczkę liczy pod
tą samą blokadą i publikuje `UserPointsRecalculatedEvent` z bieżącym `calculatedAt`. Źródłem jest
`predictions`, nie `users`, bo `UsersApi` punktów nie oddaje (§2). Wszyscy odbiorcy są idempotentni,
a odznaki i rangi reagują wyłącznie na zmianę, więc przebieg nie wysyła nikomu pusha — kosztuje za to
kilka zapisów na gracza, stąd pora nocna i ograniczona pula listenerów (§2b).

**Rozliczenie tylko na `FINISHED`.** Jeśli potrzebujesz „co jest prawdą w trakcie meczu"
(marker live), użyj `FootballApi.resultSnapshot(...)` w warstwie odczytu — **nie ruszaj
`ScoringService`**.

**Mecz przełożony (`PST`) WSTRZYMUJE typy, nie unieważnia ich; po nowym terminie gracz typuje od nowa**
(decyzja aplikacji 9, przyjęta przez usera 2026-10-05; zastępuje `VOID` z 2026-09-28). `FixtureSyncWriter`
ogłasza wejście w `POSTPONED` zdarzeniem `FixturePostponedEvent` i powrót z `POSTPONED` do `UPCOMING`
zdarzeniem `FixtureReopenedEvent`. Oba słucha `predictions` (`FixtureScheduleListener`); `scoring` przełożenia
nie widzi wcale. Pierwsze stempluje `user_predictions.held_at` na typach `PENDING` tego meczu i wysyła
obstawiającym `push.postponed.*` (`data.type = FIXTURE_POSTPONED`, przełącznik wyniku) — nic nie jest
rozliczone, więc aplikacja pokazuje „Wstrzymany”, a nie „Odwołane”. Drugie **kasuje** wstrzymane typy, więc
karta jest pusta, a nowe typy liczą się normalnie. Punktów to nie zmienia, więc nie leci
`UserPointsRecalculatedEvent`. Trzy rzeczy trzymają to przy zdrowiu:

- **Obaj odbiorcy sprawdzają bieżący stan, nie treść zdarzenia.** Wstrzymanie rusza wyłącznie mecz, który
  **wciąż** jest przełożony, a kasowanie tylko mecz, który **jest** `UPCOMING` — ponowienie (§2b) przychodzi
  po kilku minutach. Typ postawiony na nowy termin nigdy nie ma `held_at`, więc spóźnione kasowanie go nie
  dotknie. Push leci tylko za wiersze, które ten przebieg faktycznie ostemplował, więc druga dostawa milczy.
- **Zapis typu sam sprząta resztki.** Mecz otwarty z typem wstrzymanym może być wyłącznie przełożonym, więc
  `PredictionCommandService` kasuje takie wiersze przed zapisem.
- **Przejście `PST` → na żywo albo `FT` z pominięciem `NS` NIE otwiera meczu.** Nikt nie miał jak typować
  od nowa, więc wstrzymane typy rozliczają się normalnie z wynikiem — `scoring` bierze każdy typ meczu
  i o `held_at` nie wie.

Zdarzenia są **chude** (`com.typer.shared.events`, `fixtureApiId` + `occurredAt`) i jest ich dziesięć:
`FixtureFinishedEvent`, `FixtureResultCorrectedEvent`, `FixtureCancelledEvent`,
`FixturePostponedEvent` i `FixtureReopenedEvent` (mecz przełożony i jego nowy termin, wyżej),
`FixtureKickedOffEvent` (pierwszy gwizdek, push o starcie meczu, §7c),
`FixtureScoreChangedEvent` (gol na żywo, §7c), `FixtureRescheduledEvent` (przesunięty gwizdek, §6),
`UserPointsRecalculatedEvent(userId, totalPoints, calculatedAt)` oraz
`UserDeletedEvent(userId, occurredAt)` (§7e). Konsument dociąga
aktualną prawdę przez własny port — stąd idempotencja i odporność na kolejność.

Enumy gry w `com.typer.shared.game` (pięć): `BetType` (`EXACT_SCORE`/`SCORER`/`ASSIST`/`CARDS`),
`PredictionOutcome`, `CardsBucket`, `PredictionScope` oraz `SeasonMarketType` — rynki sezonowe
mają **własny enum i własną kolumnę `market_type`**, `BetType` zostaje meczowy.

---

## 6. Warstwa danych — konwencje

- Schemat robi **Flyway** (`db/migration`), nie Hibernate.
- **Migracje edytujemy W MIEJSCU** (decyzja 2026-07-28). Projekt nie jest na produkcji,
  więc zamiast dokładać `V6`, `V7`… **dopisujemy do istniejących plików**.
  Konsekwencja: po każdej zmianie schematu **`docker compose down -v`**, inaczej Flyway
  wywali się na niezgodnym checksumie. Ta reguła przestanie obowiązywać w dniu pierwszego
  deployu na produkcję — wtedy wraca „nowy schemat = nowa wersja".
- **Pieniądze/kursy = `NUMERIC` w SQL i `BigDecimal` w Javie.** Nigdy `float`/`double`
  (`oddSnapshot`, `odd`, `currency`, `amount`). `Transfer.fee` to `String`
  (API zwraca też „free"/„loan"/„undisclosed").
- **FK ≠ UNIQUE.** Pamiętaj o composite unique, inaczej sync zrobi duplikaty:
  - `Season(leagueId, year)`
  - `Standing(seasonId, teamId)`, `TeamStatistics(seasonId, teamId)`
  - `PlayerStatistics(seasonId, teamId, playerId)`
  - `FixtureStatistic(fixtureId, teamId)`, `FixtureLineup(fixtureId, teamId)`
  - `Odds(fixtureId, bookmakerId, market, value)`
  - `GroupMember(groupId, userId)`, `GroupLeague(groupId, leagueApiId)`
  - `UserAchievement(userId, achievementId)`, `UserFavorite*(userId, X)`
  - `UserIdentity(provider, subject)`
  - `apiId` UNIQUE na encjach z API
- **`user_predictions` — partial unique indexes** (nazwy kolumn dokładnie takie, `season_api_id`
  **nie istnieje** — patrz korekta w §4):
  - `uq_user_predictions_fixture (user_id, fixture_api_id, bet_type) WHERE fixture_api_id IS NOT NULL`
  - `uq_user_predictions_season (user_id, league_api_id, season_year, market_type) WHERE market_type IS NOT NULL`
  - CHECK `ck_user_predictions_scope`: `scope='MATCH'` ⇒ `fixture_api_id`, `fixture_league_api_id`,
    `kickoff_at` i `bet_type` NOT NULL, a `league_api_id`/`season_year`/`market_type` NULL;
    `'SEASON'` odwrotnie.
- **`fixture_league_api_id` to celowa denormalizacja, osobna od `league_api_id`** (2026-08-30).
  Statystyki profilu grupują typy meczowe po rozgrywkach, a `predictions` nie może joinować do
  `fixtures` (§2a.1). Wcześniej robił to `IN` ze **wszystkimi** kiedykolwiek obstawionymi meczami —
  pełny skan i twardy limit 65 535 parametrów Postgresa. Liga meczu **nigdy się nie zmienia**, więc
  snapshot przy zapisie nie ma jak się zestarzeć i nie potrzebuje zdarzenia synchronizującego.
  Osobna kolumna, a nie `league_api_id`, bo tamta należy do zakresu `SEASON` i CHECK trzyma je
  rozłącznie — jedna kolumna na dwie role zamazałaby, który wiersz jest typem sezonowym.
- **`kickoff_at` to drugi taki snapshot, ale ZMIENNY — i dlatego ma zdarzenie** (2026-08-30).
  Historia typów stronicuje się kluczem `(kickoff_at, fixture_api_id)`, a klucz sortowania musi leżeć
  w module, który stronicuje; wcześniej `history()` wrzucał **wszystkie** kiedykolwiek obstawione
  mecze do jednego `IN`, na każdej stronie. Mecze się przekładają, więc sam snapshot by się zestarzał
  i ustawił typ w historii w złym miejscu. Utrzymuje go `FixtureRescheduledEvent`: `FixtureSyncWriter`
  publikuje je, gdy `upsertFixture` zmienił godzinę, a `FixtureScheduleListener` dociąga aktualny
  termin **przez port** (nie z treści zdarzenia) i przepisuje go na wszystkie typy tego meczu —
  zapis wartości bezwzględnej, więc duplikat dostawy i zamieniona kolejność nic nie psują (§2a.4).
  **Dokładając kolumnę tego rodzaju, sprawdź najpierw, czy źródło jest niezmienne**: jeśli tak,
  wystarczy snapshot przy zapisie; jeśli nie, snapshot **bez** zdarzenia jest długiem, nie
  optymalizacją.
- Indeksy na wszystkich FK używanych w joinach/filtrach.
- **Kolumny statystyk są NULLOWALNE.** Brak danej to `null`, nie `0` — front ma ukryć
  wiersz, a nie pokazać fałszywe zero. Dotyczy też `player_statistics` (naprawione 2026-08-23;
  wcześniej kolumny były `NOT NULL`, a sync wstawiał zera za dostawcę, więc zawodnik z pola
  raportował „0 obron" tak samo jak bramkarz, który faktycznie nie obronił nic).
  **Wyjątek: `clean_sheets` zostaje `NOT NULL DEFAULT 0`** — tej liczby nie dostajemy od dostawcy,
  tylko liczymy ją sami ze składów (§3.10 `todo.md`), więc zero jest tu zmierzonym faktem.
  Ta sama zasada rozdziela dwa źródła `PlayerCandidate`: kandydaci z kadry meczu liczeni
  z **naszych** `fixture_events` mają realne zera, kandydaci ligowi z danych dostawcy mają `null`.
  ⚠️ **Czyste konto liczy się z pełnego meczu (`goals`), NIE z 90 minut (`fulltime`) — i to jest
  celowe** (sprawdzone 2026-09-13). `countCleanSheets` jest jedynym miejscem, które świadomie nie
  stosuje reguły „90 minut" z §5, bo tamta reguła dotyczy **rozliczania zakładów**, a czyste konto
  jest statystyką piłkarską: bramkarz, który wpuścił w dogrywce, nie zachował czystego konta
  i żaden serwis wyników nie napisze inaczej. Przejście na `fulltime` rozjechałoby naszą koronę
  czystych kont z całym światem. **Nie „ujednolicaj" tego z §5** — wygląda na niespójność, a nie jest.
- `groups` to **poprawna** nazwa tabeli w Postgresie (`GROUP` jest zarezerwowane, `GROUPS` nie).

**Cache odczytów katalogu (2026-08-30).** Publiczny katalog jest jedynym miejscem z cache'em:
składy meczu, ustawienia, statystyki, forma, liderzy i tabela idą przez Redis z TTL
`app.cache.catalog-ttl` (**60 s**). Szczyt ruchu wypada godzinę przed gwizdkiem i te odczyty
liczą agregaty od zera, a token do nich nie jest potrzebny, więc origin dostaje pełne uderzenie.
Cztery rzeczy trzymają to przy zdrowiu:

- **TTL zostaje krótki.** Dłuższy pokazuje nieaktualny skład albo tabelę komuś, kto właśnie
  obstawia — a to jest dokładnie moment, w którym te ekrany się ogląda.
- **Detal meczu i oś czasu NIE są cache'owane celowo** — niosą wynik na żywo, a minuta opóźnienia
  po pushu „GOL!" to ekran kłamiący użytkownikowi, którego sami tam wysłaliśmy. Są też tanie.
- **Krawędź cache'uje dokładnie to, co origin.** Klient nie wysyła tokenu na katalog (decyzja usera
  2026-08-30), więc te sześć odczytów wychodzi z `Cache-Control: public, max-age=<TTL>` — z **tej
  samej** właściwości, żeby obie warstwy nie mogły się rozjechać. Nagłówek nadaje `EdgeCacheAdvice`
  po adnotacji `@EdgeCached` na metodzie, **nie po liście ścieżek**: lista odtworzyłaby pułapkę
  matcherów z §7 w drugim miejscu. Z tego samego powodu advice **nie ma `assignableTypes`** — lista
  kontrolerów byłaby drugą listą do zapomnienia, po której nowa adnotacja po cichu nic by nie
  robiła, a `supports()` i tak przepuszcza wyłącznie metody z adnotacją. `ResponseBodyAdvice`,
  a nie interceptor — `@RestController`
  commituje ciało przed `postHandle`, więc jedyny moment na nagłówek to `preHandle`, a ten otagowałby
  też odpowiedź błędu i kazał krawędzi trzymać 404 przez minutę. Spring Security dopisuje `no-store`
  domyślnie, ale **wycofuje się w całości**, gdy `Cache-Control` już jest; dlatego pilnuje tego test
  przez pełny łańcuch filtrów (`CatalogCacheHeadersTest`), a nie sam kontroler.
- **W testach cache jest wyłączony** (`spring.cache.type=none` w `@IntegrationTest`). Włączony
  sprawia, że testy zaczynają widzieć nawzajem swoje wyniki i psują się zależnie od kolejności.

Wartości serializujemy **typowanym** `JacksonJsonRedisSerializer` per cache (`FootballCacheConfig`),
nie serializatorem generycznym: domyślne typowanie zapisuje do Redisa nazwy klas i wywraca się na
niemodyfikowalnych kolekcjach z `List.of`. Sprawdza to `CatalogCacheTest` — **przez skonfigurowaną
parę serializacyjną, nie przez zapis i odczyt z Redisa**. Wariant z prawdziwym round-tripem był
niestabilny w pełnym zestawie (przechodził solo, w suicie gubił losowy podzbiór wpisów) i badał
głównie Springa; para serializacyjna bada dokładnie to, co możemy zepsuć sami.

---

## 7. Bezpieczeństwo

- **Backend jest własnym wystawcą tokenów** (self-issued), NIE resource serverem cudzego IdP.
  Access = podpisany **JWT RS256** (`JwtKeyConfig`: `JwtEncoder` + `JwtDecoder` z pary RSA).
  Resource server bierze nasz `JwtDecoder` (Boot backoff `@ConditionalOnMissingBean`),
  waliduje podpis + `iss` (`app.auth.issuer`).
- `SecurityConfig`: STATELESS, bez sesji, CSRF off (API + JWT), każdy request authenticated
  poza jawną listą `permitAll`.
- **Reguła podziału auth**: endpoint jest chroniony ⇔ **dotyka kontekstu usera**
  (typ, grupy, punkty). Katalog bezosobowy (sporty, rozgrywki, mecz, składy, statystyki,
  forma, tabela, liderzy) = publiczny — szybszy i cache'owalny bez walidacji JWT.
- **PUŁAPKA matcherów**: `/api/fixtures/*` (1 segment, publiczny detal) **NIE łapie**
  `/api/fixtures/{id}/my-prediction` ani `.../prediction/result` (2 segmenty → authenticated).
  Każdy nowy endpoint = wpis w `SecurityConfig` **i** w `SecurityRulesTest`
  (`webAppContextSetup` + `springSecurity()`), inaczej wpadnie w `anyRequest().authenticated()`
  albo — gorzej — w za szeroki `permitAll`.
- **Ta sama pułapka w drugą stronę — groźniejsza.** `*` to **dokładnie jeden segment**, więc
  literalna ścieżka rodzeństwa `{id}` też się w nią łapie: `GET /api/fixtures/days` (kalendarz,
  user-scoped) wpadłby w `permitAll` na `/api/fixtures/*` i **cicho stał się publiczny**.
  Routing zadziała (literał wygrywa z szablonem), więc nic nie krzyknie. **Dlatego kalendarz
  stoi pod `/api/me/fixtures/days`, a nie pod `/api/fixtures/days`** — to nie jest kwestia gustu.
  Nowy endpoint jednosegmentowy pod istniejącym `/*` = albo własny matcher **przed** tą linią,
  albo inna ścieżka (`/api/me/...`). Zawsze potwierdź testem 401 w `SecurityRulesTest`.
- **Ta sama pułapka złapała healthcheck kontenera** (2026-08-30). `permitAll` wymieniał
  `/actuator/health`, czyli **dokładnie jeden segment**, a compose sprawdza
  `/actuator/health/readiness` — dwa segmenty, więc sondy dostawały 401 i kontener stał
  `unhealthy` od startu, mimo że API odpowiadało normalnie. Testy tego nie widziały, bo żaden nie
  pytał o sondy, a `docker compose up -d` nie czeka na zdrowie, gdy nic od niego nie zależy;
  na orkiestratorze z `service_healthy` albo restart policy to jest pętla restartów.
  Sondy są dziś `permitAll` jako `/actuator/health/**` i **mają swój test** — wystawienie ich
  jest bezpieczne, bo `show-details: when_authorized` nie pokazuje anonimowemu nic poza `UP`,
  lista `exposure.include` to `health, info`, a Caddy i tak oddaje `actuator` jako 404 z zewnątrz (§9).
  ⚠️ **Ten test sprawdza osiągalność, nie zdrowie** — celowo. Agregat `/actuator/health` bierze pod
  uwagę wskaźnik poczty, więc bez osiągalnego SMTP schodzi na `503`, i asercja „`200`" przechodziła
  tylko wtedy, gdy akurat chodził Mailpit ze stacku deweloperskiego. To zresztą powód, dla którego
  **compose pyta o grupę `readiness`, a nie o agregat**: gwiazdka SES-a nie ma prawa restartować
  aplikacji, która obsługuje ruch.
- **Autoryzacja rolami: dziś żadna reguła nie wymaga roli** — każdy chroniony endpoint wymaga tylko
  *authenticated*. Jedyna reguła `ROLE_ADMIN` (zapis punktacji grupy) zniknęła razem z tą punktacją
  (2026-09-28, §5). Mechanizm został: role z claimu `roles` mapuje
  `config/AppJwtAuthenticationConverter` (`roles` → `ROLE_<UPPER>`, principal = `sub`),
  a claim wypełnia `TokenIssuer` z kolumny `users.role` (`UserGlobalRole`: `USER`/`ADMIN`).
  Dokładając regułę roli, dopisz ją w `SecurityConfig`, **nie** jako `@PreAuthorize` — reguła
  dostępu ma stać tam, gdzie ją widać obok pozostałych i gdzie sprawdza ją `SecurityRulesTest`.
- **ADMIN-a nadaje się wyłącznie ręcznie w bazie** (`update users set role = 'ADMIN' where …`).
  Rejestracja zawsze daje `USER`, endpointu nadawania roli nie ma.
- **`users` NIE trzyma haseł ani `external_id`.** `sub` naszego JWT = `users.id` (UUID);
  federowane tożsamości w `user_identities`.
- Hardening zrobiony: rate-limit `/api/auth/**` (`AuthRateLimitFilter`, Redis, fixed window
  per IP) + CORS (`SecurityConfig.corsConfigurationSource`, whitelist `CORS_ALLOWED_ORIGINS`).
  ⚠️ **`/api/auth/refresh` jest z limitu per IP wyjęty** (decyzja usera 2026-09-24,
  `RateLimitedPaths.EXEMPT`). Sieci komórkowe trzymają tysiące telefonów za jednym adresem (CGNAT),
  a każdy odświeża token co 15 minut — przy starcie część graczy dostawałaby 429 i wypadała z sesji.
  Zgadywanie niczego tu nie daje: refresh wymaga ważnego tokenu, a rotacja z wykrywaniem powtórzeń
  (§7a) unieważnia całą rodzinę przy pierwszym użyciu zużytego. Ta sama lista zasila deklarację 429
  w OpenAPI, więc dokument nie obiecuje odmowy, której serwer nie wyśle.
- ⚠️ **`forward-headers-strategy: native`, nie `framework`** (2026-08-23). Przy `framework`
  `ForwardedHeaderFilter` bierze **pierwszy** wpis `X-Forwarded-For`, a Caddy do tego nagłówka
  **dopisuje**, więc wartość podana przez klienta zostaje pierwsza — `getRemoteAddr()` stawał się
  sterowalny z zewnątrz i **rate-limit kodu logowania obchodziło się kręceniem jednym nagłówkiem**
  (nowy kubełek Redisa na żądanie). Wariant `native` to zawór Tomcata: czyta XFF od prawej i ufa
  wyłącznie adresom z `server.tomcat.remoteip.trusted-proxies` (domyślnie sieci prywatne, czyli
  nasz Caddy). Zmieniając topologię, zmień tę listę — inaczej albo wraca podszywanie, albo
  wszyscy trafiają do jednego kubełka.
- **401 i 403 też są `ProblemDetail`** — odrzucenie następuje w filtrach Springa, **przed**
  `@RestControllerAdvice`, więc bez `exceptionHandling` klient dostawał puste ciało zamiast
  kontraktu z §7d. Obsługuje to `config/ProblemDetailAuthenticationHandler`.

### 7a. Auth (passwordless)

**DECYZJA (2026-07-18): Keycloak USUNIĘTY.** Logowanie i rejestracja to jeden ekran
z trzema metodami: **Apple, Google, kod e-mail 6-cyfrowy**. Hasła nie istnieją w projekcie.
Pełen rejestr decyzji: **`auth-plan.md`**.

Model: frontend robi natywne logowanie i posyła do NAS `id_token` (Apple/Google) albo
email + 6-cyfrowy kod; backend weryfikuje i wydaje **własne** tokeny (access JWT RS256
+ **opaque** refresh w Postgresie). Frontend gada wyłącznie z `/api/auth/*`.

Trzy rzeczy, które trzeba wiedzieć, zanim ruszysz ten moduł:

1. **Refresh ma rotację i reuse-detection** — użycie zużytego tokenu rewokuje **całą rodzinę**
   (`RefreshTokenService`). To nie jest opcjonalny detal, tylko cała ochrona przed kradzieżą.
   **Dwie rzeczy trzymają ją przy życiu i obie są nieoczywiste** (poprawione 2026-08-23 po przeglądzie):
   `rotate` ma `@Transactional(noRollbackFor = InvalidCredentialsException.class)`, bo rewokacja
   rodziny to brudne encje, a wyjątek zgłaszający kradzież **wycofywałby własną obronę**;
   `findByTokenHash` bierze `PESSIMISTIC_WRITE`, bo bez blokady dwa równoległe odświeżenia tym
   samym tokenem widzą go jako aktywny i **tworzą dwie żywe rodziny**, po czym detekcja nie
   odpali się już nigdy. Nie zdejmuj żadnego z tych dwóch.
2. **`AuthService` NIE jest `@Transactional` wokół całości** — w środku są wywołania zdalne
   (JWKS dostawcy, SMTP). DB tylko w wąskich transakcjach. Nie owijaj tego „dla porządku".
   To samo dotyczy `EmailCodeService` (poprawione 2026-09-24): metody `start*` były `@Transactional`
   i wołały SMTP w środku, trzymając połączenie z bazą przez cały round-trip (do 3 × 5 s timeoutu).
   Dziś kod zapisuje się w `TransactionOperations` wokół samego `replacePendingCode`, a mail idzie
   **po commicie**. Kolejność z §11 (2026-09-06) zostaje: `sendBudget` przed `budget.refill`,
   a zajęty adres dostaje wystawiony kod bez wysyłki. **Awaria SMTP to 503 `ProblemDetail`**
   (`AuthExceptionHandler`), nie 500 z catch-alla: kod jest zapisany, ale nie doszedł, więc klient
   może bezpiecznie poprosić o nowy — następny i tak zastępuje wiszący.
3. **Provisioning dzieje się przy logowaniu**, nie „przy pierwszym requeście". User istnieje,
   zanim powstanie jakikolwiek token. Dawny JIT provisioning i `UsersApi.getOrProvision`
   zostały usunięte — nie przywracaj ich. Konto porzucone na kroku nazwy aplikacja kasuje przez
   `DELETE /api/me/account/sign-up` (§7e); przesunięcie zakładania konta za krok nazwy odrzucono,
   bo wymagałoby tokenu bez usera.

`AccountService` robi resolve-or-create: po `(provider, subject)`, inaczej **link po
zweryfikowanym mailu** do istniejącego usera, inaczej nowy `User` + `UserIdentity`.
**Wyścig dwóch pierwszych logowań rozwiązuje ponowna próba w `AuthService`, nie try/catch w środku**
(poprawione 2026-08-23): `UserIdentity` ma nadany UUID, więc INSERT leci dopiero na commicie —
`DataIntegrityViolationException` wypada **poza** transakcję i żaden catch w `AccountService`
by go nie zobaczył. Przy drugim podejściu zwycięzca jest już w bazie i trafiamy w szybką ścieżkę. `login` generowany automatycznie z maila.

**Dopóki gracz nie wybrał nazwy, serwer nie pokaże go nikomu** (K79, decyzja usera 2026-10-05). Nazwa
wygenerowana to zwykle imię i nazwisko z adresu e-mail. Aplikacja trzyma gracza na kroku nazwy, ale serwer
nie może na tym polegać, więc typ, typy sezonowe, założenie grupy, wejście do niej, zaproszenie lub przyjęcie
znajomego i otwarcie linku znajomego odpowiadają 409 `reason: NICKNAME_REQUIRED`, dopóki
`users.login_generated` jest prawdziwe (`UsersApi.hasChosenNickname`, pytane przez port każdego modułu).
**Dokładając akcję, która stawia gracza przed innymi, dopisz to sprawdzenie** — rankingi i listy członków
wypisują `login` bez filtra, bo z tą regułą nie ma czego filtrować.

**`TokenResponse.newUser` (2026-08-22) mówi, czy to logowanie właśnie założyło konto** — aplikacja
decyduje po nim, czy pokazać onboarding. Nie da się tego wyprowadzić z profilu: `login`
**nigdy nie jest pusty**, bo generujemy go z adresu e-mail, więc „pusta nazwa" nie jest sygnałem.
Przy `/refresh` flaga jest zawsze `false`.

⚠️ **Adres e-mail jest normalizowany na każdym wejściu** (2026-09-24): `EmailAddress.normalize`
(`strip().toLowerCase(Locale.ROOT)`) wołają kompaktowe konstruktory DTO z adresem i `VerifiedIdentity`
— ta ostatnia także dla `subject` tożsamości `EMAIL`, bo on **jest** adresem (pkt 2 niżej). Wcześniej
`Jan@gmail.com` i `jan@gmail.com` były dwoma kontami: klawiatura telefonu daje wielką literę na
początku, więc gracz „tracił" konto z punktami, logowanie Google mijało się z kontem z kodu, a limit
wysyłek kodu na adres obchodziło się wariantami wielkości liter. Baza jest siatką, nie źródłem reguły:
`uq_users_email` to unikalny indeks na `lower(email)` (a `findByEmail`/`existsByEmail` porównują
`lower` po obu stronach, żeby z niego korzystać), `uq_user_identities_email_subject` robi to samo dla
tożsamości `EMAIL`. **Dokładając endpoint albo źródło tożsamości z adresem, znormalizuj go tam, gdzie
wchodzi** — klucze Redisa (limit wysyłek, licznik prób) i wiersze kodów biorą adres już gotowy.

`/api/auth/email/start` **zawsze zwraca 200** — no-leak istnienia konta. Weryfikacja kodu
ma limit prób (5) — licznik zapisuje `EmailCodeAttempts` w **`REQUIRES_NEW`**, bo przy zmianie
maila woła go metoda `@Transactional`, której rollback po odrzuceniu kodu **kasował licznik razem
z odmową** i bezpiecznik nigdy nie przepalał (poprawione 2026-08-23 po przeglądzie). Trzymaj tę własność przy każdej zmianie; do domknięcia zostaje
ujednolicenie komunikatu konfliktu (anty-enumeracja, `todo.md` §6 K1).

**Zmiana adresu e-mail to CZTERY kroki (rozszerzone 2026-09-13), nie dwa:** kod na **obecny** adres
(`/email/current/start`, `/email/current/verify`), dopiero potem nowy adres i kod na niego
(`/email/start`, `/email/verify`). Powód jest jeden i konkretny: bez pierwszej pary skradziona sesja
wyprowadzała adres z konta bez dotykania skrzynki właściciela. Trzy rzeczy, które to trzymają:

- **Kod potwierdzający obecny adres ma własny cel** — `EmailCodePurpose.EMAIL_CHANGE_CURRENT`.
  Gdyby leciał jako `EMAIL_CHANGE`, dałby się podać w kroku 4 jako potwierdzenie „nowego" adresu
  równego obecnemu; gdyby jako `LOGIN` — byłby kodem logowania. To ta sama zasada co niżej w pkt 1.
- **Zgoda mieszka w Redisie i wygasa sama** (`EmailChangeTicket`, `app.auth.email-change-ttl`,
  domyślnie 30 min), a krok 4 ją **zużywa**, więc druga zmiana zaczyna się od nowa. Lookup jest
  **fail-closed**: przy niedostępnym Redisie zmiana adresu jest odmawiana, a nie przepuszczana —
  to warunek autoryzacji, nie licznik (rate-limity fail-open, bo tam koszt błędu jest odwrotny).
- **Konto społecznościowe nie zmienia adresu w ogóle.** Wszystkie cztery kroki wymagają tożsamości
  `EMAIL`. Wcześniej konto z Google przepisywało `users.email`, a `repointEmailIdentity` po cichu
  nie miał czego przepiąć — przy następnym logowaniu dostawca przysyłał **stary** adres i konto
  rozjeżdżało się z providerem. Odmowa to **409 z polem `reason`** (`PROVIDER_OWNS_EMAIL` albo
  `CURRENT_EMAIL_NOT_CONFIRMED`), żeby klient nie parsował `detail`; `AccountView.emailChangeable`
  pozwala mu w ogóle nie pokazać przycisku.
- **Zmiana adresu wylogowuje pozostałe urządzenia, ale nie to, które ją zrobiło** (decyzja produktowa
  2026-09-24). Access token niesie claim **`sid`** — id refresh tokenu wydanego razem z nim, przenoszony
  przez każdą rotację — a krok 4 rewokuje wszystkie aktywne refresh tokeny gracza poza tym jednym. Bez
  `sid` nie dałoby się odróżnić „tego telefonu" od reszty, bo zmiana adresu przychodzi z samym Bearerem.
  Token wydany przed wprowadzeniem claimu go nie ma i wtedy wylogowane są wszystkie sesje. Ta sama
  świadoma luka co przy usunięciu konta (§7e): cudze access tokeny żyją jeszcze do 15 minut.

**Pozostałe trzy rzeczy z 2026-08-22 obowiązują bez zmian — nie ruszaj żadnej z osobna:**

1. **Kod ma cel.** `email_login_codes` niesie `purpose` (`LOGIN`/`EMAIL_CHANGE`/`EMAIL_CHANGE_CURRENT`)
   i `user_id`.
   Bez tego kod wysłany „na potwierdzenie nowego adresu" **byłby kodem logowania** na ten adres,
   a kod logowania pozwalałby przejąć cudzy adres. `EmailCodeService` weryfikuje oba pola.
2. **Tożsamość idzie za adresem.** Dla providera `EMAIL` `user_identities.subject` **jest**
   adresem, więc sama zmiana `users.email` zostawiłaby stary adres jako działający login.
   `AccountUpdateService` przepina identity w tej samej transakcji (delete + `flush()` + link —
   §13, Hibernate porządkuje INSERT-y przed DELETE-ami).
3. **Zajęty adres nie może się zdradzić.** `start` zwraca 200 i **nie wysyła** kodu, a `verify`
   kończy się neutralnym „Invalid or expired code". Ta sama własność co `/api/auth/email/start`.

Nick zmienia się przez `PUT /api/me/account/login` i **tu 409 jest w porządku** — nick jest
publiczny (widać go w rankingach), więc „zajęty" niczego nie ujawnia.

**Transport refresha zależy od klienta — deklaruje go nagłówek `X-Auth-Transport`** (decyzja
2026-08-02, `D4`). Bez nagłówka: refresh w body, jak dotąd — to wariant dla iOS/Androida, gdzie
token trafia do Keychain/Keystore i nie ma powierzchni XSS. Z `X-Auth-Transport: cookie`
(przeglądarki): token wraca jako ciastko `HttpOnly` + `Secure` + `SameSite=Strict`
`Path=/api/auth` i **znika z body** — gdyby został w obu miejscach, ekspozycja na XSS byłaby
ta sama, a zysk żaden. `/refresh` i `/logout` biorą token z ciastka, gdy jest, inaczej z body.

**Dlaczego to nie otwiera CSRF, mimo że `csrf().disable()`:** `SameSite=Strict` w ogóle nie
wysyła ciastka z cudzej strony, a autoryzacja **wszystkich pozostałych** endpointów idzie
nagłówkiem `Bearer`, nie ciastkiem. Jedynym endpointem ufającym ciastku jest `/api/auth/refresh`.
Warunkiem jest **same-site deployment** (§9) — front na obcej domenie wymusiłby `SameSite=None`
i osobny token CSRF.

Config: `app.auth.{issuer, access-ttl 15m, refresh-ttl 30d, email-code-ttl 10m, mail-from,
rsa-private-key, rate-limit.*, cookie.{secure,same-site}}`,
`app.oauth.{google,apple}.client-ids` (CSV akceptowanych `aud`).
`AUTH_COOKIE_SECURE=false` tylko w dev — po HTTP przeglądarka odrzuci ciastko `Secure`.

**Klucz podpisujący**: `AUTH_RSA_PRIVATE_KEY` (PKCS#8 PEM) na prodzie; pusty w dev →
efemeryczny keypair na starcie (access nie przeżywa restartu, refresh w bazie żyje niezależnie).
**Social login w dev** wymaga `GOOGLE_CLIENT_IDS`/`APPLE_CLIENT_IDS`, inaczej weryfikacja
`id_token` odrzuca wszystko (401).

### 7c. Powiadomienia push

**Kierunek zależności jest odwrócony względem odruchu.** `notifications` NIE pyta, kto obstawił
mecz — jest czystym mechanizmem dostarczania (`NotificationsApi.send`) i zależy tylko od `shared`.
O tym, *kogo* i *o czym* powiadomić, decyduje `predictions`, bo to on jako jedyny zna zakłady.
Gdyby było odwrotnie, `predictions` musiałby wystawić cudze typy publicznym API — czyli dokładnie
to, czego unikamy przy `S4` (§2).

**Backend NIE wysyła gotowego tekstu.** `PushMessage` niesie `titleKey`, `bodyKey` i `bodyArgs`
(FCM `title_loc_key`/`body_loc_key`/`body_loc_args`), a napisy renderuje aplikacja ze swoich
stringów. Powód podwójny: §12 zakazuje polskiego tekstu w kodzie, a lokalizacja i tak należy
do klienta. Data-only push odpadł, bo na iOS nie wyświetli się przy ubitej aplikacji.

**Mecz już ogłoszony jako zakończony nie wraca ścieżką „upsert".** Korektę wyniku obsługuje
**wyłącznie przemiatanie korekt**, bo `upsertFixture` publikuje `FixtureScoreChangedEvent`, czyli
„padł gol na żywo" — a wysłanie tego dla meczu sprzed kilku godzin oznacza push „GOL!" i uruchomienie
logiki live dla czegoś, co dawno się skończyło (poprawione 2026-08-23).

**Push idzie PO commicie, nie w środku transakcji** (2026-08-23, ścieżka gola dołączyła 2026-08-30).
Obie drogi mają ten sam kształt: transakcyjny nasłuchiwacz **tylko czyta i publikuje wewnętrzne
zdarzenie** (`FixtureSettled` przy rozliczeniu, `FixtureGoalDetected` przy golu), a wysyłkę robi
osobny `@TransactionalEventListener` w fazie `AFTER_COMMIT`. Inaczej rollback zostawiał tysiące
wysłanych „zdobyłeś N punktów" za punkty, których nie ma w bazie, a synchroniczne wołanie FCM
trzymało połączenie z bazą przez cały round-trip do Firebase. **Nie wołaj `NotificationsApi.send`
z metody, która ma otwartą transakcję** — dostawca potrafi odpowiadać sekundami.
**Powiadamiamy tylko tych, u których coś się zmieniło** — bez tego korekta VAR i ponowna dostawa
zdarzenia (at-least-once) wysyłały duplikaty wszystkim obstawiającym.
**Mecz odwołany to nie przegrana** — `push.settled.void.*`, nie `push.settled.lost.*`.

**Gol wykrywamy jako zmianę wyniku, ale tylko gdy suma goli WZROSŁA** (poprawione 2026-08-23): w trakcie meczu sync pobiera sam
wynik, a `fixture_events` (z nazwiskami) dociągamy dopiero przy `FINISHED`. Dociąganie zdarzeń
na żywo kosztowałoby zapytania z limitu 100/dzień. Stąd `FixtureScoreChangedEvent` publikowany
przez `FixtureSyncWriter.upsertFixture` po porównaniu goli sprzed i po aktualizacji.
Samo „coś się zmieniło" nie wystarczyło: mecz przed gwizdkiem ma gole `null`, więc pierwszy odczyt
`0:0` wyglądał jak gol i wysyłał „GOL!" na stanie bezbramkowym, a korekta VAR w dół (2:1 → 1:1)
robiła to samo dla gola, którego cofnięto.

**Start meczu to przejście `UPCOMING`/`POSTPONED` → `LIVE` w `upsertFixture`** (2026-09-28,
`FixtureKickedOffEvent`), czyli ta sama ścieżka co gol, więc push przychodzi z opóźnieniem pollingu na
żywo (do minuty). Mecz wznowiony po przerwaniu (`ABANDONED` → `LIVE`) startu nie ogłasza. Push niesie
nazwy obu drużyn jako argumenty (`push.kickoff.*`), a wychodzi tylko do obstawiających.

**Co user dostaje, wybiera user — jeden przełącznik na rodzaj pusha.** `notification_settings` trzyma
przełącznik per `PushCategory` (`match_start`, `match_goals`, `match_results`, `friends`, `groups`), a
`NotificationsApi.send` odsiewa po kategorii **zanim** dotknie tokenów. Brak wiersza = wszystko włączone,
więc świeże konto nie musi nic wołać. **Przełącznik wchodzi razem ze swoim pushem, nie wcześniej**
(decyzja usera 2026-09-28, K74): z sześciu rodzajów z decyzji aplikacji są gol, start meczu, wynik
i znajomi, a od 2026-10-05 także **grupa: push A do właściciela, gdy ktoś sam dołączy kodem**
(`push.group.joined.*`, argumenty: nick i nazwa grupy; `GroupNotifier` w `groups`, po commicie). Kartka
czeka na zdarzenia na żywo (P2-1), a push B (zaproszenie konkretnego gracza do grupy) na zaproszenia do
grupy, których nie ma. **Pusha o odznace nie ma** (decyzja aplikacji 71, przyjęta 2026-10-05 — jego
przełącznik `achievements` zastąpił `groups`), a pusha o otwarciu rynku **nie będzie**. Dokładając kategorię, dokładasz **wartość enuma, kolumnę, pole w `PushSwitches`
i w kontrakcie ustawień naraz** — `allows(...)` jest `switch`em bez `default`, więc kompilator przypomni
o reszcie. Pola w `PUT` są wymagane wszystkie, więc nowy przełącznik zmienia kontrakt.
Wyłączenie obu wycisza push **bez wyrejestrowywania urządzenia** — po ponownym włączeniu
po prostu działa.

**Wyciszenie (2026-08-22) jest osobną osią od kategorii** — makieta „Powiadomienia" to lista
`Włącz / Wyłącz na 15 min … na czas nieokreślony`. Model: `muted` + `muted_until`
(`muted && (muted_until IS NULL || now < muted_until)`), więc **wyciszenie wygasa samo, bez joba**,
a kategorie zachowują swój stan i wracają nietknięte. Klient podaje `minutes`, **deadline liczy
serwer** — zegar telefonu nie jest źródłem prawdy.

**Wybór sendera zależy od konfiguracji, nie od kolejności beanów.** `FcmPushSender` wstaje, gdy
ustawiono `FCM_CREDENTIALS_PATH` albo `FCM_CREDENTIALS_B64`; bez nich wstaje `LoggingPushSender`,
który tylko loguje, co poszłoby na telefon. Oba mają `@ConditionalOnExpression` na tej samej
właściwości — **nie `@ConditionalOnMissingBean`**, bo ten na skanowanym komponencie zależy od
kolejności rejestracji i bywa niedeterministyczny.

**Klucz service-account NIGDY nie wchodzi do repo** (§8). `secrets/` i `*firebase-adminsdk*.json`
są w `.gitignore`; na produkcji montuj plik read-only (`FCM_CREDENTIALS_FILE` → `FCM_CREDENTIALS_PATH`)
albo podaj JSON-a base64 w `FCM_CREDENTIALS_B64`.

**Token retirement:** `PushSender.send` zwraca tokeny, których dostawca nie zna, a
`NotificationsApiImpl` je kasuje — inaczej odinstalowana aplikacja kosztowałaby request przy
każdym meczu. Kasujemy **wyłącznie na `UNREGISTERED`** (decyzja 2026-08-29). `INVALID_ARGUMENT` **wypadł
z tej listy**: FCM zwraca go równie chętnie za wadliwy payload, co za martwy token, więc jedna zła
wysyłka wyrejestrowałaby całą paczkę 500 urządzeń — a niedokasowany token kosztuje jedno zapytanie
na mecz. Koszty są niesymetryczne i dlatego reguła jest wąska. Awaria dostawcy (`UNAVAILABLE`,
`INTERNAL`, `QUOTA_EXCEEDED`) tym bardziej nie może wyczyścić nikomu urządzeń.

### 7b. OpenAPI / Swagger

springdoc-openapi 2.8.6 — oficjalnie pod Boot 3, ale **zweryfikowane testem kontekstu, że
wstaje na Boot 4.1 / Spring 7**. UI: `/swagger-ui.html`, JSON: `/v3/api-docs`.
`OpenApiConfig` ustawia schemat `bearer-jwt` → w Swaggerze jest przycisk **Authorize**.
**Wymóg tokenu jest globalny i taki ma zostać** — to lustro `anyRequest().authenticated()`
z `SecurityConfig`, więc nowy kontroler domyślnie dokumentuje się jako chroniony.
Cztery publiczne katalogi (`SportController`, `CompetitionController`, `FixtureController`,
`AuthController`) czyszczą go jawnie pustym `@SecurityRequirements`; **dodając publiczny endpoint,
dopisz tę adnotację**, inaczej Swagger pokaże kłódkę na czymś, co jej nie potrzebuje.
Pilnuje tego `OpenApiContractTest`, który czyta `/v3/api-docs` i porównuje obie strony.

**Konwencja: dokumentacja API to adnotacje springdoc, NIE Javadoc** (§12 zakazuje komentarzy).
Opisy po angielsku. Prod: wyłącz (`SPRINGDOC_API_DOCS_ENABLED=false`,
`SPRINGDOC_SWAGGER_UI_ENABLED=false`).

**`springdoc.default-{produces,consumes}-media-type: application/json`** (2026-08-22) — bez tego
springdoc wpisuje do schematu `*/*`, bo żaden kontroler nie deklaruje `produces`. Generator
klienta odwzorowuje to jeden do jednego i front musi sięgać po `content["*/*"]`. Jedna właściwość
zamiast `produces` przy każdym mapowaniu; **nie dodawaj `produces` do kontrolerów.**
`OpenApiContractTest` czyta typy mediów wprost z dokumentu, więc skasowanie tej właściwości
przestaje być cichą zmianą.

⚠️ **Dwie ciche pułapki springdoca, obie znalezione dopiero przez generator klienta** (2026-09-05).
Żadna nie wywalała builda i żadnej nie było widać w Swagger UI — dokument po prostu opisywał coś
innego, niż serwer robi. Naprawia je `OpenApiConfig`, nie adnotacje przy 66 operacjach:

- **Zadeklarowanie `@ApiResponse` kasuje wygenerowaną odpowiedź sukcesu.** Springdoc buduje `200`
  z typu zwracanego, ale gdy metoda deklaruje własne kody, **zostają tylko one** — a schemat
  sukcesu przelatuje na pierwszy z nich. `GET /api/competitions/{id}/season-markets` miał w
  dokumencie wyłącznie `404`, i to `404` niosło ciało sukcesu; **32 z 66 operacji** nie miały
  żadnego `2xx`. Dla generatora klienta „brak 2xx" znaczy `never`, więc te wywołania w ogóle nie
  dawały się skompilować, a `SeasonMarketView` **zniknął ze schematów**, bo nic go już nie
  referowało. Robi to `OperationCustomizer`: gdy nie ma `2xx`, przywraca je (kod z `@ResponseStatus`,
  inaczej 200) z ciałem, które springdoc wyliczył, a **każdemu 4xx/5xx podstawia `ProblemDetail`**
  z `application/problem+json` — czyli to, co naprawdę wraca (§7d). Nie „naprawiaj" tego,
  dopisując `@ApiResponse(responseCode = "200")` przy kolejnych metodach: lista do zapomnienia
  jest dokładnie tym, przed czym broni customizer (ta sama zasada co `EdgeCacheAdvice`, §6).
- **Schematy są kluczowane PROSTĄ nazwą klasy, więc bliźniacze rekordy zagnieżdżone kasują się
  nawzajem.** `Summary`, `Row`, `Pick`, `Side` i `PlayerRef` istniały po 2–4 razy w różnych
  modułach i do dokumentu trafiał **jeden**, wybrany kolejnością rejestracji. Skutek czytał się
  jak brak funkcji: `PredictionComparison.rows` było typowane wierszem **leaderboardu**, więc
  arkusz porównania „nie dało się zrobić"; `MatchRanking.Row` gubiło `betsPlaced` i `trend`,
  choć oba są w kodzie od początku. Kolidujące rekordy mają dziś jawne `@Schema(name = ...)`,
  a `SchemaNamesTest` skanuje classpath i **czerwieni się na duplikacie** — bez Dockera, bo to
  zwykły skan, nie test integracyjny.

### 7d. Kontrakt błędów

**Każdy błąd wychodzi jako `ProblemDetail` (RFC 9457), `application/problem+json`** — wszystkie
siedem `@RestControllerAdvice` plus catch-all. Handler zwraca **`ProblemDetail` wprost**, nie
`ResponseEntity<...>`: `ProblemDetail.forStatusAndDetail(status, e.getMessage())`. Dodatkowe pola
(np. lista błędów walidacji) idą przez `setProperty(...)`, bo to mechanizm rozszerzeń z RFC.

**Naruszenie unikatu to 409, każde inne naruszenie integralności to 500** (2026-09-24,
`GlobalExceptionHandler.handleIntegrityViolation`). Dwa równoległe requesty tego samego gracza
(podwójne kliknięcie) kończą się na unikalnym indeksie, a to wyścig do ponowienia, nie błąd serwera.
Rozpoznajemy go po `DuplicateKeyException` albo SQLState `23505` w łańcuchu przyczyn — **nie** po
samym `DataIntegrityViolationException`, bo pod tym typem jest też brakujący klucz obcy i `NULL`
w wymaganej kolumnie, czyli nasze błędy, które 409 zamaskowałby jako winę klienta. `detail` jest
ogólny, a log idzie przez `LogMasking`, bo komunikat Postgresa cytuje wartość, która złamała unikat.
Moduły z własną obsługą (`predictions`, `ConflictRetry` w `groups`/`notifications`, zmiana nicku)
zostają przy swojej — globalny handler jest siatką na te, o których nikt nie pomyślał.

**Błędy walidacji obsługuje wyłącznie `config/GlobalExceptionHandler`** (`handleMethodArgumentNotValid`,
2026-08-23): jedna implementacja dla wszystkich modułów, `detail = "Validation failed"` + lista
`errors`. Liczy `getAllErrors()`, **nie same `getFieldErrors()`** — inaczej znikają naruszenia
klasowe (`@AssertTrue`), czyli akurat te, które pilnują kontraktu zapisu typu.

⚠️ **Modułowy advice NIE MOŻE mieć własnego `@ExceptionHandler(Exception.class)`.** Taki catch-all
łapie też wyjątki frameworka — `AuthExceptionHandler` przez to zamieniał każdy błąd walidacji
w `users` na 500 i maskował to własnym handlerem walidacji. Catch-all jest **jeden**, globalny;
moduły obsługują wyłącznie swoje wyjątki domenowe.

Ujednolicone 2026-08-02; wcześniej połowa modułów zwracała własny rekord `ApiError`
(`status`/`error`/`message`/`details`/`timestamp`), przez co **ten sam endpoint** oddawał raz
jeden kształt, raz drugi — zależnie od tego, czy trafił w handler modułowy, czy przeleciał do
catch-alla. **Nie wprowadzaj własnego typu błędu w nowym module.**

### 7f. Eksport danych (RODO, decyzja 2026-09-24, wdrożone 2026-09-28)

**Eksport idzie mailem jako link do pliku JSON, nie w odpowiedzi.** `POST /api/me/account/export`
(202) wysyła na adres z konta link `PUBLIC_URL/api/account-export/{token}`, a ten oddaje plik jako
załącznik. Dawny synchroniczny `GET /api/me/account/export` **zniknął** i nie wracaj do niego: dawał
całe konto każdemu, kto ma access token, a link w skrzynce to ta sama ochrona co kod na obecny adres
przy zmianie e-maila (§7a) — skradziona sesja nie wyniesie danych bez skrzynki właściciela.
Cztery rzeczy, które to trzymają:

- **Pliku nie ma na dysku.** Link to token w Redisie (`account:export:link:<sha256>` → `userId`,
  `app.account.export.link-ttl`, 48 h), a JSON powstaje przy każdym pobraniu. Nie ma storage'u do
  sprzątania ani do zabezpieczenia; ceną jest dane „na chwilę pobrania", nie „na chwilę prośby".
- **Link jest jedynym uprawnieniem** — `/api/account-export/*` jest `permitAll`, bo otwiera się go
  w przeglądarce z maila. 256 bitów losowości zamyka zgadywanie; w Redisie leży tylko hash.
  Działa wielokrotnie do wygaśnięcia; konto usunięte (`DELETED`) dostaje 404 jak link nieznany.
- **Najwyżej jeden link na godzinę** (`app.account.export.cooldown`, 429 z `Retry-After`) — inaczej
  endpoint byłby sposobem na zasypanie skrzynki. Gdy SMTP padnie, blokada i link są cofane, bo gracz
  zobaczył błąd i spróbuje ponownie; mail idzie **poza transakcją** (§7a, pkt 2).
- **`PUBLIC_URL` musi być publicznym https** — pilnuje tego `ProductionConfigurationCheck` (§9),
  bo z localhost mail niósłby martwy link.

**Kierunek zależności jest tu odwrócony, tak samo jak przy `notifications` (§7c).** `users` nie może
sięgnąć do `predictions` ani `groups` — zależą one od `users`, więc strzałka w drugą stronę to cykl
i czerwone `ModularityTests`. Dlatego jest interfejs **`PersonalDataContributor`**, a każdy moduł
trzymający dane osobowe implementuje go u siebie i oddaje własną sekcję. Wstrzykiwana
`List<PersonalDataContributor>` sama składa odpowiedź.

**Interfejs mieszka w `shared`, nie w `users`** (poprawione 2026-08-30). Kiedy publikował go `users`,
kontrybutor **kosztował zależność od `users`** — a §2 mówi wprost, że `notifications` i `scoring`
nie zależą od `users` w ogóle. Dwie reguły wykluczały się nawzajem i `notifications` po prostu nie
oddawał niczego. `PersonalDataContributor` to czysty typ kontraktowy bez logiki, czyli dokładnie to,
co `shared` ma trzymać (§2), więc po przeniesieniu **żadna reguła nie musi ustąpić**: `achievements`
oddał przy okazji zależność od `users`, a `ranks` i `notifications` dostały swoje sekcje.

**Tokenów urządzeń NIE eksportujemy — tylko platformę i daty.** Token FCM jest zdolnością: kto go
ma, ten wyśle push na ten telefon. Wyeksportowany do pliku, który gracz sobie pobiera i przesyła
dalej, przestaje być jego prywatną sprawą. To ta sama zasada co „zero tokenów w logach" (§8);
wiersz urządzenia i tak jest w komplecie rozpoznawalny po platformie i datach.

**Dokładając moduł z danymi per user, dopisz mu kontrybutor** — inaczej eksport po cichu przemilczy
jego dane, a `ModularityTests` tego nie złapie, bo brak implementacji nie jest naruszeniem granicy.
To ta sama pułapka co lista sprzątająca przy `UserDeletedEvent` (§7e); pilnuje jej
`AccountExportIntegrationTest`, wyliczając sekcje po nazwie.

### 7e. Usunięcie konta (decyzja 2026-08-22)

`DELETE /api/me/account` **anonimizuje** (§8), nie kasuje: `login`/`email` na wartości
techniczne, `avatar_url` na `null`, `status = DELETED`, kasacja `user_identities` (żaden dostawca
nie wejdzie już na to konto) i rewokacja refresh tokenów. **Punkty i predykcje zostają** — inaczej
posypałyby się cudze rankingi.

**Sprzątanie w innych modułach idzie zdarzeniem `UserDeletedEvent`, nie zapytaniem.** `users`
tylko ogłasza fakt, a nasłuchujący sprzątają u siebie: `groups` kasuje członkostwa, a grupę, w której
usunięty był sam, **kasuje razem z nim**, `friends` kasuje znajomości, zaproszenia i osobisty link,
`notifications` kasuje device-tokeny i ustawienia,
`ranks` kasuje rangę z historią, `achievements` kasuje odznaki, `leaderboard` usuwa wpis
z sorted setu i znacznik.
**Dokładając moduł z danymi per user, dopisz go do tej listy** — `leaderboard` wypadł z niej przy
pierwszym podejściu i usunięte konto zostawało w globalnym rankingu jako wiersz z samym UUID
(przegląd 2026-08-23).

**Gracz prowadzący grupę z innymi osobami nie usunie konta, dopóki jej nie przekaże** (decyzja usera
2026-09-28, K72). Odmowa to 409 z `reason: GROUPS_TO_HAND_OVER` i listą `groups` (`id`, `name`). Grup
**nie da się rozwiązać** (§11), więc to jedyny sposób, żeby grupa nie została bez nikogo, kto ją prowadzi.
`users` nie może zapytać `groups` o własność (cykl: `groups` zależy od `users`), więc pytanie odwraca
interfejs **`shared.LedGroups`**, implementowany przez `groups` — ta sama sztuczka co `PlayerActivity`
niżej. Sprawdzenie i zdarzenie to dwa momenty, więc między nimi ktoś może dołączyć do grupy, w której
gracz był sam; wtedy `groups` przy sprzątaniu **przekazuje ją najdłużej obecnemu członkowi**, zamiast
ją kasować albo zostawiać bez właściciela. To siatka bezpieczeństwa, nie ścieżka, którą obsługuje front.

**Świadoma luka:** access token żyje do 15 minut, więc usunięte konto może jeszcze przez ten czas
wołać API. Refresh jest już rewokowany, więc sesja nie przedłuży się ani o minutę.
Zamknięcie tej szpary wymaga listy unieważnionych tokenów — do zrobienia, gdy ktoś uzna, że warto.

**Wyjątek: przerwana rejestracja kasuje konto twardo** (decyzja usera 2026-09-28,
`DELETE /api/me/account/sign-up`, `SignUpAbandonService`). Konto powstaje już przy weryfikacji kodu albo
logowaniu Apple/Google (§7a), a „Przerwij" na kroku nazwy obiecuje graczowi, że nic nie zostanie
zapisane — anonimizacja zostawiałaby martwy wiersz i łamała tę obietnicę. Twarde skasowanie jest
bezpieczne **wyłącznie** dla konta, które nic po sobie nie zostawiło, więc serwer odmawia 409:
`NICKNAME_CHOSEN`, gdy `login_generated` jest już fałszywe, i `ACCOUNT_IN_USE`, gdy gracz ma typ albo
członkostwo w grupie. Tamte dwa fakty leżą w `predictions` i `groups`, a `users` nie może ich zapytać
(cykl), więc pytanie odwraca interfejs **`shared.PlayerActivity`** — ta sama sztuczka co
`PersonalDataContributor` (§7f). Kasowane są `users`, `user_identities`, `refresh_tokens` i kody
(własne plus `LOGIN` na ten adres), a potem leci **ten sam `UserDeletedEvent`**, więc urządzenia,
ustawienia pushy i reszta sprzątają się tą samą drogą co przy usunięciu konta.
**Dokładając moduł, w którym gracz może zostawić ślad, którego nie wolno skasować twardo (typ, wynik,
członkostwo), dopisz mu `PlayerActivity`** — inaczej przerwana rejestracja skasuje konto, na które
ten ślad wskazuje. Ustawień i tokenów urządzeń to nie dotyczy: te sprząta zdarzenie.

---

## 8. Sekrety i dane wrażliwe

Trzy różne kategorie — nie mieszać:

**Sekrety aplikacji** (klucz API-Football, hasła do baz, `AUTH_RSA_PRIVATE_KEY`, SMTP, klucz FCM):
- NIGDY w kodzie, w commitowanym `application.yaml`, w `docker-compose.yml` z wartościami,
  ani w obrazie Dockera. Konfiguracja czyta wszystko przez `${ZMIENNA}` — trzymaj tak.
- Dev: `.env` (szablon `.env.example`), w `.gitignore`. Compose czyta go sam.
- Prod: menedżer sekretów hosta lub Vault / Docker/K8s Secrets. **Ten sam obraz na dev
  i prod** — różni się tylko źródło zmiennych środowiskowych.

**Hasła**: nie ma żadnych i nie będzie — auth jest passwordless (§7a).

**PII userów** (email, login) — Postgres, podlega RODO:
- Szyfrowanie at-rest na poziomie wolumenu bazy (przełącznik hostingu). Szyfrowanie
  kolumnowe tylko dla naprawdę wrażliwych pól — email zwykle go nie wymaga.
- **Płatności (jeśli kiedyś wejdą): nie trzymać u siebie** — operator (Stripe/Przelewy24),
  dane kart nie dotykają naszej bazy.
- **Usunięcie konta = anonimizacja, nie twardy DELETE** — predykcje i punkty muszą przetrwać,
  inaczej rozsypią się rankingi. Jedyny wyjątek to przerwana rejestracja, gdzie nie ma czego
  chronić (§7e).
- **Minimalizacja danych**: zbieraj tylko to, co potrzebne. Jeśli data urodzenia miałaby
  służyć wyłącznie weryfikacji wieku — rozważ flagę „18+" zamiast pełnej daty.
- **Logi: zero PII i zero tokenów.** `shared/LogMasking` (2026-08-22) czyści adresy e-mail
  (`<email>@domena`, domena zostaje, bo bez niej nie zdiagnozujesz dostawcy poczty), JWT-y,
  nagłówki `Bearer` i długie sekrety (hashe, tokeny urządzeń). **Identyfikatory zostają** —
  UUID usera i `apiId` meczu są nam potrzebne do debugowania i nie są danymi wrażliwymi.
  Wołają go **oba miejsca logujące wyjątki**: `config/GlobalExceptionHandler`
  i `AuthExceptionHandler`. To nie kosmetyka: komunikat `DataIntegrityViolationException`
  z Postgresa cytuje wartość, która złamała unique — czyli **adres e-mail wprost w stacktrace**.
  Dlatego logujemy `LogMasking.describe(e)` zamiast przekazywać wyjątek do loggera.
  Poziom naszych pakietów to `LOG_LEVEL_APP` (**domyślnie `INFO`**, dev podnosi do `DEBUG`).
  ⚠️ Maskowanie działa na **naszych** logach; biblioteki logujące własnym kanałem (Hibernate SQL,
  Spring) go nie przechodzą — trzymaj je na `INFO` i nie włączaj `show-sql` na produkcji.

---

## 9. Infra (docker-compose)

Serwisy: `app` (8080), `postgres` (5432), `redis` (6379), `mailpit` (SMTP 1025 / UI 8025),
`api-football-mock` (8090), `caddy` (80/443). Sekrety przez `.env` — NIE commituj.

**Co wstaje, wybiera `COMPOSE_PROFILES` w `.env`** (2026-08-31). `postgres`, `redis` i `app`
wstają zawsze; `dev` dokłada Mailpita i mocka, `proxy` dokłada Caddy'ego. Compose czyta tę zmienną
sam, więc lokalne `docker compose up -d --build` zostaje bez zmian — `.env.example` ma `dev`.

**Na produkcji ustaw `proxy` i NIE ustawiaj `dev`.** Wcześniej guard miał wyłącznie `caddy`,
a mock i Mailpit nie miały żadnego, więc udokumentowana komenda produkcyjna podnosiła je **razem
z aplikacją**: symulator dostawcy mielący świat w tle i skrzynka przechwytująca pocztę na maszynie,
która ma wysyłać kody logowania przez SES. Zajmowały grosze pamięci, ale to nie o pamięć chodzi —
narzędzia deweloperskie nie mają czego szukać obok produkcyjnej bazy. Sprawdzisz to bez wdrażania:
`docker compose config --services` wypisuje dokładnie to, co ruszy.

**Compose jest gotowy na serwer, i każda z czterech rzeczy ma powód** (2026-09-24):

- **`restart: unless-stopped`** na `postgres`, `redis`, `app` i `caddy`. Po restarcie hosta albo
  OOM-kill aplikacja wstaje sama; `unless-stopped`, nie `always`, żeby ręczne `docker compose stop`
  zostało zatrzymaniem.
- **Limity pamięci.** `app` ma `APP_MEM_LIMIT` (2 GB), a JVM bierze **65%** z limitu kontenera, nie
  z hosta — bez limitu `MaxRAMPercentage` liczył się od 8 GB CX33, czyli ~6 GB sterty obok Postgresa.
  65, nie 75, bo przy 2 GB reszta (metaspace, code cache, bufory) potrzebuje ~0,5 GB i przy 75%
  kontener dostawałby OOM-kill od jądra zamiast `OutOfMemoryError` od JVM. `redis` ma `REDIS_MEM_LIMIT`
  (768 MB) i `--maxmemory` 512 MB z **`noeviction`**: ranking to sorted set bez kopii w bazie (§2),
  więc przy pełnej pamięci Redis ma **odmówić zapisu**, a nie po cichu wyrzucić czyjś wynik.
- **Rotacja logów** — kotwica `x-logging` (`json-file`, 5 × 20 MB) na każdej usłudze. Bez niej logi
  Dockera rosną do zapełnienia dysku.
- **Czas zamykania.** `stop_grace_period: 45s` dla `app`, bo Docker domyślnie daje 10 s, a asynchroniczne
  listenery ginęły w pół kroku. W środku mieści się: łagodne zamknięcie HTTP
  (`spring.lifecycle.timeout-per-shutdown-phase`, 20 s) i dokończenie zadań executora
  (`spring.task.execution.shutdown.await-termination-period`, 20 s). **Zmieniając którąkolwiek z tych
  trzech liczb, sprawdź, czy suma dalej mieści się w `stop_grace_period`**; co nie zdąży, podniesie
  ponawianie publikacji (§2b), ale kosztem kilkunastu minut opóźnienia.

**Wszystkie porty są związane do `127.0.0.1`** — na maszynie z publicznym IP `5432:5432`
wystawiłoby Postgresa całemu internetowi. Dev działa bez zmian (`localhost:8080` itd.),
bo pętla zwrotna jest osiągalna z hosta; z zewnątrz nie ma nic.

**Produkcja: jeden origin za reverse proxy.** `caddy` siedzi na 80/443 i rozdziela po ścieżce:
`/api/*` → `app:8080`, reszta → statyki frontu z `WEB_DIST_PATH` (katalog z `npm run build`).
Dzięki temu front i API są **tym samym originem**, więc CORS znika, a ciastko refresha
(§7a) działa z `SameSite=Strict`. Caddy bierze certyfikat z Let's Encrypt sam.
`actuator`, `swagger-ui` i `v3/api-docs` proxy zwraca jako 404 — nie są osiągalne z zewnątrz
niezależnie od konfiguracji springdoc.

```
COMPOSE_PROFILES=proxy SITE_ADDRESS=typer.pl WEB_DIST_PATH=/srv/typer-web docker compose up -d
```

Flaga `--profile proxy` **nadpisuje** `COMPOSE_PROFILES` z `.env`, a nie sumuje się z nią
(sprawdzone: przy `dev` w `.env` i tak wstają tylko `app`, `postgres`, `redis`, `caddy`), więc obie
drogi są poprawne. Groźne jest co innego: **gołe `docker compose up -d` na serwerze, na którym
w `.env` został `dev`** — wtedy mock i Mailpit wracają, i to bez żadnego ostrzeżenia. Dlatego na
produkcji do `.env` wpisuje się `COMPOSE_PROFILES=proxy`; wtedy nawet komenda bez flagi jest dobra.

**Profil `prod` odmawia startu z konfiguracją deweloperską** (2026-09-24). Wzorem `.env` na serwer jest
**`.env.production.example`**, nie `.env.example` — ten drugi ma `AUTH_COOKIE_SECURE=false`
i `COMPOSE_PROFILES=dev`, a kopiuje się go odruchowo. `SPRING_PROFILES_ACTIVE=prod` włącza
`application-prod.yaml` (Swagger wyłączony, ciastko `Secure`) i `config/ProductionConfigurationCheck`,
który przerywa start **jednym błędem z pełną listą**, gdy: pusty klucz RSA, issuer `.local`, poczta na
Mailpicie albo `localhost`, pusty klucz API-Football, URL albo ligi mocka (`1001`/`1002`), brak
jakiegokolwiek client id Google/Apple, Swagger włączony, ciastko bez `Secure` albo `PUBLIC_URL` inny niż
publiczny https (link w mailu z eksportem, §7f). Dotąd każda z tych
rzeczy kończyła się po cichu: WARN i tymczasowy klucz, kody logowania wysyłane w próżnię, pusta baza.
⚠️ **Zmienna środowiskowa wygrywa z `application-prod.yaml`** — compose przekazuje
`SPRINGDOC_*_ENABLED` i `AUTH_COOKIE_SECURE` z domyślnymi wartościami, więc sam plik profilu ich nie
wymusi. Dlatego walidator sprawdza **wartości efektywne**, a nie ufa plikowi. Dokładając zmienną, bez
której produkcja działa „prawie", dopisz ją do walidatora i do wzoru.

**Porty hosta są konfigurowalne i domyślnie związane do `127.0.0.1`** (`DOCKER_BIND_HOST`,
`POSTGRES_HOST_PORT` itd.). Wiązanie do pętli zwrotnej trzyma bazę poza internetem na maszynie
z publicznym IP. Jeśli kontener staje w stanie **`Created`** i `docker compose start` mówi
*„Ports are not available … forbidden by its access permissions"*, to **port hosta jest zajęty**
— najczęściej przez lokalnie zainstalowanego Postgresa na 5432. Nie odwiązuj od `127.0.0.1`,
tylko zmień port hosta (`POSTGRES_HOST_PORT=5433`); aplikacja i tak gada z bazą po sieci
dockerowej, a port hosta służy wyłącznie narzędziom (psql, IDE).

**Mock API-Football** (`mock-api-football/`, pełny opis w jego README): lokalny,
deterministyczny symulator API-Football v3 (Node, zero zależności, bez bazy — świat
= funkcja `(seed, czas)`). 2 ligi (1001/1002) × 10 drużyn, sezony = rok kalendarzowy,
mecz w lidze co `MOCK_CYCLE_MINUTES` (default 120; ligi przesunięte o pół cyklu → ~2 mecze
zawsze live, progresują w czasie rzeczywistym). Przełączenie:
`API_FOOTBALL_BASE_URL=http://api-football-mock:8080` + dowolny niepusty `API_FOOTBALL_KEY`
(z hosta: `http://localhost:8090`). Klucz `force-429` wymusza HTTP 429.

```
cp .env.example .env      # API_FOOTBALL_KEY, hasła; opcj. GOOGLE/APPLE_CLIENT_IDS + AUTH_RSA_PRIVATE_KEY
docker compose up -d --build
./gradlew test            # w tym granice modułów; contextLoads wymaga Dockera (Testcontainers)
```

**Seed dev grup** (`dev/seed-dev-groups.sql`, **poza** classpath Flyway): membership wymaga
userów sprovisionowanych w runtime, więc Flyway tego nie zna. Rerunnable
(`ON CONFLICT DO NOTHING`). Odpal po starcie stacku i po zarejestrowaniu userów:

```
docker compose exec -T postgres psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" < dev/seed-dev-groups.sql
```

**Mail.** Dev: `mailpit`, kody lądują w UI `http://localhost:8025`, nic nie wychodzi na świat.
Prod: **Amazon SES SMTP** — **NIE wysyłać kodów z SMTP samego VPS-a** (Hetzner: IP na
blacklistach, a deliverability kodu logowania jest krytyczna). Host aplikacji: Hetzner CX33.

**Setup od zera**: `git clone` → wrzuć otrzymany `.env` do roota → `docker compose up -d --build`.
Reset bazy po zmianie migracji: `docker compose down -v`.

---

## 10. Warstwa klienta API-Football

Wszystko w `com.typer.football.internal.client` (niewidoczne dla innych modułów).

Warstwy: **API JSON → DTO → mapper → encja JPA**. Żelazna zasada: **DTO ≠ encja.**
DTO odwzorowuje brzydki kształt API (nullable, snake_case), encja to nasz czysty model.
Nigdy nie używaj DTO jako encji.

Struktura: `ApiFootballClient` + `ApiResponse<T>` + `Paging` w korzeniu; `config/`
(`RestClient` na JDK `HttpClient`, nagłówek `x-apisports-key`, timeouty,
`ApiFootballRateLimitInterceptor` — dławi i loguje limity, **NIGDY klucza**);
`exception/`; `dto/<zasób>/` + `dto/common/`.

Reguły DTO (pod pułapki API i scoring §5/§6):
- **`odd` zostaje `String`** w DTO → `BigDecimal` dopiero w mapperze.
- **`value` w oddsach i `fixtures/statistics` = `Object`** (raz liczba, raz `"62%"`, raz `null`).
  Wartość nieparsowalna → `null`, nie wysypanie syncu.
- `@JsonIgnoreProperties(ignoreUnknown = true)` na każdym rekordzie.
- Pole JSON `for` (słowo kluczowe Javy) → `@JsonProperty("for")` **na komponencie rekordu**
  (nie jawny konstruktor — Sonar S6207). Daty: `OffsetDateTime`/`LocalDate`.
- Każdy nowy zasób = nowy gateway, który zna swój `path` i woła
  `ApiFootballClient.get(...)` lub `getAllPages(...)`.
- **DTO bez gatewaya nie trzymamy** (2026-09-13). Skasowane: `CoachDto`, `TeamStatisticsDto`,
  `FixturePlayersDto`, `TransferDto`, `PlayerProfileDto`. To **nie** są braki dostawcy — te endpointy
  istnieją; my ich nie wołamy, bo żaden widok o nie nie prosi, a mapowanie, którego nic nie
  wykonuje, nikt nie sprawdzi z realną odpowiedzią i cicho się zestarzeje.
  ⚠️ **Trenera mamy i to za darmo** — `/fixtures/lineups` niesie zagnieżdżone
  `coach {id, name, photo}` (`LineupDto.Coach`, zapisywane w `fixture_lineups.coach_*`), więc
  `CoachDto` był drugą, płatną drogą (1 zapytanie na trenera) po dane, których nikt nie chce:
  wiek, wzrost, wagę i przebieg kariery. Nie odtwarzaj go „bo brakuje trenera".
  Podobnie forma liczy się z **naszych** `fixtures`, nie z `/teams/statistics`.
  **Forma i mecze bezpośrednie to stan sprzed oglądanego meczu** (decyzja produktowa 2026-09-24): zapytania
  biorą mecze rozegrane przed jego gwizdkiem, więc karta meczu sprzed miesięcy pokazuje formę, z jaką
  drużyny do niego przystępowały, a nie dzisiejszą — łącznie z tym, że sam mecz nie wlicza się do swojej
  formy. „Potencjał" (`fixture_predictions`) i tak jest przedmeczowy, bo dostawca liczy go per mecz.
  **Oddsowa piątka zostaje** (`OddsDto`, `OddsLiveDto`, `OddsMappingDto`, `BetTypeDto`,
  `BookmakerDto`) — tam „nieużywane" znaczy „przygotowane pod post-MVP" (§5), a nie „zapomniane".

**Zasób listowy → ZAWSZE `getAllPages(...)`, nigdy `get(...)`.** API-Football paginuje, a rozmiar
strony **różni się per endpoint**: `/players` co 20, `/odds` co 10, `/odds/mapping` co 100,
`/players/profiles` co 250. `get` widzi tylko pierwszą stronę — braki wyglądają jak „liga ma mniej
zawodników", nie jak błąd. `getAllPages` chodzi do `paging.total`, z limitem
`apifootball.max-pages` i WARN-em, gdy limit uciął dane. `get` zostaje wyłącznie
dla zapytań z natury jednowynikowych (`?id=`, `?team=`, `?fixture=`, `/status`).

⚠️ **Pierwsza strona nigdy nie niesie `page`** (poprawione 2026-09-24). `/fixtures` i `/leagues`
u dostawcy nie paginują i na `page=1` odpowiadają **HTTP 200** z `errors: {"page": "The Page field
do not exist."}`, a `getAllPages` doklejał `page` do każdego żądania — produkcja wstałaby bez meczów,
bez pollingu na żywo i bez drużyn, przy zielonych testach, bo mock przyjmował `page` wszędzie.
Dziś pierwsze żądanie idzie z gołym zapytaniem, a `page=N` dokładamy wyłącznie od N = 2 i tylko
wtedy, gdy `paging.total` poprzedniej odpowiedzi to przewiduje. Mock odrzuca `page` na `/fixtures`
i `/leagues` tak samo jak dostawca; na pozostałych endpointach brzmienia nie znamy, więc go tam
nie zmyślamy.

⚠️ **Default `max-pages` to 60, nie 20** (poprawione 2026-09-13). Realna liga to 20 klubów
× ~28 zawodników **z występami**, czyli ~550 wierszy, czyli **28–35 stron** po 20. Przy limicie 20
sync brał 400 z 550 i **cicho gubił resztę** — a `/players` nie deklaruje żadnego porządku, więc
król strzelców potrafił siedzieć na stronie 27. Rozstrzygało to rynki `TOP_SCORER` i `TOP_ASSIST`
(20 i 10 pkt) **na złym zawodniku**, a `/leaders` pokazywało niepełną ligę. WARN o obcięciu leciał
od początku i nikt go nie czytał — dlatego limit ma być z zapasem, a nie „w sam raz".

**Limit planu darmowego to 100 requestów/dzień.** Dlatego statystyki zawodników chodzą
**cronem dziennym**, nie fixed-delay (~30 requestów na ligę na przebieg).

⚠️ **Wpis `statistics` z `/players` zapisujemy tylko wtedy, gdy należy do pytanej rozgrywki**
(2026-09-13). Pytamy `?league=X&season=Y`, ale odpowiedź nie jest kontraktowo zawężona do X, a wpis
z innej rozgrywki zapisany przeciwko temu sezonowi psuje dokładnie to, przed czym broni reguła
„dorobek to SUMA po klubach" (§5) — rynek `TOP_SCORER` (20 pkt) rozstrzygnąłby się na doliczonym
dorobku z innych rozgrywek. `belongsToAnotherCompetition` odrzuca wyłącznie **jawną** niezgodność
id ligi albo roku; brak bloku `league` przepuszczamy, bo odpowiedź na `?league=X` i tak jest o X,
a fail-closed gubiłby tu realne wiersze.

**Start aplikacji nie pobiera składów, które już mamy** (2026-09-13). `ReferenceSyncService` chodzi
przy `ApplicationReadyEvent` **i** cronem, a squady to ~20 z ~22 zapytań na ligę — czyli każdy deploy
kosztował tyle, co cała dobowa synchronizacja referencyjna. Przy starcie pomijamy drużynę, która ma
już jakiegokolwiek zawodnika (`existsByTeam_ApiId`); świeże wdrożenie z pustą bazą pobiera wszystko
normalnie, a transfery i tak dociąga **codzienny** przebieg, który squady odświeża zawsze.
Cron jest konfigurowalny jak jego rodzeństwo (`football.sync.reference-cron`) i musi zostać
**przed** 04:15/04:30, bo to on odświeża `covers_*` czytane przez późniejsze joby.

⚠️ **Hierarchia wyjątków klienta jest trójstopniowa i nie wolno jej spłaszczyć:**

```
ApiFootballException              — jednorazowa wpadka, pętla leci dalej
└─ ApiFootballBackoffException    — PRZERWIJ przebieg: kolejne żądania polegną tak samo
   ├─ ApiFootballRateLimitException  (429 albo errors.rateLimit / errors.requests)
   └─ ApiFootballAccessException     (errors.token / plan / subscription)
```

Wszystkie trzy dziedziczą po `ApiFootballException`, więc `catch (ApiFootballException |
RestClientException)` **połyka je wszystkie** i pętla leci dalej, dokładając zapytań ponad limit —
czyli robi dokładnie to, przed czym broni ten akapit. Każda pętla po meczach musi łapać
`ApiFootballBackoffException` **osobno i wcześniej** (albo przepuścić go do zewnętrznego handlera,
który kończy przebieg). **Łap nadtyp, nie `ApiFootballRateLimitException`** — inaczej martwy klucz
znów przeleci przez cały przebieg.

⚠️ **Nie każdy błąd przychodzi błędnym kodem HTTP — i to jest sedno tego akapitu** (poprawione
2026-09-13). Przy nieważnym lub brakującym kluczu API-Football odpowiada **HTTP 200** z wypełnionym
`errors.token`; nasz własny mock odwzorowuje to jeden do jednego (`MOCK_REQUIRE_KEY`). Dotąd taka
odpowiedź stawała się gołym `ApiFootballException`, czyli „jednorazową wpadką" — a wygasły klucz
nie jest wpadką jednorazową. Skutek: co 5 minut `LineupSyncService` i `FixtureStatisticsSyncService`
przechodziły przez **wszystkie** mecze, paląc pulę na żądania, z których żadne nie miało prawa się
udać, i waląc w odrzucający endpoint tysiące razy dziennie — czyli prosto w blokadę firewallem
z akapitu niżej. Dlatego `ApiFootballClient` klasyfikuje **klucze mapy `errors`**, nie sam status.
Dokładając rozpoznanie nowego błędu, dopisz klucz do `QUOTA_ERROR_KEYS` albo `ACCESS_ERROR_KEYS`
i nigdzie indziej.

**Drugi limit, groźniejszy: na minutę.** Poza pulą dzienną (`x-ratelimit-requests-*`) API ma
limit minutowy (`X-RateLimit-Limit`/`X-RateLimit-Remaining`), a jego przekroczenie — ciągłe albo
skokiem ruchu — dokumentacja opisuje jako **blokadę przez firewall, czasową lub trwałą, bez
uprzedzenia**. Dzienne 100 nie chroni przed tym: sto requestów wystrzelonych w jednej minucie
mieści się w dziennej puli i może wywalić dostęp.
**Wywołanie `/status` nie zużywa puli dziennej** — i dlatego robimy nim **jedno** zapytanie przy
starcie (`ApiFootballAccountProbe`): loguje plan, `active` i zużycie doby, a **odrzucony klucz
krzyczy ERROR-em od razu**, zamiast objawić się dopiero o 04:00 serią nieudanych syncy.
⚠️ **Nigdy nie loguj `account` z tej odpowiedzi** — niesie imię, nazwisko i adres e-mail
właściciela konta, czyli PII z §8. Logujemy wyłącznie `subscription` i `requests`.

**Stan puli w `/actuator/health` bierze się z nagłówków, nie z dodatkowych zapytań.**
`ApiFootballRateLimitInterceptor` zapisuje ostatnio widziane `x-ratelimit-*` do `ApiFootballQuota`,
a `ApiFootballHealthIndicator` je tylko odczytuje. Odpytywanie `/status` przy każdym sprawdzeniu
zdrowia byłoby ruchem co 30 sekund po nic.
⚠️ **Ten wskaźnik jest ZAWSZE `UP`**, nawet przy zerowej puli — celowo. §7 opisuje, dlaczego compose
pyta o grupę `readiness`, a nie o agregat: wyczerpana pula u dostawcy **nie ma prawa restartować
aplikacji**, która poprawnie obsługuje ruch z bazy. Wskaźnik ma informować, nie ubijać.
Odpowiedź widać i tak tylko po autoryzacji (`show-details: when_authorized`).

**Rozkładania w czasie NIE pilnuje już autor nowego syncu — pilnuje go interceptor**
(2026-09-13). `ApiFootballRateLimitInterceptor` robi dwie rzeczy, obie przed pierwszym bajtem:

- **Rezerwuje slot.** Każde żądanie dostaje własny moment startu odległy o
  `apifootball.min-request-interval` (**250 ms**, czyli sufit ~240/min — pod limit planu PRO 300/min
  z zapasem; na ULTRA można zejść do 133 ms). Rezerwacja idzie pod blokadą, **sen już nie** — inaczej
  trzymalibyśmy lock przez cały round-trip do dostawcy.
- **Cofa się o minutę, gdy `X-RateLimit-Remaining` spadnie do 3.** Nie śpi na miejscu, tylko
  przesuwa wspólny „następny slot" na początek kolejnej minuty — więc ten sam mechanizm obsługuje
  oba przypadki i nie ma drugiej ścieżki usypiania do zepsucia.

Powód jest konkretny: blok cronów 04:00–04:30 strzelał sekwencyjnie ~52 zapytania **na ligę** bez
żadnej przerwy, a przy 10 ligach i 100 ms latencji dostawcy to ~600/min — **dwukrotność limitu PRO**.
Chroniła nas wyłącznie latencja API, czyli przypadek. Interceptor czytał `X-RateLimit-Remaining`
od początku i tylko go **logował**; teraz z niego korzysta.
**Polling na żywo ma własny scheduler** (2026-09-24). Przy wątkach wirtualnych Spring używa
`SimpleAsyncTaskScheduler`, który joby `fixedDelay` wykonuje **na jednym wątku**, jeden po drugim —
więc sprawdzanie wyników co 60 s czekało za statystykami, składami, tabelami i oknem meczów, a dławik
potrafi uśpić ten wątek nawet na 75 s. Push „GOL!" przychodził wtedy z opóźnieniem liczonym w minutach.
Dziś `syncLiveFixtures` idzie przez `@Scheduled(scheduler = "livePollScheduler")`: dalej `fixedDelay`,
więc dwa przebiegi pollingu nigdy się nie nakładają, ale kolejka pozostałych jobów go nie dotyczy.
Tempo zapytań trzyma dalej wyłącznie dławik, wspólny dla obu schedulerów.
⚠️ **Drugi bean `TaskScheduler` wyłącza domyślny scheduler Boota** (`@ConditionalOnMissingBean`),
a wtedy **wszystkie** joby przenoszą się na wątek pollingu. Dlatego `config/SchedulingConfig` buduje
`taskScheduler` jawnie tym samym builderem (z `spring.task.scheduling.*`), a
`LivePollSchedulerIntegrationTest` sprawdza, że oba istnieją osobno.

⚠️ **Dławik jest na kliencie, nie na jobie** — nie dokładaj `Thread.sleep` do pętli syncu, bo
opóźnienia się zsumują. Test sprawdza odstęp i arytmetykę granicy minuty
(`ApiFootballRateLimitInterceptorTest`), bez Dockera.

### Czego API-Football nie da — nie szukaj

| Czego brakuje | Co robimy |
|---|---|
| czyste konta per zawodnik | liczymy sami ze składów (start w wyjściowej XI + mecz bez straconego gola) |
| reguły tie-breaku tabeli | zostają tekstem we froncie |
| statystyka „big chances" | wiersz „Sytuacje bramkowe" **wypadł z projektu** — do naniesienia w Figmie |
| ~~podział statystyk na połowy~~ **JEST od 3.9.3** | `/fixtures/statistics?half=true` — **dane od sezonu 2024**. Dziś nie wołamy tego parametru; jeśli front poprosi o statystyki per połowa, to jest do zrobienia, nie do odrzucenia. |
| skład „przewidywany" vs „oficjalny" | jest tylko potwierdzony |
| `expected_goals` wszędzie | tylko część rozgrywek; mock go nie emituje → w dev zawsze `null` |

**Część danych budujemy sami i mamy je dopiero od teraz:** czyste konta liczymy ze składów
(zbieranych od 2026-07-28), forma z **naszych** `fixtures` (okno syncu −1/+7 dni). Pierwsze
tygodnie będą niepełne i **to jest oczekiwane, nie bug**. Nie „naprawiaj" tego wołaniem API
na odczycie.

**Dostawca mówi, czego dla danego sezonu NIE MA — `seasons.covers_*`** (2026-09-13).
`/leagues` oddaje przy każdym sezonie blok `coverage`; parsowaliśmy go od początku i **wyrzucali**,
więc sync dobijał się o składy i statystyki do rozgrywek, których dostawca dla nich nie prowadzi.
Pięć flag (`covers_lineups`, `covers_fixture_statistics`, `covers_players`, `covers_standings`,
`covers_predictions`) uzupełnia `SeasonMapper` przy okazji `ReferenceSyncService` — **zero dodatkowych
zapytań**, bo to ten sam payload.
⚠️ **Brak bloku `coverage` znaczy „pokryte", nie „niepokryte"** (`covered(...)` odrzuca wyłącznie
jawne `false`, kolumny mają `DEFAULT TRUE`). Fail-open jest tu celowy: kosztem pomyłki w jedną
stronę jest jedno zmarnowane zapytanie, a w drugą — **trwale nieodebrane dane**, których nikt nie
zauważy, dopóki nie rozstrzygnie się rynek sezonowy.

**Wszystkie pięć flag jest wpiętych** (decyzja usera 2026-09-13) i każda odcina całą kategorię
zapytań dla rozgrywki, o której dostawca sam mówi, że danych nie prowadzi:

| flaga | kto czyta | ile oszczędza |
|---|---|---|
| `covers_lineups` | `LineupSyncService` (oba przebiegi) | ~13 zapytań na mecz + całe dociąganie wstecz |
| `covers_fixture_statistics` | `findStatisticsCandidates` | **~48 zapytań na mecz** |
| `covers_standings` | `StandingSyncService` | ~48 na ligę na dobę |
| `covers_players` | `PlayerStatisticsSyncService` | ~30 na ligę na dobę |
| `covers_predictions` | `findPredictionCandidates` | 1 na mecz |

Bramka stoi **w zapytaniu** tam, gdzie job bierze kandydatów listą `apiId` (statystyki, składy,
predykcje), i **w serwisie** tam, gdzie sezon i tak jest wczytany (tabela, statystyki zawodników).
Nie przenoś tego do pętli — filtr w SQL-u jest jedynym miejscem, w którym mecz nie zdąży wygenerować
żądania.

**Fałszywe `false` nie jest trwałe i dlatego to się opłaca.** Flagi odświeża `ReferenceSyncService`
**codziennie o 04:00 i przy każdym starcie aplikacji** — czyli zanim o 04:15 i 04:30 ruszą joby,
które je czytają. Dostawca dokładający pokrycie w trakcie sezonu jest podłapany następnego ranka,
bez wdrożenia. Gdy `/leagues` tego dnia nie przejdzie, zostają **stare** flagi, nie domyślne.
⚠️ **Widoczność jest w `ReferenceSyncWriter`, nie przy pominięciu** — jeden WARN na dobę na ligę,
wyliczający czego nie zbieramy. Kuszące jest logowanie przy każdym pominięciu, ale sama tabela
schodzi co 30 minut, więc byłoby to ~48 rutynowych WARN-ów dziennie na rozgrywkę i nauczyłoby
wszystkich ignorować ten poziom. Same miejsca pominięcia logują `DEBUG`.

**Korekty i tabele pytają dostawcę tylko wtedy, gdy mają o co** (2026-09-24). Dwa joby płaciły
z puli za nic:

- **Przemiatanie korekt** pobierało zdarzenia każdego meczu co 15 minut przez całe okno korekt
  (2 h), czyli ~8 zapytań na mecz. Dziś `FixtureWindowSyncService` dociąga je tylko, gdy wynik
  z okna (`goals`, `fulltime`, karne) **różni się od utrwalonego**, plus **raz w połowie okna** —
  to jedno spojrzenie łapie poprawki strzelców, asyst i kartek, których wynik nie zdradza. Połowę
  okna liczymy względem poprzedniego przebiegu (pole w jobie), więc przebieg opóźniony przez dławik
  niczego nie przeskoczy; restart najwyżej powtórzy jedno spojrzenie. Po P2-1 z `prod-readiness.md`
  (zdarzenia z `/fixtures?ids=`) temat znika całkiem.
- **Tabela** schodziła co 30 minut także w dni bez meczów (~48 zapytań na ligę na dobę). Dziś
  `StandingSyncService` pyta o nią, gdy w sezonie trwa mecz **albo** jakiś skończył się w ciągu
  ostatnich **3 godzin** (dostawca przelicza tabelę z opóźnieniem, więc jedno zapytanie tuż po gwizdku
  mogłoby złapać stary stan), a poza tym **raz na dobę** i przy pierwszym przebiegu po starcie — na
  zmiany spoza boiska, jak odjęte punkty.

**Składy mają dociąganie wstecz i to nie jest luksus** (2026-09-13). `syncLineups` pyta wyłącznie
o okno **±1 h wokół gwizdka**, więc restart aplikacji w złej minucie albo skład opublikowany późno
zostawiał mecz **na zawsze** bez składu — a czyste konta liczymy właśnie z `fixture_lineup_players`,
czyli rynki `MOST_CLEAN_SHEETS_GK`/`_DEF` (po 10 pkt) dostawały trwałą dziurę, o której nic nie
krzyczało. `/fixtures/lineups` **zostaje dostępne po meczu**, więc `backfillMissedLineups` co 6 h
bierze mecze FINISHED bez ani jednego wiersza składu z ostatnich `lineup-backfill-window` (3 dni),
najwyżej `lineup-backfill-batch` (20) na przebieg. Trzy rzeczy trzymają koszt w ryzach:
okno jest krótkie, paczka mała, a kandydatów zawęża `covers_lineups` — bez tej flagi rozgrywka,
której dostawca nigdy nie da składów, kosztowałaby 12 zapytań **na każdy mecz**, w kółko.
Przy zdrowym syncu zapytanie nie zwraca nic i przebieg kosztuje **zero**.

**Poprzedni sezon pobieramy raz, dla pickera rynków sezonowych** (decyzja aplikacji 22, wdrożone 2026-10-05).
Rynki sezonowe zamykają się przed pierwszą kolejką, więc picker nie ma z czego liczyć kolejności ani podpisu
poza poprzednim sezonem albo poprzednią edycją („26 goli w sezonie 25/26”, „Beniaminek”, „Półfinał w 2022”).
`PreviousSeasonSyncService` (cron `previous-season-cron`, 04:40) bierze dla każdej ligi najnowszy sezon
starszy od bieżącego i pobiera tylko to, czego nie ma: tabelę (1 zapytanie), statystyki zawodników (do
~35 stron) i cały terminarz (1 zapytanie). Terminarza **nie zapisujemy jako meczów** — liczymy z niego tylko
etap, do którego doszła każda drużyna, i miejsca 1–4 z finału i meczu o 3. miejsce (`SeasonTeamResults`
→ `season_team_results`). Wstawione mecze sprzed roku wpadałyby w formę, rozliczenia i ścieżki ogłaszania
końca meczu, a do etapu nic więcej nie trzeba. Koniec ustawia `seasons.history_synced_at` i odtąd sezon
kosztuje **zero**; odczyt (`PickerHistory`) traktuje sezon bez tego znacznika jak nieobecny.
**Czyste konta poprzedniego sezonu dociągamy ze składów, w paczkach** (decyzja usera 2026-10-05). Liczymy je
ze składów, a sezonu, którego nie śledziliśmy na żywo, składów nie mamy. Sync poprzedniego sezonu zapisuje
więc z terminarza kolejkę rozegranych meczów **bez naszego składu** (`clean_sheet_backlog`, tylko
`FT`/`AET`/`PEN`, bo walkower składów nie ma, a 3:0 na papierze to nie czyste konto). Kolejkuje się mecze,
nie sezony: liga wdrożona w lutym ma składy od lutego, a sierpień–styczeń trafia do kolejki — inaczej picker
pokazywałby pół sezonu jako cały. `CleanSheetBackfillService` (`clean-sheet-backfill-cron`, 04:50) bierze
co dzień najwyżej `clean-sheet-backfill-batch` (300) meczów, **ale nigdy nie schodzi poniżej
`clean-sheet-backfill-reserve` (5000) zapytań zostałych w dziennej puli** (`ApiFootballQuota`), żeby nie
zostawić pollingu na żywo bez zapytań. Pobiera składy i dopisuje +1 wyjściowej jedenastce drużyny, która nie
straciła gola. Cztery rzeczy trzymają to w ryzach:

- Mecz liczy się w jednej transakcji ze znacznikiem `counted_at`, więc powtórka niczego nie dubluje.
- **Mecz liczy się tylko wtedy, gdy przyszły wyjściowe jedenastki obu drużyn.** Pusta odpowiedź to brak
  danych, nie mecz, w którym nikt nie zachował czystego konta — inaczej brak wyglądałby jak zmierzone zero.
- Każda nieudana próba (brak składów, błąd dostawcy) zwiększa `attempts`; po 3 mecz jest pomijany (`skipped`)
  z WARN-em. Jeden zepsuty mecz nie może trzymać całej ligi w stanie „nieznane” na zawsze.
- Starter bez wiersza statystyk w tej drużynie (transfer w trakcie sezonu) traci to czyste konto — logujemy
  to na INFO, bo innego źródła nie ma.

Pusta odpowiedź dostawcy (tabela, statystyki, terminarz) **nie zamyka** pobierania poprzedniego sezonu:
przebieg kończy się WARN-em i wraca następnego dnia, bo `history_synced_at` jest jednorazowe. Etap drużyny
liczymy od daty: runda pucharowa rozegrana przed pierwszym meczem fazy tabeli to `QUALIFYING`, a finał
dwumeczowy rozstrzyga suma bramek. W lidze (bez finału) picker układa drużyny po miejscu w tabeli, nie po
etapie — inaczej baraż po sezonie zasadniczym wyprzedzałby mistrza.

Po opróżnieniu kolejki sezon dostaje `clean_sheets_counted_at` i dopiero wtedy `previousSeason.cleanSheets`
przestaje być `null` — liczba z połowy kolejki byłaby zaniżona, nie nieznana. Sezon, którego mecze mamy
wszystkie, dostaje znacznik od razu.

**Wyszukiwanie po nazwie ignoruje wielkość liter i znaki diakrytyczne** (2026-10-05). `players` i `teams`
mają generowaną kolumnę `search_name` (`translate(lower(name), …)` w `V3`), a `SearchText.fold` składa
wejście **tą samą tabelą znaków** — test czyta migrację i porównuje. Dokładając literę, dopisz ją w obu
miejscach naraz, inaczej każde nazwisko z nią przestanie się wyszukiwać.

---

## 11. OTWARTE DECYZJE (dopytaj usera przed implementacją)

- **Shared-prediction**: przyjęto, że typ jest jeden i wspólny dla wszystkich grup.
  Jeśli user chce typy niezależne per grupa — wraca `groupId` na `UserPrediction`
  i temat farmingu do osobnego rozwiązania.
- **Liga z 0 zdarzeń w danym dniu** — wyszarzyć czy ukryć? Backend już nie zwraca takiej rozgrywki
  (`/api/competitions/counts`, decyzja 2026-07-28), więc zostaje wyłącznie wybór graficzny.

Pytanie „**rynek rozstrzygnięty** — pokazywać punkty i faktycznego zwycięzcę jak przy meczach?"
**zamknął kod**: `SeasonMarketView` niesie `status = RESOLVED`, `result`, `outcome` i `points`.

### Rozstrzygnięte 2026-08-22 — nie podważaj

- **Zakres „Grupy"**: CRUD grup **wszedł i jest kompletny** — tworzenie, edycja, wejście po kodzie,
  przekazanie własności, usunięcie członka, wyjście i rotacja kodu. Pytanie zamknięte
  przez kod, nie przez decyzję. Rozwiązania grupy **już nie ma** (2026-09-28, niżej).
- **Model rang** — drabinka z tego dnia zostaje (`UNRANKED`, Brąz/Srebro/Złoto/Platyna/Diament po
  5 dywizji, `MASTER` — **27 progów**), a z reszty zostały dwie rzeczy: rangę napędza **okno ostatnich
  50 rozliczonych typów**, więc **można spaść**, i **historia zapisuje wyłącznie zmiany progu**.
  Rating jako suma punktów z okna i progi z krzywej **zniknęły** — model z paskiem jest w
  „Rozstrzygnięte 2026-09-29” niżej.

### Rozstrzygnięte 2026-08-29 (decyzja usera) — nie podważaj

Siedemnaście pytań odpowiedzianych jednym przebiegiem. **Cztery rzeczy wypadły z MVP** i to nie jest
odłożenie „na potem bez terminu", tylko świadome cięcie zakresu:

- **Odznaki i osiągnięcia (`O-3`) wypadają.** Były wielkości osobnego etapu (`D-7`: **własny moduł**
  karmiony zdarzeniami), a nic od nich nie zależy. Razem z nimi odpada `Achievement.rewardPoints`
  — bez listy osiągnięć nie ma czego nagradzać, a waluty w projekcie nie ma.
- **Różne rulesety per grupa nie wchodzą.** Cofnięte 2026-08-30, a 2026-09-28 (decyzja usera)
  usunięte na dobre — punktacja jest jedna dla wszystkich i zmienia ją tylko migracja (§5).
- **Awatar to zestaw gotowych**, nie upload. `users.avatar_url` już istnieje, więc upload będzie
  kiedyś **dodatkiem, nie migracją** — a wciągałby moderację obrazków, której nie ma nigdzie indziej.
- **Zgłaszanie i wyciszanie graczy wypada.** Nie ma czatu ani żadnej treści od innych graczy poza
  nickiem i awatarem, więc nie ma czego moderować ani kto by to robił.

Reguły, które z pozostałych odpowiedzi zostają:

- ~~**Eksport RODO to synchroniczny JSON**~~ — **nieaktualne od 2026-09-24/28**: eksport idzie mailem
  jako link (§7f). Dawny zapis: z chronionego endpointu — bez pliku na dysku, bez linku
  z terminem ważności. Dane jednego gracza to kilkadziesiąt kilobajtów. Z makiety **znika obietnica
  „wiadomości"**, bo wiadomości w produkcie nie istnieją.
- **Zaproszenie do grupy to krótki kod z rotacją**, nie UUID grupy. To jednocześnie jedyna
  odpowiedź na „wyrzucony wraca tym samym linkiem": usunięcie członka może unieważnić kod. Listy
  wykluczonych **nie budujemy**.
- **Przejęcie urządzenia zostaje** — `PUT /api/me/devices` dalej przepina token na wołającego, bo
  po tym, jak token przestał wychodzić query stringiem, atak wymaga wycieku, którego nie ma gdzie
  podejrzeć, a wspólny telefon jest realny. Przepięcie **zostawia log**.
- **Rozgrywka grupowa dostaje węższy zestaw rynków.** Jeśli tabela ma etykiety grup, oferujemy
  tylko 4 rynki zawodnicze. „Spadkowicz" w fazie grupowej nic nie znaczy. ⚠️ Część o pucharze
  (**„tak samo jak puchar bez tabeli"**) **jest nieaktualna** — patrz „Rozstrzygnięte 2026-09-03".
- **Filtr `RESOLVED` pokazuje wyłącznie moje typy**, symetrycznie do `PLACED`. To zakładka „Typy";
  filtr z cudzymi meczami czyta się jak błąd.
- **Porównanie graczy na sumie punktów tylko wśród współczłonków moich grup** — ta sama reguła
  widoczności, która obowiązuje na poziomie meczu.
- **Zasady punktacji oddaje `GET /api/scoring-rules`** czytane z rulesetu, nie tekst w aplikacji —
  zostaje prawdziwe, gdy punktacja się zmieni.
- **Język to kolumna w `users`**, używana **wyłącznie do maili z kodem logowania**. To jedyny tekst,
  jaki serwer wysyła do człowieka; bez niej zawsze poszedłby po angielsku.
- **„Zgłoś błąd" to link**, nie endpoint — endpoint znaczy tabelę, spam i kogoś, kto to czyta.
- **Chaos w mocku za flagą `MOCK_CHAOS`, domyślnie wyłączony.** Demo zostaje spokojne, a ścieżki
  VOID (§5) i strażnik „gol tylko gdy suma wzrosła" (§7c) dają się włączyć jednym przełącznikiem.
- **`CurrentUserPort` zostaje kopiowany w każdym module** (`O-9`). To nie zaniedbanie: §2a.3 mówi,
  że port definiuje **moduł wołający**, właśnie po to, żeby dało się go wydzielić bez ruszania
  cudzego kodu. Sześć kopii sześciolinijkowego interfejsu to cena tej własności, a `shared` ma być
  bez logiki (§2). **Nie konsoliduj go.**

### Rozstrzygnięte 2026-08-30 (decyzja usera) — nie podważaj

Dwie pozycje wycięte 2026-08-29 **wracają do zakresu**: własna punktacja grupy i odznaki.
Pozostałe dwie (upload awatara, zgłaszanie graczy) zostają poza MVP.

⚠️ **Własna punktacja grupy została usunięta 2026-09-28** (decyzja usera, §5) — endpointy
`/api/groups/{id}/scoring-rules`, `groups.ruleset_id` i punkty per grupa zniknęły całkowicie.
Zostaje z tego akapitu tylko to, że `/api/scoring-rules` jest publiczne i nie zależy od tego, kto pyta.

**Odznaki nic nie dają i to jest ich definicja.** `Achievement.rewardPoints` z pierwotnego modelu
nie wraca — waluty w projekcie nie ma, a odznaka przyznająca punkty przestałaby być wyróżnieniem
i stałaby się drugą, równoległą punktacją do zbalansowania. Odznaka jest **progiem na jednym
liczniku** (`AchievementMetric`: rozliczone typy, dokładne wyniki, trafione rynki sezonowe, punkty),
dzięki czemu postęp zawsze da się policzyć i pokazać paskiem, a lista nie potrzebuje żadnej logiki
poza porównaniem.

Cztery rzeczy, które o nim trzeba wiedzieć:

- **Karmi go jedno zdarzenie.** `UserPointsRecalculatedEvent` leci po każdym rozliczeniu, więc moduł
  budzi się dokładnie wtedy, gdy liczniki mogły się zmienić — i **dociąga bieżący stan portem**,
  zamiast wierzyć treści zdarzenia. Stąd bierze się odporność na duplikat i zmienioną kolejność.
- **Odznak związanych z grupami i rangą świadomie nie ma.** Nie istnieje zdarzenie „dołączyłem do
  grupy" ani „awansowałem", więc taka odznaka odpalałaby się dopiero przy najbliższym rozliczeniu —
  wyglądałaby na zepsutą. Wejdą wtedy, gdy wejdą zdarzenia; nie wcześniej.
- **Zapis to `INSERT … ON CONFLICT DO NOTHING`**, nie „sprawdź i wstaw". Listener jest `@Async`,
  więc dwie dostawy tego samego zdarzenia potrafią się minąć między odczytem a zapisem; jedna
  instrukcja zamyka to bez łapania wyjątku (ta sama zasada co w §13 o wartowniku kolejności).
  Wiersze **czytamy projekcją** (`UnlockedBadge`), więc encja jest tylko deklaracją tabeli.
- **Zdobytej odznaki nie odbieramy.** `unlocked_at` zostaje, nawet gdy licznik później spadnie —
  inaczej korekta VAR potrafiłaby zabrać komuś odznakę sprzed roku.

~~**Push przy zdobyciu odznaki**~~ — **usunięty 2026-10-05** (decyzja aplikacji 71): odznaki się nadaje,
ale nie ogłasza, a moduł nie zależy już od `notifications`.

### Rozstrzygnięte 2026-09-03 (decyzja usera) — nie podważaj

**Puchar wyłania zwycięzcę finałem, nie tabelą; spadkowicza nie dostaje, bo nikogo nie degraduje.**
Aplikacja **nie może** mapować drugiego miejsca na `WORST_RELEGATED`: w pucharze ten rynek nie
przychodzi, a gdyby przyszedł, rozstrzygnąłby się jako ostatnia drużyna tabeli.
⚠️ Liczba rynków w tym akapicie (5) **jest nieaktualna** i sam rynek drugiego miejsca też —
patrz „Rozstrzygnięte 2026-09-05" niżej.

Trzy rzeczy trzymają to razem:

- **Zwycięzca finału to flaga dostawcy (`fixtures.winner_side`), nie bramki.** Finał częściej niż
  jakikolwiek inny mecz kończy się remisem i karnymi, a `goals`/`fulltime` pokazują wtedy 1:1.
  Finałem jest mecz, którego runda zawiera słowo **`Final`** — dokładnie to słowo, więc `Semi-finals`
  i `Quarter-finals` (u dostawcy zawsze w liczbie mnogiej) nie łapią się przypadkiem. Gdy finał jest,
  ale nie mówi, kto wygrał, rynek **zostaje nierozstrzygnięty i leci WARN** — nie schodzimy po cichu
  na szczyt tabeli, bo dla Ligi Mistrzów byłby to zwycięzca fazy ligowej, czyli zły zespół.
- **Kształt sezonu liczy RÓŻNE etykiety grup, nie ich brak.** Dostawca podpisuje grupą **każdą**
  tabelę, łącznie ze zwykłą ligą (`"group": "Premier League"` — i tak samo robi nasz mock), więc
  warunek „tabela bez etykiet" nie był spełniony **nigdzie**: `singleTable` było fałszywe dla
  wszystkiego, a `COMPETITION_WINNER` i `WORST_RELEGATED` nie trafiały do żadnej rozgrywki.
  Testy tego nie widziały, bo seed zerował `group_label` SQL-em zamiast przejść ścieżką syncu
  (`StandingShapeIntegrationTest` pilnuje dziś jednego i drugiego).
- **Przed pierwszą kolejką tabeli NIE MA**, a to jest dokładnie okno, w którym typuje się rynki
  sezonowe (deadline = pierwszy gwizdek). Dlatego dopóki nie ma wierszy, kształt bierzemy z typu
  rozgrywki u dostawcy (`leagues.type`), a `standings` tylko go koryguje, gdy już są.
  Rozgrywki z `knockout-league-ids` (LM/LE/LK) spadkowicza nie dostają w ogóle, także przed tabelą
  (2026-09-29) — inaczej rynek znikał z pierwszą tabelą fazy ligowej i typ zostawał nierozliczony.

**Rozkład typów sezonowych wchodzi do `R2`, nie do osobnego endpointu**, i jest `null` dopóki rynek
jest `OPEN` — przed deadlinem pasek popularności to pomoc w kopiowaniu cudzego typu (ta sama reguła
co przy meczach, §11 „cudze typy po locku"). `myPick`/`result` niosą też `imageUrl`, bo picker jest
ucięty do 50 wierszy i typ sprzed miesiąca nie ma jak się w nim odnaleźć.

### Rozstrzygnięte 2026-09-05 (decyzja usera) — nie podważaj

⚠️ **Akapit niżej o ofercie „liga 7" i o drugim miejscu w lidze jest NIEAKTUALNY** — zawężone
2026-09-06 (decyzja usera), patrz niżej. `RUNNER_UP` zostaje, ale wyłącznie tam, gdzie decyduje finał.

**Drugie miejsce wchodzi jako `RUNNER_UP` — siódmy rynek sezonowy.** To cofa cięcie z 2026-09-03,
i cofa je czysto, bo rynek nazywa się **drugim miejscem, nie przegranym finalistą**. Poprzedni
zarzut brzmiał „nie ma jak się rozstrzygać poza finałem" i właśnie dlatego upada: `RUNNER_UP`
rozstrzyga się **wszędzie tam, gdzie rozstrzyga się zwycięzca** — w pucharze to przegrany finalista
(`Fixture.loserTeamApiId()`, ta sama flaga dostawcy co przy zwycięzcy, więc karne liczą się
poprawnie), w lidze drugi wiersz tabeli. Oferta: **liga 7, puchar 6, faza grupowa 4** — rynek idzie
dokładnie tam, gdzie `COMPETITION_WINNER`, bo drugie miejsce w grupie nie jest drugim miejscem
w niczym.

**Rozkład typów zawsze pokazuje zwycięzcę i mój własny typ**, nawet gdy wypadły z pierwszej trójki.
Bez tego karta po rozstrzygnięciu potrafiła nie pokazać, kto wygrał (jeśli mało kto go obstawił),
a stopka tej samej karty pokazywała typ gracza, którego pasek nad nią przemilczał — dwa miejsca
na jednym ekranie przeczyły sobie. Zwycięzca bez ani jednego typu wchodzi z `count = 0`: **zero to
zmierzona wartość, nie powód, żeby pominąć wiersz** (ta sama zasada co przy `clean_sheets`, §6).
Stąd `winner` i `me` na `SeasonMarketOption` — pozycję na liście wybiera klient, my mówimy fakty.
Lista to trójka plus mój typ plus **każdy** zwycięzca spoza trójki (od 2026-09-28 może ich być kilku,
§5), a `totalCount` dalej pozwala policzyć „Inne".

**Punkty w trakcie meczu liczy serwer (`MatchRankingRow.livePoints`) — ale tylko z zakładu na wynik.**
Klient nie ma ich składać z `ScoringRulesView`, bo regulamin miałby wtedy dwie implementacje i
rozjechałby się przy pierwszej zmianie stawek. Ograniczenie jest z danych, nie z lenistwa:
w trakcie meczu sync pobiera **sam wynik**, a `fixture_events` ze strzelcami dociągamy przy
`FINISHED` (§7c). Strzelec, asysta i kartki dają więc zero — i to zero jest **uczciwe**, bo „pudło"
i „jeszcze nie wiadomo" i tak punktują tak samo. Czego **nie wolno** zrobić: policzyć kartek
z pustych `fixture_events`, bo `CardsBucket.fromTotalCards(0)` to `NONE` i każdy, kto obstawił brak
kartek, dostałby punkt w 5. minucie, a stracił go po gwizdku.
`points` zostaje liczbą po rozliczeniu i **nie zmienia znaczenia**; `livePoints` jest `null`, gdy
mecz jest rozliczony, więc zawsze dokładnie jedna z nich jest prawdziwa.

**Regułę dokładnego wyniku trzyma `predictions.ExactScoreRule` i woła ją także `scoring`.**
Kierunek zależności na to pozwala (`scoring` → `predictions`), więc nie ma dwóch kopii tego samego
zdania o `EXACT_HIT`/`WINNER_HIT`. **Nie kopiuj jej z powrotem do `scoring`** i nie przenoś do
`shared` — tam nie ma logiki domenowej (§2).

**Licznik prób kodu jest w Redisie, osobny od tego w bazie, i istnieje dla KAŻDEGO adresu.**
`email_login_codes.attempts` dalej **egzekwuje** limit (§7a, `REQUIRES_NEW`); redisowy tylko
**raportuje** `attemptsLeft` w `ProblemDetail`. Dlaczego osobny: gdyby liczba szła z wiersza kodu,
adres, dla którego kodu świadomie nie wysłaliśmy (zajęty adres przy zmianie e-maila) nie miałby
czego pokazać — a sama obecność pola zdradzałaby, że adres jest wolny. Redisowy licznik odlicza
tak samo w obu przypadkach. Dlatego też reguła „zajęty adres nie dostaje kodu" **przeniosła się
do `EmailCodeService`**: musi stać w tym samym miejscu co odświeżenie licznika, inaczej wcześniejszy
`return` w `AccountUpdateService` znów rozjechałby oba przypadki.

⚠️ **`Retry-After` przy 429 idzie NAGŁÓWKIEM, nie polem w ciele.** `ProblemDetail.setProperty`
spłaszcza się do JSON-a tylko wtedy, gdy mapper ma miksin Springa; `AuthRateLimitFilter` serializuje
własnym `ObjectMapper`em **poza** łańcuchem `@RestControllerAdvice`, więc pole albo znikało, albo
lądowało zagnieżdżone pod `properties`. Rozszerzenia `ProblemDetail` dokładaj wyłącznie tam, gdzie
odpowiedź idzie przez konwerter Springa (`AuthExceptionHandler`, `GlobalExceptionHandler`).

**`CompetitionInfo.hasTable`/`hasKnockout` liczą się z danych, nie z `leagues.type`.** Dostawca
nazywa Ligę Mistrzów `Cup`, więc typ nie mówi nic o tym, czy jest tabela albo drabinka.
`hasTable` = są wiersze `standings`, `hasKnockout` = istnieje mecz z rundą pucharową
(`%final%`/`%knockout%`/`%round of%`). Przed losowaniem drabinki `hasKnockout` jest `false` i to
jest poprawna odpowiedź — rund uczymy się z meczów.

**`previousRank` to dzienna migawka pozycji w Redisie**, nie kolumna. Leaderboard jest sorted setem,
czyli stanem bieżącym, więc porównanie wymaga drugiego klucza (`leaderboard:global:previous`),
kopiowanego cronem `app.leaderboard.snapshot-cron`. Migawka **nie może** ruszać się razem z wynikiem
— w tym cała jej wartość. Gracz, którego w niej nie ma, dostaje `null`, a nie `rank`, więc aplikacja
rysuje kreskę zamiast zmyślonego skoku. `forget` przy usunięciu konta czyści **oba** klucze (§7e).

**Login jest nazwą wyświetlaną, nie uchwytem.** Wzorzec `[a-zA-Z0-9_]{3,20}` odrzucał „Paweł",
„Michał" i „Anna-Maria" na pierwszym ekranie po rejestracji, czyli przy wpisaniu własnego imienia.
Dopuszczamy litery **dowolnego alfabetu**, cyfry, spację, myślnik, kropkę i podkreślenie, 3–20
znaków, bez spacji na brzegach. Osobnego `displayName` **nie ma i nie potrzeba**: nick nie jest
identyfikatorem nigdzie — zaproszenia idą kodem (2026-08-02), a wyszukiwanie graczy po nicku nie
istnieje. Rozróżnialność błędów była już w kodzie i zostaje: **400** to złe znaki (z listą `errors`
w `ProblemDetail`), **409** to nick zajęty.
**Zajętość nicku nie zależy od wielkości liter** (decyzja produktowa z 2026-09-24): `Paweł` i `PAWEŁ`
to ten sam nick, bo w rankingu wyglądałyby jak podszywanie się. Unikat w bazie to indeks na
`lower(login)`, a `existsByLogin` porównuje `lower` po obu stronach. Zapis, który zmienia **tylko
wielkość liter własnego** nicku, przechodzi — inaczej gracz zderzałby się sam ze sobą.
**Nick zmienia się najwyżej raz na 30 dni** (`app.account.login-change-interval`, decyzja produktowa
2026-09-24). Pierwszy własny nick, który zastępuje wygenerowany, **zegara nie uruchamia** — inaczej
gracz po onboardingu nie mógłby poprawić literówki przez miesiąc (u nich to jeszcze otwarte pytanie K39;
odwrócenie to jedna linia w `User.changeLogin`). Odmowa to 409 z `reason: LOGIN_CHANGE_TOO_SOON`
i `changeableFrom`, a `AccountView.loginChangeableFrom` mówi to z góry, żeby przycisk był wyłączony.
⚠️ Nick **generowany** przy zakładaniu konta musi przechodzić przez ten sam wzorzec — patrz
2026-09-06 niżej.

### Rozstrzygnięte 2026-09-06 (decyzja usera) — nie podważaj

**`RUNNER_UP` znika ze zwykłej ligi.** Rynek pyta o **przegranego finalistę**, a liga finału nie gra —
„wicemistrz" to tylko drugi wiersz tabeli i jako pytanie brzmi jak nagroda pocieszenia. Oferowany
jest wyłącznie tam, gdzie `decidedByFinal`: w pucharze i w LM/LE/LK. Oferta po zmianie: **liga 6,
puchar 6, faza grupowa 4, rozgrywka z fazą ligową 8.**
⚠️ To zamyka też pułapkę w rozliczaniu: `seasonRunnerUp` schodził przy braku finału na `table.get(1)`,
czyli **drugi wiersz fazy ligowej Ligi Mistrzów** — zły zespół, dokładnie ten sam błąd, przed którym
broni akapit z 2026-09-03 przy zwycięzcy. Dziś rozgrywka rozstrzygana finałem **nie ma fallbacku na
tabelę** dla żadnego z tych dwóch rynków: brak finału to `null` i WARN, nie zmyślony wynik.

**Puchar europejski gra dwie rozgrywki w jednym sezonie i dostaje dwa komplety rynków.**
`LEAGUE_PHASE_WINNER` i `LEAGUE_PHASE_LAST` (pierwszy i ostatni wiersz tabeli fazy ligowej) wchodzą
obok istniejących. Oferowane są dokładnie tam, gdzie sezon ma **tabelę i finał naraz**
(`SeasonInfo.leaguePhase()`), czyli w LM/LE/LK — w lidze krajowej byłyby duplikatem
`COMPETITION_WINNER`, w pucharze bez tabeli nie miałyby się z czego rozstrzygnąć. Rozliczają się
pierwszym i ostatnim wierszem tabeli, więc nie potrzebują ani jednej nowej danej.

**Deadline zszedł z rozgrywki na pojedynczy rynek** i to jest cała treść zmiany, nie kosmetyka
kontraktu. Do tej pory wszystko zamykało się startem sezonu, więc w sierpniu pytaliśmy o finalistę
Ligi Mistrzów, zanim ktokolwiek wiedział, kto wyjdzie z fazy ligowej, a przez kolejne pół roku nie
mieliśmy o co zapytać w rozgrywce, która właśnie trwała. Wiersz rozgrywki niesie **najbliższy otwarty**
termin, a `null` terminu znaczy **otwarty**, nie zamknięty.
⚠️ **W rozgrywce z fazą ligową (LM/LE/LK) terminy liczą się od rund, nie od startu sezonu** (decyzja
aplikacji 87, K51/K58/K76, wdrożone 2026-09-28). Sezon u dostawcy zaczyna się eliminacjami w lipcu, więc
dawne „startem sezonu" zamykało rynki, zanim ktokolwiek wiedział, kto zagra w fazie ligowej:
- rynki fazy ligowej i zawodnicze zamykają się **pierwszym gwizdkiem rundy „League Stage”**
  (`SeasonInfo.leaguePhaseStartsAt`, `null` do losowania fazy ligowej);
- dwa rynki finału są **`UPCOMING`**, dopóki nie skończą się baraże fazy pucharowej (`playOffsOver`),
  potem `OPEN` do **pierwszego gwizdka 1/8** (`bracketStartsAt`). Rynek `UPCOMING` nie przyjmuje typu
  (409) i nie wlicza się do `betsTotal`, więc licznik czyta „x/6" do baraży i „x/8" po nich;
- baraż fazy pucharowej odróżniamy od barażu eliminacji **tylko datą**: oba dostawca nazywa „Play-offs”,
  więc liczy się wyłącznie baraż **po** pierwszym meczu fazy ligowej (`LeaguePhaseSchedule`).
Poza fazą ligową wszystko zostaje po staremu: rynki zamykają się startem sezonu.
⚠️ Nazwy rund („League Stage - 1”, „Knockout Round Play-offs”, „Round of 16”) to odczytanie dokumentacji
dostawcy, nie zweryfikowany fakt — sprawdź przy pierwszym prawdziwym sezonie europejskim. Pusha
o otwarciu rynku (decyzja aplikacji 74) **nie ma i nie będzie** — decyzja usera 2026-09-28.
**Start sezonu to pierwszy gwizdek, nie północ** (poprawione 2026-09-24): termin to najwcześniejszy mecz
sezonu, **o ile wypada w dniu startu z `/leagues`**; w przeciwnym razie północ tego dnia. Warunek dnia
jest celowy: mecz z innego dnia znaczy, że sync zaczął się w trakcie sezonu albo pierwszego meczu jeszcze
nie mamy, i wtedy „najstarszy znany mecz" otworzyłby rynki sezonu, który już trwa.

**`betsTotal` liczy każdy rynek, który się otworzył — otwarty, zamknięty i rozstrzygnięty** (decyzja
aplikacji 87, przyjęta 2026-10-05; zastępuje „tylko to, co gracz może jeszcze zrobić”). Rynek zamknięty bez
typu zostaje w liczniku, bo wiersz ma czytać „0/6 — Brak typów, czas minął”; poza licznikiem jest wyłącznie
rynek `UPCOMING`, do otwarcia. Wiersz niesie też `deadlineUnknown` (otwarte, ale bez znanego terminu — K83)
oraz `resolved`, `hits` i `points` po rozliczeniu.

**`decidedByFinal` bierze się z konfiguracji, bo dostawca tego nie mówi.**
`app.football.knockout-league-ids` (domyślnie `2,3,848`) plus typ `Cup` od dostawcy. To jedyny
sposób, żeby w sierpniu odróżnić Ligę Mistrzów od Ekstraklasy: `hasKnockout` jest wtedy jeszcze
`false` (rund uczymy się z meczów). Bez tego front nie umie napisać
treści pytania o drugie miejsce — raz to wicemistrz, raz przegrany finalista.
**Zmieniając listę, pamiętaj, że steruje ona trzema rzeczami naraz**: ofertą rynków fazy ligowej,
terminem rynków pucharowych i pasmami tabeli.
⚠️ **Prawdziwy dostawca nazywa LM, LE i LK `Cup`, nie `League`** (sprawdzone na `/leagues` 2026-09-29;
wcześniejsze zapisy tutaj zakładały `League` z dokumentacji). Dlatego lista **wygrywa z typem**
(`CompetitionFormat`): rozgrywka z listy nigdy nie jest „zwykłym pucharem”, więc ma rynki fazy ligowej,
terminy od rund i drabinkę bez kolejek fazy ligowej. Z tego samego powodu **sezon rozstrzygany finałem
kończy się dopiero rozegranym finałem**, a nie datą końca z `/leagues`: dostawca podaje jako koniec
ostatni znany mecz (dla LM 2026/27 to 27.01.2027, koniec fazy ligowej), więc do losowania fazy pucharowej
rynki zawodnicze rozstrzygnęłyby się w styczniu, a grupy zamroziłyby sezon. Finał nierozpoznany po nazwie
rundy zostawia sezon otwarty — to celowy fail-closed, jak brak zwycięzcy finału wyżej.

**Pasma tabeli fazy ligowej liczą się na odczycie, tylko dla tych rozgrywek.** `KNOCKOUT_DIRECT`,
`KNOCKOUT_PLAYOFF` i `ELIMINATED` powstają w `FootballApiImpl.standings` z opisu dostawcy; encja
`Standing` trzyma dalej mapowanie krajowe. Powód jest konkretny: w tabeli krajowej opis
„Promotion - Champions League" znaczy **awans do** LM, a w tabeli LM „(Knockout Stage)" znaczy
**etap w niej samej** — to samo zdanie, dwa różne znaczenia, więc rozstrzyga je rozgrywka, nie
tekst. Nierozpoznane brzmienie schodzi na `ELIMINATED`, nie na losowe pasmo krajowe.

**Jeden klub nie może być naraz zwycięzcą i drugim miejscem.** Reguła stoi na serwerze
(`SeasonPredictionCommandService`), bo typ wewnętrznie sprzeczny nie jest sprawą wyglądu.
Grupy są dwie: `{COMPETITION_WINNER, RUNNER_UP, WORST_RELEGATED}` i
`{LEAGUE_PHASE_WINNER, LEAGUE_PHASE_LAST}`. **Między grupami wolno** — wygranie fazy ligowej
i całych rozgrywek to jeden zwyczajny sezon jednego klubu.

**Nick generowany z maila przechodzi przez wzorzec, którym potem sami go walidujemy.** Ucinaliśmy
go na 40 znakach, a `PUT /api/me/account/login` przyjmuje 20 — konto dostawało nazwę, której własny
endpoint nie chciał przyjąć z powrotem, więc ekran zmiany nicku wywalał 400 na wartości, której
gracz nigdy nie wybrał. Pilnuje tego test czytający wzorzec **z adnotacji na `ChangeLoginRequest`**,
nie z kopii.

**`AccountView.loginGenerated` mówi, czy onboarding jest niedokończony.** `TokenResponse.newUser`
jest prawdziwy dokładnie raz, więc zamknięcie aplikacji na ekranie nazwy zostawiało gracza
z `jokielpatryk` na zawsze. Flaga siedzi w bazie (`users.login_generated`), więc przeżywa
reinstalację i drugie urządzenie; gaśnie przy pierwszym własnym zapisie nicku.

**Kontrakt opisuje też te odpowiedzi, których nie widać w kodzie kontrolera.** `attemptsLeft`
i `codeExpired` są zadeklarowanymi członami `ProblemDetail`, `429` dopisuje się **z tej samej listy
prefiksów, którą czyta `AuthRateLimitFilter`** (`config/RateLimitedPaths` — jedno źródło, tak samo
jak przy `EdgeCacheAdvice`, §6), a `502` przy `/api/auth/social` stoi adnotacją przy operacji.
Generator klienta widzi tylko dokument: czego tam nie ma, tego dla frontu nie ma.

**Limit wysyłek kodu jest na adres, nie tylko na IP.** Dotąd hamował wyłącznie limit 20/min per IP,
więc jednym adresem dało się zasypać czyjąś skrzynkę, rozkładając wysyłki w czasie.
`EmailCodeSendBudget` (Redis, `app.auth.code-sends`, domyślnie 5/godzinę) liczy **per adres,
niezależnie od tego, czy konto istnieje** — inaczej sam limit zdradzałby istnienie konta.
Sprawdzany jest **przed** `budget.refill`, bo odwrotna kolejność dawałaby darmowy reset licznika prób.
Do tego **najwyżej jeden kod na minutę na adres** (`app.auth.code-sends.spacing`, decyzja produktowa
2026-09-24) — ten sam skrypt Lua, drugi klucz, więc sprawdzenie i zapis są atomowe; odmowa to 429
z `Retry-After`, a aplikacja odlicza tę samą minutę. W testach integracyjnych odstęp jest wyłączony
(`@IntegrationTest`), bo wiele z nich prosi o kod dwa razy pod rząd; pilnuje go osobny
`CodeSpacingIntegrationTest` z własnym kontekstem.

**Kod wygasły odróżnia się od błędnego wszędzie, a nie tylko przy logowaniu** (decyzja usera).
`codeExpired` w `ProblemDetail` mówi, czy prosić o nowy kod, czy poprawić cyfry. Żeby to nie
otworzyło enumeracji adresów przy zmianie e-maila, **zajęty adres dostaje wystawiony kod, którego
nie wysyłamy** — wiersz istnieje, więc wygasa i odpowiada dokładnie tak samo jak adres wolny.
Reguła „zajęty adres nie dostaje maila" zostaje; przesunął się tylko `return` za `replacePendingCode`.
**Nie skracaj tego z powrotem do wcześniejszego wyjścia** — wtedy `codeExpired` znów zaczyna
rozróżniać adresy.

**`ActualScore` niesie karne, ale rozliczenie ich nie widzi.** Zakłady dalej idą z wyniku 90 minut
(§5); `penaltyHome`/`penaltyAway` są po to, żeby karta po dwumeczu nie pokazała 1:1 bez słowa
o tym, kto awansował.

**Czego nie robimy:** „sytuacji bramkowych" (`big chances`) nie ma u dostawcy i nie da się ich
policzyć ze zdarzeń — wiersz zostaje wycięty z projektu (§10, decyzja 2026-07-28).
⚠️ Akapit o drabince, który tu stał („zostaje poza zakresem"), jest **nieaktualny** — wróciła
z makietą tego samego dnia, patrz niżej.

**Drabinka fazy pucharowej weszła** (`GET /api/competitions/{id}/bracket`, makieta „Faza pucharowa").
Cofa to moją własną ocenę sprzed kilku godzin, że krawędzi nie da się zbudować: makieta nie potrzebuje
pozycji z losowania, tylko linii „te dwa mecze prowadzą do tamtego", a to **wynika z drużyn**. Mecz
rundy N+1 zna swoje dwie drużyny, a każda z nich grała dokładnie jedną parę w rundzie N — stąd
`feeders`. Cztery rzeczy, które trzymają to przy zdrowiu:

- **Krawędzie są zawsze wsteczne, i to nie jest ograniczenie implementacji.** Puchar krajowy losuje
  pary **przed każdą rundą**, więc drzewo nie istnieje z góry; runda nierozlosowana po prostu nie ma
  jeszcze meczów, więc jej nie ma w odpowiedzi. Nie próbuj zgadywać przyszłych par z rozstawienia.
- **Sumę dwumeczu liczy serwer, nie klient** (decyzja usera). Nie dlatego, że dodawanie jest trudne,
  tylko dlatego, że suma nie rozstrzyga awansu: 1:1 i 1:1 to 2:2, a przechodzi ktoś po karnych.
  Klient dostaje oba mecze **i** sumę **i** `winnerTeamApiId`. To ta sama zasada co przy `livePoints`
  (2026-09-05): reguła gry ma jedną implementację. **Drugi mecz jest grany na odwrót**, więc gole
  rewanżu wchodzą do sumy odwrócone — klient dodający kolumny dostałby wynik na opak.
  Zasada bramek na wyjeździe **nie jest stosowana** (zniesiona w 2021).
- **Rundę nazywa `KnockoutRound`, nie napis.** §12 zakazuje polskiego w kodzie, a chipy na makiecie
  są po polsku, więc backend oddaje **kod**, a klient renderuje swój string. `order` liczy się
  **chronologicznie**, nie z nazwy: puchar krajowy gra „1st Round" i „2nd Round", których żaden enum
  nie obejmie (dostają `OTHER` + surowy `label`). Runda grana w tabeli („League Stage", „Group A",
  „Regular Season") **nie jest rundą pucharową w ogóle** — inaczej drabinka Ligi Mistrzów zaczynałaby
  się od ośmiu kolejek fazy ligowej.
- **Cała runda wchodzi tylko wtedy, gdy rozgrywka ją gra.** W pucharze (`type = Cup`) drabinką jest
  wszystko; w rozgrywce z tabelą — wyłącznie rundy, które umiemy nazwać. To ten sam podział co przy
  rynkach sezonowych i pilnuje go ten sam `decidedByFinal`.

**Bez dziennego syncu całego sezonu drabinka byłaby pusta i to jest właściwa część tej zmiany.**
Okno syncu to **−1/+7 dni**, więc w styczniu nie mielibyśmy majowego finału, a marcowej rundy nie
byłoby, dopóki się nie zbliży. `SeasonScheduleSyncService` woła **ten sam endpoint dostawcy bez
zakresu dat**, czyli cały sezon w jednym żądaniu: **1 zapytanie na rozgrywkę na dobę** ze stu.
Pisze przez `FixtureSyncWriter.upsertSchedule`, który jest celowo wąski:

- **pomija mecze już ogłoszone jako zakończone** — inaczej codzienny przelot dotykałby ścieżki
  rozliczania i, przy okazji, kosztowałby zapytanie o `fixture_events` na każdy taki mecz
  (`applyWindow` dociąga je dla każdego FINISHED, którego jeszcze nie ogłosił — pełny sezon tą drogą
  przepaliłby dzienną pulę w kilka minut);
- **nie publikuje `FixtureScoreChangedEvent`** — przelot po meczu sprzed miesiąca nie jest golem
  na żywo (§7c);
- **publikuje `FixtureRescheduledEvent`**, bo to on jako pierwszy widzi przesunięcie meczu odległego
  o miesiące, a `user_predictions.kickoff_at` musi za tym nadążyć (§6).

### Rozstrzygnięte 2026-09-07 — nie podważaj

**Karta grupy dostaje trzy pola, bo bez nich lista grup nie ma czym się narysować.** `GroupInfo`
niesie odtąd `memberCount`, `memberPreview` (najwyżej trzech członków) i `myRank`. Dociąganie tego
osobno znaczyło `GET /api/groups/{id}` **i** `GET /api/leaderboard?groupId=` na każdą kartę, czyli
jedenaście żądań na ekran z pięcioma grupami. Podgląd idzie **po dacie dołączenia, potem po id**,
więc awatary nie tańczą między odświeżeniami, a założyciel jest pierwszy; `memberCount` mówi o całej
grupie, nie o podglądzie.

**`myRank` nie mógł wejść drogą, którą podpowiada odruch.** Pozycja w grupie liczy się z punktów,
a te są w `leaderboard` — który **już zależy od `groups`** (musi wiedzieć, kto jest członkiem).
Sięgnięcie z `groups` po `LeaderboardApi` domknęłoby cykl i zapaliło `ModularityTests`; wzięcie
punktów przez `UsersApi` łamie §2 („oddaje wyłącznie dane do wyświetlenia, **nigdy punktów**").
Dlatego strzałka jest odwrócona tak samo jak przy `PersonalDataContributor` (§7f): `groups` publikuje
interfejs `GroupRankProvider`, a implementuje go `leaderboard`. **Interfejs zostaje w `groups`, nie
idzie do `shared`** — tam przenieśliśmy kontrybutor RODO dlatego, że kosztował implementujących
zależność od `users`; tutaj jedyny implementujący i tak zależy od `groups`, więc przeniesienie nic by
nie kupiło. Wstrzykiwany jest jako `Optional`, więc `groups` działa dalej, gdy rankingi wyjadą na
własny serwis — karta pokaże wtedy kreskę zamiast pozycji.

⚠️ **Odwrócenie zależności typów nie wystarczyło — cykl przeniósł się na beany.**
`ModularityTests` patrzy na referencje typów i był zielony, a kontekst i tak nie wstawał:
`GroupsApiImpl` → `GroupRankAdapter` → `LeaderboardQueryService` → `GroupsMembershipAdapter` →
z powrotem `GroupsApiImpl`. Dlatego liczenie pozycji mieszka w osobnym `GroupRanking`, które zna
**wyłącznie** sorted set i katalog graczy — o członkostwie nie wie nic, więc nie ma czym domknąć
pętli. Dokładając dostawcę tą drogą, sprawdź nie tylko granice modułów, ale i to, czego wołany bean
sam potrzebuje; bez Dockera nie zobaczysz tego wcale, bo łapie to dopiero ładowanie kontekstu.

**Pozycja na karcie i w tabeli grupy liczy się tą samą regułą** (od 2026-09-28: miejsce = 1 + liczba
graczy ze ściśle większą liczbą punktów, więc remis dzieli miejsce — „1, 1, 3”). Karta mówiąca
„1. miejsce" i tabela tej samej grupy stawiająca gracza na drugim to błąd, którego nikt nie zgłosi jako
błąd sortowania — będzie wyglądał na zepsute punkty. Nazwa gracza ustala już wyłącznie **kolejność
wierszy** w remisie (`standingOrder`), nie miejsce, więc `GroupRanking` nie czyta profili w ogóle.

**`myRank` jest `null`, dopóki w grupie nikt nie zdobył ani punktu.** Pierwsze miejsce wśród samych
zer to nie pozycja, tylko kolejność alfabetyczna udająca wynik.

**`GroupsApi.isMember` powstał dlatego, że `userGroups` przestało być tanie.** `leaderboard`
sprawdzał członkostwo, pobierając **całą** listę moich grup; dziś ta lista liczy członków, czyta
profile i pyta Redisa o pozycje. Pytanie o jeden `boolean` nie ma prawa tego uruchamiać.

### Rozstrzygnięte i wdrożone 2026-09-28 (decyzja usera) — nie podważaj

- **Punktacji grupy nie ma**, a punktacji nie zmienia nic poza migracją — §5.
- **Przerwana rejestracja kasuje konto twardo** — §7e.
- **Barażowicz nie trafia na rynku spadkowicza**; rynek ma zbiór zwycięzców — §5.
- **Trwające rozgrywki blokują usuwanie członków i usuwanie tych rozgrywek z grupy** (decyzje aplikacji
  39–41, K35/K36): 409 z `reason` `MEMBER_REMOVAL_LOCKED` albo `COMPETITION_IN_PLAY`, a `GroupDetail`
  mówi z góry `leaguesInPlay` i `membersRemovable`. „Trwają” = od pierwszego gwizdka bieżącego sezonu,
  dopóki jest w nim mecz nierozegrany **albo** nie minął dzień końca sezonu (puchar między losowaniami
  nie ma jeszcze kolejnych meczów, a dalej trwa). `groups` nie może zapytać `football` (zależy tylko od
  `shared` i `users`), więc pytanie odwraca **`shared.CompetitionCalendar`**, implementowany przez
  `football` — ta sama sztuczka co `PlayerActivity` (§7e). Wyjście z grupy i przekazanie jej są dozwolone
  zawsze, a `UserDeletedEvent` kasuje członkostwa bez tej blokady.
- ~~**Turniej letni podpisuje się sezonem klubowym**~~ — **odwrócone 2026-10-05** (decyzja aplikacji 85,
  K75): turniej reprezentacji pokazuje swój rok, „2026”. Sezon w jednym roku kalendarzowym ma po prostu rok;
  dwie liczby dostaje tylko sezon przez Nowy Rok.

### Rozstrzygnięte 2026-09-24, druga tura (decyzja usera, potrzeby aplikacji) — zmieniają starsze zapisy

Odpowiedzi na `BACKEND-NEEDS.md` od autora aplikacji. **Każda z nich zastępuje wymieniony niżej starszy zapis
w tym pliku** — dopóki nie jest zaimplementowana, kod działa jeszcze po staremu, a kolejka pracy jest
w `todo.md` §2a. Nie broń starego zapisu tylko dlatego, że wciąż stoi wyżej.

- **Ranking grupy liczy aktywne sezony, a zakończone są zamrożone.** Grupa śledzi sezony, nie id rozgrywek;
  trwającego nie da się usunąć, nowy dodaje właściciel. Zastępuje 2026-09-13 („tabela grupy z punktów
  globalnych"); zostaje z niego tylko to, że punkty liczą się od startu sezonu, nie od dołączenia.
  **Wdrożone 2026-09-28.** Pięć rzeczy, które trzymają to razem:
  - **Sezon typu meczowego to snapshot** (`user_predictions.fixture_season_year`, obok `fixture_league_api_id`):
    sezon meczu nigdy się nie zmienia, więc tak jak liga nie potrzebuje zdarzenia (§6). Sumy per gracz
    i sezon oddaje `PlayerTallyApi` z `predictions` — typy meczowe po `(fixture_league_api_id,
    fixture_season_year)`, rynki sezonowe po `(league_api_id, season_year)`. Ranking grupy nie bierze już
    punktów z Redisa, tylko z tej sumy; globalny i znajomych zostają przy Redisie.
  - **Grupa trzyma wiersz na sezon** (`group_leagues.season_year`, `finished_at`). Dodanie rozgrywek bierze
    ich **bieżący** sezon z `shared.CompetitionCalendar.currentSeason` (implementuje `football`); rozgrywki
    bez bieżącego sezonu to 422. `PUT` z listą rozgrywek zmienia wyłącznie sezony aktywne: zakończonych nie
    ma na liście i nie da się ich usunąć, a następny sezon właściciel dodaje, wysyłając rozgrywki jeszcze raz.
  - **Koniec sezonu zamraża skład**: `GroupSeasons` zapisuje członków do `group_season_members` i ustawia
    `finished_at`, gdy kalendarz mówi `FINISHED`. Robi to job co godzinę (`groups.season-freeze.cron`)
    **i** każda zmiana składu (wejście, wyjście, usunięcie) tuż przed sobą — inaczej ktoś wychodzący w
    godzinie po ostatnim gwizdku znikałby z tabeli końcowej. Punkty w tabeli końcowej liczą się dalej na
    żywo, bo rynki sezonowe rozstrzygają się po finale; zamrożony jest skład, nie liczby.
  - **Kontrakt:** `GET /api/leaderboard?groupId=` to aktywne sezony („Wszystkie aktywne rozgrywki”),
    `&leagueApiId=&season=` jeden sezon, a sezon zakończony wraca z `finished = true` i `previousRank = null`.
    `GroupDetail.seasons` wylicza sezony grupy z etykietą („25/26”) i stanem `UPCOMING`/`IN_PLAY`/`FINISHED`;
    `leagueApiIds` w `GroupDetail` i `GroupInfo` to już tylko aktywne.
  - **`previousRank` w grupie liczy się z tej samej sumy „rozliczone przed migawką”** (`settled_at` przed
    chwilą dziennej migawki, którą `LeaderboardSnapshotJob` zapisuje obok niej w Redisie), więc nie trzeba
    drugiej migawki per grupa i per sezon.
- **Wspólne miejsca 1, 1, 3**, remis rozstrzyga skuteczność, potem nazwa. Zastępuje `standingOrder`
  (punkty, potem login) z 2026-09-07. **Wdrożone 2026-09-28:** miejsca są wspólne w rankingu globalnym,
  grupowym, znajomych, w `previousRank` i w `myRank`, a wiersze wewnątrz remisu idą po skuteczności
  (punkty ÷ maksimum, §5), potem po **stałym id gracza**, nie po nazwie (decyzja aplikacji 37, przyjęta
  2026-10-05 — zmiana nicku nie może przestawiać remisu) — w grupie i u znajomych. Ranking globalny zostaje przy
  kolejności z Redisa; skuteczność niesie w wierszu, ale remisów nią nie przestawia, bo strona po stronie
  nie da się tego zrobić spójnie.
- **Znajomi to zaakceptowana relacja**, nie członkowie wspólnych grup. Zastępuje 2026-07-28 („encji
  friendship NIE budujemy"). **Wdrożone 2026-09-28** (moduł `friends`, §2). Zaprosić można **każdego** —
  z grupy, z rankingu albo osobistym linkiem (decyzja usera 2026-09-28, K66). Trzy rzeczy, które trzeba
  o tym wiedzieć:
  - **Zaproszenie i akceptacja to ten sam `PUT /api/me/friends/{userId}`**: bez relacji wysyła zaproszenie,
    przy zaproszeniu od drugiej strony je przyjmuje. Jeden `DELETE` kończy relację w każdym stanie
    (usunięcie, wycofanie, odrzucenie). Aplikacja ma w makiecie jeden wiersz o trzech stanach, więc
    rozbijanie tego na pięć endpointów mnożyłoby tylko przypadki do obsłużenia.
  - **Osobisty link daje znajomość od razu, bez akceptacji** — udostępnienie linku *jest* zaproszeniem,
    a otwarcie go jest przyjęciem. Link zatrzymuje rotacja kodu (`POST /api/me/friends/link`), jak kod grupy.
    ⚠️ To propozycja backendu, nie decyzja aplikacji — opisana w `ODPOWIEDZI-BACKEND.md`.
  - **`scope=FRIENDS` w `/api/leaderboard` znaczy teraz znajomych i mnie**, a nie członków moich grup;
    gracz bez znajomych widzi sam siebie. Widoczność cudzych typów i profili **zostaje przy wspólnej
    grupie** (`GroupsApi.groupPeers`) — znajomość daje wyłącznie zakładkę w rankingu (decyzja aplikacji 50).
- **Ranga z paska skuteczności** (punkty ÷ maksimum z 50 ostatnich typów, awans po 100, spadek poniżej 0)
  **i sezony rang** (jesień 1.08–31.12, wiosna 1.01–30.06, pełny reset, osobno per sport). Zastępuje model
  z 2026-08-22 (rating = suma punktów z okna) i definicję skuteczności z §5 („odsetek trafionych").
  **Wdrożone 2026-09-29** — model w „Rozstrzygnięte 2026-09-29” niżej.
- **Grupy nie da się rozwiązać, a konta nie da się usunąć, dopóki gracz prowadzi grupę z innymi** — najpierw
  przekazuje ją innemu członkowi. **Wdrożone 2026-09-28** (§7e): `DELETE /api/groups/{id}` zniknął, a ostatni
  członek wychodzący z grupy zabiera ją ze sobą (decyzja usera 2026-09-28, K65) — tak samo przy usunięciu
  konta gracza, który był w grupie sam.
- **Każdy rodzaj pusha ma własny przełącznik**: gol, start meczu, koniec meczu z wynikiem, kartka, dodanie
  do grupy, dodanie do znajomych. Zastępuje trzy kategorie z §7c.
- **Mecz przełożony unieważnia typy (`VOID`).** Zastępuje decyzję z porannej tury o `PST` (blokada bez
  odsłaniania i ponowne otwarcie); mecz przerwany zostaje przy 3 dniach oczekiwania. **Wdrożone 2026-09-28**
  (§5): po nowym terminie typy `VOID` znikają i gracz typuje od nowa (decyzja usera 2026-09-28).
- **Eksport danych mailem, jako link do pliku JSON.** Zastępuje 2026-08-29 (synchroniczny JSON).
- **Kartki na cały mecz, progi 0 / 1–4 / 5+** — wdrożone 2026-09-28 (§5).

**Punktacja rozstrzygnięta 2026-09-25 i zaimplementowana** — §5 (dokładny 4, rezultat 2, strzelec 2, asysta 2,
kartki 1, bez progu za różnicę bramek; rynki sezonowe z własnej tabeli). Punkty z rynków sezonowych
**do rangi nie wchodzą** (K23, rozstrzygnięte 2026-09-29 niżej).

### Rozstrzygnięte 2026-09-29 (decyzja usera: model rangi od analityka) — nie podważaj

User zlecił zaprojektowanie rangi analitykowi od zakładów i kazał wdrożyć jego projekt bez zmian. Stoi to
w `ranks` (`RankEngine`, `RankCalendar`, `RankService`), a każda liczba jest w `app.rank.*` (zmienne
`RANK_*`), więc balans stroi się bez migracji i bez wdrożenia kodu.

- **Pasek dywizji zamiast ratingu.** Gracz stoi w dywizji z paskiem 0–100. Po każdym rozliczonym typie
  meczowym pasek zmienia się o `S·ΔZ + D·boost·(Z − w_d)`: `Z` to skuteczność okna 50 ostatnich typów
  **minus skuteczność bazowa rynku** w punktach procentowych, `ΔZ` jej zmiana tym typem, a `w_d` to forma,
  jakiej oczekuje dywizja `d` (`target-min + target-step·d`). Pierwszy człon oddaje świeżą zmianę formy,
  drugi ciągnie gracza do dywizji, która do tej formy pasuje; `boost` przyspiesza go przez pierwsze
  100 typów po umieszczeniu. Bazowa jest **per rodzaj zakładu** (`baseline-bp`: wynik 29%, strzelec 32%,
  asysta 18%, kartki 54%) — bez niej gracz typujący same kartki wyglądałby na mistrza.
- **Umieszczenie po 15 rozliczonych typach** (`min-predictions`): dywizja z `Z` skurczonego o połowę,
  **nie wyżej niż Złoto 5**, pasek 50. Do tego czasu `UNRANKED`, a karta liczy typy „x/15”.
- **Awans przy 100** → wyższa dywizja z paskiem 0 i **tarczą na 8 typów** (w tym czasie pasek poniżej zera
  zatrzymuje się na 0). **Spadek poniżej 0** → niższa dywizja z paskiem 75, żeby jeden słabszy dzień nie
  odbijał gracza w tę i z powrotem. Brąz 1 to dno (pasek stoi na 0), `MASTER` (u analityka „Legenda”) to
  sufit z paskiem najwyżej 100.
- **Sezony rang**: jesień 1.08–31.12, wiosna 1.01–30.06, **lipiec to przerwa** (karta pokazuje zakończoną
  wiosnę z `season.running = false`). Wiosna wydłuża się do dnia finału turnieju z `extending-league-ids`
  (1, 4, 9: mundial, Euro, Copa América), najdalej do 31.07 — inaczej mundial grałby się w przerwie. Każdy
  sezon zaczyna się od zera (**pełny reset**), a typ należy do sezonu **po dniu gwizdka** w strefie
  `season.zone`, nie po dniu rozliczenia.
- **Rynki sezonowe do rangi nie wchodzą** (K23) — jeden typ za 20–30 punktów rozstrzygany raz w sezonie
  przewracałby pasek, który ma mierzyć regularną formę. `VOID` i typ bez maksimum też nie.
- **Stan jest wynikiem przeliczenia od zera, nie przyrostów.** Każdy `UserPointsRecalculatedEvent`
  przelicza wszystkie **otwarte** sezony gracza z typów ułożonych w SQL-u po `settled_at, id`
  i zastępuje wiersz gracza, historię zmian i dni tego sezonu. Dzięki temu korekta VAR, duplikat zdarzenia
  i nocna rekoncyliacja (§5) lądują dokładnie tam, gdzie ranga liczona typ po typie, a zmiana parametrów
  działa od najbliższego przeliczenia. **Nie przerabiaj tego na aktualizację przyrostową** — kolejność
  rozliczeń to nie kolejność dostaw zdarzeń.
- **Sezon zamyka się 4 dni po końcu** (`season.freeze-grace`, job `season.freeze-cron` o 5:30): do tego
  czasu korekty wyniku wciąż go przeliczają, potem `rank_seasons.frozen_at` i przeliczenie go nie dotyka.
  Zamknięte sezony z wynikiem gracza oddaje `/seasons`.
- **Cudzą rangę, profil i statystyki widzi każdy zalogowany** (decyzja aplikacji 46, K80, przyjęta 2026-10-05;
  zastępuje „tylko współczłonek grupy”): otwiera się je z rankingu globalnego. 404 dostaje wyłącznie konto
  nieistniejące albo usunięte (`UsersApi.isActive`). **Rozliczone typy innego gracza i porównanie zostają
  przy wspólnej grupie** (decyzja 79). Parametr `sport` przyjmuje dziś tylko `football`
  (inny to 400); w bazie kolumna `sport` jest od początku, bo sezony rang mają być osobne per sport.

Endpointy: `GET /api/me/rank` (karta), `/history` (zmiany progu, najnowsze pierwsze), `/form` (7 dni do
wykresu, `null` poza sezonem), `/seasons` (zamknięte sezony) i to samo pod `/api/users/{userId}/rank/**`.
**Odliczanie („za 3 dni”, „za 48 h”) liczy aplikacja** (jej decyzje 107–111), więc karta niesie obok dat do
napisów (`endsOn`, `nextSeasonStartsOn`) chwile ze strefą: `season.endsAt` i `nextSeasonStartsAt`, obie
o północy czasu warszawskiego. Sama data nie wystarcza — poniżej 48 h aplikacja liczy godziny i minuty.
`endsAt` przychodzi też w przerwie, bo wtedy karta pokazuje „Sezon zakończony”.

**Tabela graczy według rangi** (`GET /api/leaderboard/ladder`, luki 57–59) stoi w `leaderboard`, ale kolejność
i pozycje liczy `ranks` (`RankLadderApi`), bo tylko on ma te dane; `leaderboard` dokłada nicki i krąg znajomych.
Cztery rzeczy, które trzeba o niej wiedzieć:

- **Kolejność: dywizja, pasek tak, jak go widać (`floor`), skuteczność, a na końcu `user_id`, nie nazwa.**
  Aplikacja prosiła o nazwę jako ostatnie kryterium, ale nick mieszka w `users`, a `ranks` nie może go
  złączyć (§2a.1). Remis pasków i skuteczności zdarza się praktycznie tylko wśród `UNRANKED` — ta sama
  świadoma różnica co w rankingu globalnym (§11, druga tura 2026-09-24). Bez rangi idą na końcu, po liczbie
  rozliczonych typów.
- **Na tabeli jest każdy z rozliczonym typem meczowym w sezonie rang, a pytający zawsze** — gdy nie ma
  jeszcze żadnego, dopisuje go serwer na samym dole jako `UNRANKED` 0/15.
- **Miejsce jest dwa razy**: `position` na całej tabeli i `placeInTier`, liczone od 1 w każdej dywizji
  (tak rysuje makieta). `previousPosition` to pozycja **na koniec wczoraj** w tym samym zakresie, liczona
  z `rank_days` (stąd `rank_days.tier_index`), więc tabela rangi nie potrzebuje osobnej migawki.
- **Kursor idzie w obie strony**: `nextCursor` to pierwszy wiersz pod stroną, `previousCursor` („-N”) kończy
  się tuż nad nią i przy górze tabeli daje krótszą stronę zamiast powtarzać wiersze; `around=ME` otwiera
  stronę z pytającym na środku.

### Rozstrzygnięte 2026-09-24 (decyzja usera, przegląd przed wdrożeniem) — nie podważaj

Cztery pytania z `prod-readiness.md`, wszystkie według rekomendacji:

- **`/api/auth/refresh` bez limitu per IP** — uzasadnienie w §7.
- **Co noc pełne uzgodnienie punktów** — §5, `PointsReconciliation`.
- **Mecz przerwany czeka 3 dni, zanim zostanie unieważniony** — §5. **Mecz przełożony (`PST`) nie
  odsłania cudzych typów**, choć jest zablokowany (a od 2026-09-28 także unieważniony, §5): po wyznaczeniu
  nowej daty typowanie otwiera się ponownie, więc podejrzany wcześniej typ dałoby się skopiować. Rozróżnia to
  `PredictionLock.othersCanSee` (blokada **i** nie `POSTPONED`) obok `isLocked`, które nadal decyduje
  wyłącznie o zapisie. Wariant „raz zablokowany mecz się nie otwiera" odpadł: zabierałby graczom
  typowanie przełożonego meczu.
- **Zdarzenia, składy i statystyki z `/fixtures?ids=` — tak, ale po dry-runie** na prawdziwym API
  (P2-1 w `prod-readiness.md`). Kierunek jest przyjęty; reguła „`fixture_events` dociągamy przy
  `FINISHED`" (§7c, §11 2026-09-05) **obowiązuje do czasu tej implementacji**, bo kształt
  zagnieżdżonych tablic trzeba najpierw zobaczyć w prawdziwej odpowiedzi.

### Rozstrzygnięte 2026-09-13 (decyzja usera) — nie podważaj

**Do rankingu grupy liczy się cały dorobek gracza, także sprzed dołączenia do niej.** Ktoś, kto wchodzi
w grudniu, wnosi wrzesień i listopad. Typ jest jeden i wspólny dla wszystkich grup (§5), więc data
dołączenia nie dzieli dorobku na „przed" i „po" nigdzie indziej w modelu — ucinanie go akurat w tabeli
grupy wymagałoby zapamiętania momentu wejścia i tłumaczenia w interfejsie, dlaczego suma na profilu
nie zgadza się z sumą w grupie. ⚠️ Od 2026-09-28 tabela grupy liczy już tylko **sezony grupy**, nie
punkty globalne (druga tura 2026-09-24, wyżej) — ale data dołączenia dalej niczego nie ucina: w sezonie
liczy się każdy typ gracza, także postawiony, zanim grupa zaczęła ten sezon śledzić.

~~**Punktację grupy przestawia wyłącznie ADMIN**~~ i ~~**własna punktacja grupy zostaje zaparkowana**~~ —
**nieaktualne od 2026-09-28**: punktacji grupy nie ma w ogóle, więc nie ma czego przestawiać ani
materializować (§5). Rozjazd „stawki grupy na ekranie meczu ≠ tabela grupy" zniknął razem z nią.

### Rozstrzygnięte 2026-08-02 — nie podważaj

- **Właścicielem grupy jest `MemberRole.OWNER`, NIE `Group.ownerId`.** Jedno źródło prawdy;
  `groups` nie dostaje kolumny właściciela. Gwarancję „najwyżej jeden właściciel" daje
  **partial unique index** `uq_group_members_owner ON group_members (group_id) WHERE role = 'OWNER'`
  — ten sam chwyt co przy `user_predictions`. Kolumna duplikowałaby fakt, który już jest
  w `group_members.role`, zamykała drogę do `ADMIN`/`MODERATOR` bez migracji i pozwalała
  zapisać właściciela spoza grupy. Właściciel z definicji jest członkiem.
- **Zaproszeniem jest kod, nie id grupy** (decyzja 2026-08-29). `groups.invite_code` jest unikalny,
  wchodzi się przez `POST /api/groups/join` z kodem, a **`POST /api/groups/{id}/members` nie istnieje** —
  gdyby istniał, id nadal byłoby zaproszeniem i rotacja niczego by nie unieważniała. Kod rotuje
  właściciel (`POST /api/groups/{id}/invite-code`) **i rotuje się sam przy usunięciu członka**: to
  jedyna droga, żeby wyrzucony nie wrócił tym samym linkiem. Listy wykluczonych nie budujemy.
  Alfabet kodu jest bez znaków mylących (`0/O/1/I/L`), a wejście **odsiewa wszystko, co nie jest znakiem
  kodu** — wielkość liter, spacje i myślnik (poprawione 2026-09-13), więc `twng2ycd`, `TWNG 2YCD`
  i `TWNG-2YCD` wchodzą tak samo; dotąd normalizacja robiła sam `trim().toUpperCase()` i spacja
  w miejscu myślnika kończyła się „nie ma takiej grupy" na jedynej drodze wejścia nowego gracza.
  **Kod to osiem znaków bez separatora** (`7X3K9QMF`, decyzja produktowa z 2026-09-24): generator nie
  wstawia już myślnika, a odsiewanie na wejściu zostaje, bo kod przepisany z czatu przychodzi różnie.
  Ciąg o długości innej niż osiem znaków alfabetu **nie jest naprawiany** — nie ma się z czym zrównać.
- **Właściciel nie może wyjść z grupy, w której są inni.** Najpierw przekazuje własność
  (`PUT /api/groups/{id}/owner`); rozwiązania grupy nie ma od 2026-09-28. Sam w grupie wychodzi
  normalnie i grupa znika razem z nim. Partial unique broni przed dwoma właścicielami, ale nie przed
  zerem — dlatego bronimy tego regułą, nie automatyczną promocją, która zaskakiwałaby ludzi.
  Jedyny wyjątek to siatka przy usunięciu konta (§7e).

### Rozstrzygnięte 2026-07-28 — nie podważaj

Pełne uzasadnienia w `todo.md` §7.

- **4 zakłady meczowe są NIEZALEŻNE** — szczegóły kontraktu w §5.
- **Rozkład % typów: globalnie**, ale `groupId` w kontrakcie od początku (dziś ignorowany),
  żeby późniejsze wejście zakresu grupowego nie łamało frontu.
- ~~**„Znajomi" = członkowie moich grup**~~ — **nieaktualne od 2026-09-28**: znajomi to zaakceptowana
  relacja z modułu `friends` (§11, druga tura 2026-09-24). Członkowie wspólnych grup zostali regułą
  widoczności cudzych typów, nie znajomymi.
- **Cudze typy widoczne PO LOCKU** (od gwizdka), nie po rozliczeniu — z wyjątkiem meczu przełożonego
  (2026-09-24, wyżej). Po locku nikt nie
  skopiuje cudzego typu, więc to bezpieczne. **Test bezpieczeństwa obowiązkowy.**
- **Rynków długoterminowych jest 6** (nie 4 — licznik „0/4" w makiecie jest nieaktualny):
  zwycięzca, spadkowicz, król strzelców, król asyst, czyste konta GK, czyste konta DEF.
- **`SeasonMarketType` = nowy enum + osobna kolumna**; `BetType` zostaje meczowy.
- **Rynki sezonowe rozstrzygane AUTO** ze `standings` i `player_statistics` — bez wariantu
  ręcznego, więc bez kolumny `resolution_method` i bez endpointów admina.
- **`GET /api/competitions/counts` dostaje `status` i `groupId`** i tym samym **wypada
  z publicznych**. Zrobione 2026-08-01: endpoint mieszka w `predictions`, jest `authenticated`,
  a rozgrywka bez pasującego meczu **wypada z odpowiedzi** (nie wraca z zerem).
- **Wiersz „Sytuacje bramkowe" wypada z projektu graficznego** — do naniesienia w Figmie.
- **`ApiPrediction` NIE jest post-MVP** — zakładka „Forma" go używa (`fixture_predictions`).
- **Migracje edytujemy w miejscu** — §6.

---

## 12. Styl pracy z tym repo

- **ŻADNYCH komentarzy w kodzie** — zero `//`, `/* */`, `/** */`. Kod ma być samoopisowy.
  Tekst nieunikniony w kodzie (logi, komunikaty wyjątków, identyfikatory, nazwy testów)
  → **po angielsku**. Proza, dokumentacja, ten plik → **po polsku**.
- Dokumentacja API = **adnotacje springdoc**, nie Javadoc.
- Trzymaj kod w odpowiednim module; nie przeciekaj logiki do `shared`.
- Zmiana schematu → **dopisz do istniejącej migracji** (§6) + `docker compose down -v`.
- Każda zmiana w modelu pieniędzy/kursów → sprawdź, czy to `BigDecimal`/`NUMERIC`.
- **Nowy endpoint = adnotacje springdoc + reguła w `SecurityConfig` + wpis
  w `SecurityRulesTest` + request w `http/`.**
- Po zmianach `./gradlew test` — pilnuje też granic modułów. Liczbę przejść czytaj
  z `build/test-results/test/*.xml`: Gradle drukuje podsumowanie **tylko przy porażce**, więc
  „BUILD SUCCESSFUL" nie mówi, ile testów faktycznie się wykonało.
- **CI to `.github/workflows/ci.yml`** — dwa joby (`./gradlew test` na JDK 25 i `npm test` mocka).
  ⚠️ **Chodzi wyłącznie na żądanie** (`workflow_dispatch`, decyzja usera 2026-09-13): przed
  wdrożeniem na produkcję odpala się je ręcznie — przyciskiem „Run workflow" albo
  `gh workflow run ci.yml`. Wyzwalacze na push i PR są **zdjęte**, żeby prywatne repo nie płaciło
  minutami za przebieg po każdym commicie; **do tego czasu jedynym automatem jest hook `pre-push`**
  (niżej). Liczba testów ląduje w podsumowaniu joba — z tego samego powodu co wyżej: Gradle sam
  jej nie drukuje.
- **Hook `pre-push` leży w `.githooks/` i każdy klon musi go włączyć raz:**
  `git config core.hooksPath .githooks` (Git nie wersjonuje `.git/hooks`).
  ⚠️ **Gdy Docker nie działa, hook przepuszcza push** i tylko o tym mówi. Bez Dockera wywala się
  ~76 testów integracyjnych, co nie jest błędem w kodzie (§13), więc blokowanie pushu karałoby
  za wyłączony Docker Desktop. Zielony push nie znaczy zielonych testów — ostatnie słowo ma CI.
- ⚠️ **Pliki mają CRLF. Skryptowana podmiana bez asercji cicho nie trafia.** Wieloliniowy
  wzorzec z `\n` nie dopasuje się do `\r\n`, a `str.replace` nie protestuje — zmiana
  „przechodzi", build jest zielony i nic nie jest zrobione. Zdarzyło się to kilka razy, raz zostawiając
  15 z 19 klas nieprzerobionych. Używaj `\r?\n` w wyrażeniach i **sprawdzaj liczbę podmian**,
  a przy masowych zmianach policz wynik (`grep -c`), zamiast ufać komunikatowi skryptu.
- **Seedy `@Sql` w testach są współdzielone i nie resetują się same** (`ON CONFLICT DO NOTHING`).
  Test, który modyfikuje zaseedowany wiersz, sprząta po sobie w `@AfterEach` — inaczej wywraca
  **inne** testy w tej samej klasie, i to takie, które z jego zmianą nie mają nic wspólnego.
- Po domkniętej pozycji odhacz ją w `todo.md`. **Nie dopisuj tu kroniki „co zrobione"** —
  ten plik ma zostać krótki, żeby dało się go czytać w całości przed pracą.

---

## 13. Pułapki tego stacku (kosztowały czas, nie odkrywaj ponownie)

- **Jackson 3.** Boot 4.1 ma główny databind `tools.jackson:jackson-databind` (Jackson 2 tylko
  tranzytywnie). W testach MockMvc używaj `JacksonJsonHttpMessageConverter`, nie przestarzałego
  `MappingJackson2…`. Jackson 3 domyślnie serializuje daty jako ISO-8601 — nie trzeba wyłączać
  timestampów.
- **Boot 4 przeniósł health z actuatora do własnego artefaktu.** `HealthIndicator` i `Health`
  mieszkają w `org.springframework.boot.health.contributor` (jar `spring-boot-health`), **nie**
  w `org.springframework.boot.actuate.health`. Import z tutoriali pod Boot 3 się nie skompiluje.
- **Spring 7 deprecations.** `HttpStatus.UNPROCESSABLE_ENTITY` → `UNPROCESSABLE_CONTENT`,
  `status().isUnprocessableEntity()` → `isUnprocessableContent()` (RFC 9110).
- **`@ControllerAdvice` bez `@Order` ma `LOWEST_PRECEDENCE` — tyle samo co globalny catch-all.**
  Przy remisie kolejność rozstrzyga się przypadkiem, więc `handleAnythingElse(Exception)`
  potrafi przechwycić modułowe 404 i zamienić je w 500. Handlery modułowe mają
  `@Order(HIGHEST_PRECEDENCE)`, globalny `LOWEST_PRECEDENCE` — **dodając nowy advice, nadaj mu
  kolejność jawnie.**
- **Dwa bloki o tym samym kluczu w `application.yaml` to twardy błąd startu**
  (`DuplicateKeyException` ze snakeyaml, kontekst w ogóle nie wstaje). `server:` występuje raz —
  dopisuj do istniejącego bloku, nie twórz drugiego.
- **Kolizja nazw beanów.** Dwie klasy `@Component` o tej samej nazwie w różnych modułach
  (np. bliźniacze `JwtCurrentUserAdapter`) → `ConflictingBeanDefinitionException`.
  Nadaj jawne nazwy: `@Component("...")`. Łapie to `contextLoads` **przed** Dockerem.
- **`contextLoads` wymaga Dockera** (Testcontainers). Bez Docker Desktop padają testy
  integracyjne, reszta przechodzi — to nie jest błąd w kodzie.
- **Deadline testowalny przez bean `Clock`** (`config/ClockConfig`), nie `Instant.now()`
  rozsiane po serwisach.
- **Empty-state to kontrakt, nie 404.** Endpointy, których dane pojawiają się w czasie
  (składy, statystyki), zwracają **200 z pustą treścią + `available`/`availableFrom`**.
- **Parametr `date`/`month`** (lista meczów rozgrywek, liczniki, kalendarz) liczy dzień w strefie
  z parametru **`zone`** (IANA, zegar telefonu — decyzja 2026-09-24, K55), a bez niego w
  `app.display-zone` (default `Europe/Warsaw`), nigdy w UTC. Strefę domyślną zna wyłącznie `football`
  (`FootballApiImpl.dayZone`), `predictions` przekazuje `null` dalej. Koniec dnia to **początek
  następnego dnia w tej strefie**, nie `+24 h` — w dzień zmiany czasu doba ma 23 albo 25 godzin.
  Nieznana strefa to 400 (`TypeMismatch`), nie cichy powrót do Warszawy.
- **`groups` to poprawna nazwa tabeli** w Postgresie — zarezerwowane jest `GROUP`, nie `GROUPS`.
- **Hibernate porządkuje INSERT-y PRZED DELETE-ami.** „Skasuj wiersze i wstaw nowe" w jednej
  transakcji (`replaceLeagues` w grupach) wywala się na unique, mimo że kod czyta się poprawnie —
  bo delete poleci dopiero na commicie. Wymuś kolejność `flush()` po kasowaniu. Ta sama rodzina
  pułapek co niżej: **kolejność instrukcji w kodzie ≠ kolejność SQL-a**.
- **Bulk update JPQL (`@Modifying`) omija kontekst persystencji.** `UserRepository.applyPointsIfNewer`
  pisze prosto do bazy, więc `findById` **w tej samej transakcji** zwróci encję sprzed zapisu
  (dostaniesz ją z cache'u 1. poziomu, nie z bazy). Listener punktów nic po zapisie nie czyta,
  więc jest bezpieczny — ale jeśli kiedyś dopiszesz odczyt, zrób go w osobnej transakcji albo
  po `flush()`+`clear()`. Ta sama pułapka wywróciła pierwszą wersję testu.
- **Wartownik kolejności zdarzeń trzymaj w JEDNEJ instrukcji.** `UserPointsRecalculatedEvent`
  niesie **total absolutny**, a zdarzenia bywają nie po kolei i przychodzą at-least-once.
  Sprawdzenie „czy nowszy" w Javie, a potem zapis, to klasyczny lost update przy dwóch
  równoległych listenerach. Zarówno `users` (warunkowy `UPDATE ... WHERE points_calculated_at <`),
  jak i `leaderboard` (skrypt Lua na Redisie) porównują znacznik i piszą **atomowo**.

# Architektura — szczegóły (§2)

Wydzielone z `CLAUDE.md` 2026-10-11 bez zmian treści. Numery paragrafów (§) zostały, więc odwołania między plikami dalej działają — mapa w `CLAUDE.md`.

## 2. Architektura

**Modularny monolit** na Spring Boot 4.1 + **Spring Modulith** (Java 25).
Jeden deployowalny artefakt, twarde granice modułów w środku.

Zasada żelazna: **moduły komunikują się przez publiczne API modułu i zdarzenia
(ApplicationEvents), NIGDY przez wspólne tabele ani wewnętrzne klasy innego
modułu.** `ApplicationModules.verify()` pilnuje tego w testach — naruszenie = czerwony test.

Moduły (`com.fiply.<moduł>`); kolumna „zależy od" to **faktyczna** zawartość
`allowedDependencies` w `package-info.java` — jeśli zmieniasz, zmień w obu miejscach:

| moduł | zależy od | odpowiedzialność |
|---|---|---|
| `football` | `shared` | sync + odczyt danych z API-Football; scheduler, cache. Profil I/O-heavy. **Pierwszy kandydat do wydzielenia** — trzymaj najczystiej. |
| `users` | `shared`, `config` | profil, punkty, rangi. Tożsamość passwordless (§7a). Od `config` bierze tylko wysyłkę maili (`config.mail`). |
| `groups` | `shared`, `users`, `notifications`, `blocks` | grupy, członkostwo, ligi grupy, `PointRuleset`. Zależność od `users` wyłącznie prezentacyjna (nick/avatar członka); od `notifications` dla pusha do właściciela, gdy ktoś dołączy kodem (§7c); od `blocks` tylko po to, żeby odmówić zaproszenia do grupy między zablokowaną parą (`BlockListPort`, §11 2026-12-06). |
| `predictions` | `shared`, `football`, `groups`, `users`, `notifications` | typy usera; walidacja deadline'u, zamrażanie `oddSnapshot`. Warstwa społeczna ekranu meczu. |
| `scoring` | `shared`, `predictions`, `football`, `groups` | rozliczanie po meczu, aktualizacja rankingów. |
| `leaderboard` | `shared`, `users`, `groups`, `friends`, `predictions`, `ranks` | ranking grupy liczony z sezonów grupy przez `PlayerTallyApi` z `predictions` (§11, 2026-09-28); tabela graczy według rangi przez `RankLadderApi` z `ranks` (§11, 2026-09-29), `friends` tylko dla jej zakładki „Znajomi”. Globalny ranking punktowy i ranking znajomych na Redisie usunięto 2026-10-14 (aplikacja ich nie używa). |
| `friends` | `shared`, `users`, `notifications`, `blocks` | znajomi: zaproszenie, akceptacja, osobisty link. Daje **wyłącznie** zakładkę „Znajomi” w rankingu (decyzja aplikacji 50) — widoczności cudzych typów i profili nie zmienia, ta zostaje przy wspólnej grupie. Od `blocks` bierze tylko „czy para jest zablokowana” (`BlockListPort`), żeby odmówić zaproszenia. |
| `notifications` | `shared` | **wyłącznie dostarczanie**: rejestr device-tokenów + wysyłka push. Nie wie nic o meczach ani typach. |
| `ranks` | `shared`, `predictions`, `notifications` | drabinka rang (27 progów) w **sezonach rang** (od 2027 rok w dwóch aktach, §11 2026-12-10), pasek dywizji, historia awansów/spadków i wykres dnia, zdarzenia rang do modala i pushe „Rangi i sezony”. Pasek rusza się ze **skutecznością z okna ostatnich 50 rozliczonych typów meczowych** względem oczekiwań dywizji, więc spada tak samo jak rośnie (§11, 2026-09-29). |
| `achievements` | `shared`, `predictions`, `notifications` | osiągnięcia (5 liczników po 7 poziomów, §11 2027-01-01) i odznaki miesiąca, także na cudzym profilu (`/api/users/{id}/achievements`, `/badges`). Nadawane po rozliczeniu, **bez punktów** — nie zmieniają gry. Od `notifications` zależy tylko dla pusha o **odznace miesiąca** (§11 2026-12-31); osiągnięcia pusha nie mają. |
| `moderation` | `shared`, `users`, `config` | zgłoszenia graczy (jeden wiersz na trójkę zgłaszający–zgłoszony–powód, powtórka tego samego powodu odświeża tylko czas; licznik liczy różnych zgłaszających — decyzja usera 2026-10-29) i ich lista dla ADMIN-a (decyzje usera 2026-10-12). Od `users` bierze tylko `isActive` i nick do listy. Nowe (albo ponownie otwarte) zgłoszenie wysyła mail na `app.moderation.report-alert-email` przez `config.mail` (2026-12-06, K33 częściowo). Kary (K34, decyzja usera 2026-12-13): **ostrzeżenie** (`player_warnings`, V60; gracz widzi je w `GET /api/me/warnings` i potwierdza) i **blokada czasowa** (`users.suspended_until`, V58; zdejmuje ją `EndedSuspensionJob` co 5 min, a znacznik w Redisie ma TTL do końca blokady). Kto konkretnie obsługuje zgłoszenia — otwarte. |
| `blocks` | `shared`, `users` | blokowanie graczy (wymóg Apple 1.2, decyzja usera 2026-12-06): lista blokad gracza, publiczne `BlocksApi` (`blockedEitherWay`, `hasBlocked`) i zdarzenie `PlayerBlockedEvent` w `shared`, na które `friends` i `groups` sprzątają znajomość i zaproszenia pary. Od `users` bierze tylko `isActive` i nick z awatarem do listy. Szczegóły w §11 „Rozstrzygnięte 2026-12-06”. |
| `petitions` | `shared`, `config` | petycje kibiców ze strony (pierwsza: Złota Piłka 2020 dla Lewandowskiego, decyzja usera 2026-10-29): licznik i podpis z potwierdzeniem mailem. Podpisujący **nie są kontami** — moduł nie zna `users`. Szczegóły w `docs/agent/bezpieczenstwo.md` §7g. |
| `appversion` | `shared` | najnowsza i najstarsza wspierana wersja aplikacji osobno dla IOS i ANDROID (tabela `app_versions`, V65) dla okna aktualizacji. Publiczne `GET /api/app-version?platform=`, zmiana z panelu przez `PUT /api/admin/app-versions/{platform}`, bez wdrożenia. `minSupportedVersion` wyższe niż `latestVersion` to 400, żeby literówka nie zablokowała wszystkich; wersje porównujemy liczbami, nie tekstem. |
| `audit` | `shared`, `users` | dziennik akcji admina (decyzja usera 2026-12-13): każdy moduł, który zmienia coś z panelu, publikuje `AdminActionEvent` (`shared.events`), a `audit` zapisuje go idempotentnie (`on conflict (id) do nothing`) w `admin_actions` (V59) i wystawia `GET /api/admin/audit`. Od `users` bierze tylko nicki do listy. Bez zalogowanego aktora (test, job) wpisu nie ma — `CurrentUserPort.signedInUserId()`. W `detail` nigdy danych osobowych gracza. Od audytu 2026-12 (N4) także ręczne rozliczenie meczu, ścieżka drabinki, uruchomienie syncu i eksport CSV petycji: `scoring`, `football` i `petitions` biorą aktora z JWT w `internal/web/AdminActions` (bean z jawną nazwą, publikuje w transakcji). |
| `shared` | — | wspólne typy bazowe i typy zdarzeń. BEZ logiki domenowej. |

`config` to nie moduł Modulitha, tylko konfiguracja aplikacji (`SecurityConfig`,
`ClockConfig`, `AppJwtAuthenticationConverter`, `OpenApiConfig`). Od 2026-10-29 mieszka tu też wysyłka maili
(`config.mail`: `MailOutbox`, `MailQueue`, `BrandedMail`), przeniesiona z `users`, żeby `petitions` mógł wysyłać
maile bez zależności od `users` (decyzja usera). Moduł, który z niej korzysta, ma `config` w `allowedDependencies`.

**Zależność od `users` jest WYŁĄCZNIE prezentacyjna.** Mają ją `groups`, `predictions`,
`leaderboard` i `friends`, i w każdym z nich sprowadza się do jednego `UsersDirectoryAdapter`, który woła
`UsersApi` po nick i avatar — nic więcej stamtąd nie przechodzi. Jedyny dodatek to `UsersApi.isActive`
(2026-09-28), którym `friends` odmawia zaproszenia do konta, którego nie ma albo które usunięto.
**Tożsamości zalogowanego usera tą drogą NIE bierzemy**: kontekst idzie wprost z `sub` w JWT
(`UUID.fromString(jwt.getSubject())` w adapterach `CurrentUserPort`) — `sub` **jest** `users.id`.
Nie poszerzaj tej zależności „dla wygody"; `notifications` i `scoring` nie zależą od `users`
w ogóle i mają tak zostać.

Dlaczego `predictions` w ogóle tę zależność dostał (decyzja 2026-08-01): przez
`UsersApi.findByIds(...) → UserRef{id, login, avatar}`, bo ranking meczu i porównanie typów
muszą wypisać **cudzy nick i avatar**. Granica jest wąska celowo: `UsersApi` oddaje wyłącznie
dane do wyświetlenia, nigdy punktów ani tożsamości. Rozważany był wariant odwrotny (rankingi
w `leaderboard`) i **został odrzucony** — wymuszałby wystawienie **cudzych predykcji** przez
publiczne API `predictions`, czyli moduł-właściciel reguły „widoczne po locku i tylko dla
współczłonka grupy" oddawałby wrażliwe dane przez granicę, a egzekwowanie reguły
wywędrowałoby gdzie indziej. **Dane i reguła zostają w jednym module.**

Kto czym włada w URL-ach:
`football` → `/api/sports/**`, `/api/competitions/{id}/{standings,leaders,players,teams}`,
`/api/fixtures/{id}/**` (katalog: detal, `players`, `lineups`, `stats`, `form`, `events`), `/api/admin/sync/**` (pula API-Football, lista jobów syncu i ich ręczne odpalenie, odświeżenie kadr; tylko `ROLE_ADMIN`);
`predictions` → `/api/fixtures/{id}/{prediction*,predictions/**,ranking,live}` (`live` = detal, `events`, `stats`
i rozkład typów w jednym odczycie do odświeżania co 30 s; części z `football` bierze przez `LiveMatchPort`),
`/api/competitions/{id}/{fixtures,season-markets,season-predictions}`, `/api/competitions/counts`,
`/api/competitions/{id}/users/{userId}/season-markets`,
`/api/me/{fixtures/days,season-markets,compare/{userId},compare/{userId}/fixtures}`,
`/api/users/{userId}/{fixtures,fixtures/days,season-markets,stats/**}`
(typy współczłonka grupy od rozpoczęcia meczu i jego wybory sezonowe po zamknięciu rynku — wspólna grupa,
obcy dostaje 404; statystyki widzi każdy zalogowany, decyzja aplikacji 46);
`groups` → `/api/groups/**`, `/api/me/groups` (z `/limits` i `/invitations/**`),
`/api/users/{userId}/group-invite-options` (moje grupy wobec tej osoby, K162);
`notifications` → `/api/me/devices` (`DeviceController`)
i `/api/me/notification-settings` (`NotificationSettingsController`) — **osobne kontrolery celowo**,
żeby żaden nie mapował gołego `/api/me` i nie zagarniał cudzych podścieżek;
`achievements` → `/api/me/achievements/**`, `/api/me/badges/**`, `/api/users/{userId}/{achievements,badges}` (każdy zalogowany);
`ranks` → `/api/me/rank/**` i `/api/users/{userId}/rank/**` (współczłonek grupy albo ja; obcy dostaje 404);
`friends` → `/api/me/friends/**`;
`moderation` → `/api/users/{userId}/report` i `/api/admin/reports` (tylko `ROLE_ADMIN`, reguła `/api/admin/**` w `SecurityConfig`);
`blocks` → `/api/me/blocks/**` (lista, `PUT`/`DELETE /{userId}`);
`leaderboard` → `/api/leaderboard` i `/api/leaderboard/ladder` (tabela rangi); `groups` dodatkowo `/api/scoring-rules` (publiczne, z rulesetu);
`users` → `/api/auth/**`, `/api/me/account/**` i goły `/api/users/{userId}` (nick i awatar innego gracza)
(`AccountController` — konto zalogowanego gracza; **nie** goły `/api/me`, z tego samego powodu
co przy `notifications`).

**Panel admina (`/api/admin/**`, tylko `ROLE_ADMIN`)** — każdy moduł wystawia własne dane, panel w fiply-web
składa je u siebie, więc żaden moduł nie dostaje nowej zależności: `users` → `/api/admin/users/**` i
`/api/admin/stats/users`; `groups` → `/api/admin/groups/**` i `/api/admin/stats/groups`; `predictions` →
`/api/admin/stats/predictions`; `notifications` → `/api/admin/stats/push`; `appversion` → `/api/admin/app-versions/**`; `config` → `/api/admin/jobs`
(wszystkie joby z tabeli `shedlock`, bo ta jest infrastrukturą, nie danymi modułu). Wynik przebiegu (czas, błąd)
zapisuje w `job_runs` (`V68`, jeden wiersz na job, więc bez retencji) advisor w `SchedulingConfig` wokół każdego
`@SchedulerLock`: **wewnątrz** blokady, żeby pominięty przebieg nie nadpisał prawdziwego, i **na zewnątrz** transakcji,
żeby rollback nie skasował wpisu o błędzie (stąd jawne `order`). Ręczny start z panelu idzie przez `shared.JobRuns`.
Błąd, który job sam łapie (np. jedna pominięta liga), zostaje tylko w logach. `nextStartAt` to harmonogram tej instancji.
**Zaproszenia i wejścia do grup** (`/api/admin/stats/invitations/series`, 2026-12-26): `group_invitations` kasuje wiersz
po odpowiedzi, więc liczby pochodzą z `group_entry_events` (`V67`) — sam rodzaj i czas, **bez id gracza i grupy**, dlatego
bez kontrybutora RODO. Kto miał zaproszenie, a wszedł kodem, liczy się jako przyjęte. Kod i link są nierozróżnialne.
**Lejek aktywacji** (`/api/admin/stats/activation`, 2026-12-28) stoi w `predictions`, bo tylko ten moduł widzi i typy, i grupy,
i konta. Kto zaprosił, trzyma `group_inviters` (`V69`: gracz i data pierwszego zaproszenia, z kontrybutorem RODO i kasowaniem
z kontem). Wpis robi zaproszenie z aplikacji albo otwarcie linku gracza (`?from=`) przez kogoś innego; historii sprzed `V69` nie ma.
**Powroty** (`/api/admin/stats/users/returns`): „wrócił po N dniach **lub później**”, bo znamy tylko `last_seen_at`.
Analityka panelu (2026-12-17) to `/api/admin/stats/{users,groups,predictions}/series?from&to` — każdy moduł liczy
swoje dni w `app.display-zone` z żywych tabel (nic nie jest przycinane, więc historia sięga pierwszego konta), a zakres
normalizuje wspólny `shared.StatsRange` (domyślnie 30 dni, `to` najdalej dziś, najwyżej 731 dni). Wszystkie typy gracza:
`GET /api/admin/users/{id}/bets` (`predictions`). Dziennik `admin_actions` nie ma retencji; `GET /api/admin/audit` filtruje
też po `action`, `since`, `until`.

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
- **Pushe mają własną pulę `pushExecutor`** (2 wątki, `app.push.pool-size`, 2026-10-14). Każdy listener
  `AFTER_COMMIT` wysyłający push ma `@Async("pushExecutor")`. Na wspólnej puli push „wynik meczu” stał
  w kolejce za ~8000 zadaniami przeliczeń po rozliczeniu i przychodził po 38 s
  (`docs/raporty/obciazenie-2026-10.md`, scenariusz 2). Pilnuje tego `AfterCommitListenersTest`.
- **Maile z kodem mają własną pulę `mailExecutor`** (4 wątki, kolejka 1000, `app.mail.queue.*`, 2026-10-19):
  `config.mail.MailQueue`, uzasadnienie w `docs/agent/bezpieczenstwo.md` §7a. To **jedyna** pula z ograniczoną
  kolejką — pełna odmawia (`TaskRejectedException` → 503), zamiast rosnąć bez końca, i dlatego ma sztywne
  `maxPoolSize`. Pule listenerów zostają nieograniczone (zakleszczenie przy limicie, wyżej).
  **Od 2026-11-22 kody mają osobną pulę `codeMailExecutor`** (2 wątki, kolejka 1000, `app.mail.code-queue.*`,
  `MailQueue.enqueueCode`); na `mailExecutor` zostały petycje i powiadomienia. Powód: publiczny formularz petycji
  zapychał wspólną kolejkę i kod logowania dostawał 503 (audyt bezpieczeństwa, trop 5).

---


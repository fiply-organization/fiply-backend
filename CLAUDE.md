# CLAUDE.md — kontekst projektu dla agenta

Ten plik to pamięć projektu. Czytaj go przed pracą. Decyzje tu zapisane są
**już podjęte** — nie podważaj ich bez wyraźnej prośby użytkownika. Jeśli coś
jest oznaczone jako OTWARTA DECYZJA, dopytaj zanim zaimplementujesz.

---

## 1. Czym jest projekt
Aplikacja typerska piłkarska (prediction game). Użytkownik typuje wyniki meczów
i rynki sezonowe; za trafienia dostaje punkty. Gra toczy się w grupach.
Dane piłkarskie pochodzą z **API-Football** (źródło prawdy, my cache'ujemy).

Klienci: web (React), iOS + Android (React Native + Expo). Ten repo = **backend**.

---

## 2. Architektura
**Modularny monolit** na Spring Boot 4.1 + **Spring Modulith** (Java 25).
Jeden deployowalny artefakt, twarde granice modułów w środku.

Zasada żelazna: **moduły komunikują się przez publiczne API modułu i zdarzenia
(ApplicationEvents), NIGDY przez wspólne tabele ani wewnętrzne klasy innego
modułu.** `@Modulithic` pilnuje tego w testach — naruszenie = czerwony test.

Moduły (`com.typer.<moduł>`):
| moduł           | odpowiedzialność |
|-----------------|------------------|
| `football`      | sync + odczyt danych z API-Football; scheduler, cache. Profil I/O-heavy. **Pierwszy kandydat do wydzielenia na osobny serwis** — trzymaj go najczystiej. |
| `users`         | profil, rangi, osiągnięcia, ulubione. Tożsamość w Keycloak, tu `externalId` + dane domenowe. |
| `groups`        | grupy, członkostwo, ligi grupy, PointRuleset. |
| `predictions`   | typy usera (UserPrediction); walidacja deadline'u, zamrażanie `oddSnapshot`. |
| `scoring`       | rozliczanie po meczu: `result` + `globalPoints`, aktualizacja rankingów. |
| `leaderboard`   | rankingi globalne/grupowe na Redis (sorted sets). |
| `notifications` | powiadomienia + push (FCM). |
| `shared`        | wspólne typy bazowe, BEZ logiki domenowej i zależności do modułów. |

---

## 2a. Kryteria gotowości modułu do wydzielenia (extraction readiness)
Modulith to **rampa** do mikroserwisów, nie cel sam w sobie. Zasada nawyku:
**projektuj każdy moduł tak, jakby jutro miał wyjechać na własny serwis.**
Moduł jest gotowy do wydzielenia, gdy spełnia wszystkie poniższe:

1. **Własne tabele.** Czyta/pisze tylko swoje tabele — ZERO joinów do tabel innego
   modułu (docelowo DB-per-service). Dane cudzego modułu bierzesz przez jego API
   lub zdarzenia, nigdy SQL-em po jego tabelach.
2. **Komunikacja przez zdarzenia.** Reakcje na zmiany w innym module idą przez
   `ApplicationEvents` (externalizowalne na broker przez `event_publication`),
   nie przez synchroniczne wołanie cudzych beanów.
3. **Synchroniczne zależności schowane za interfejsem.** Gdzie request/response jest
   nieunikniony (np. „daj fixture po id"), wołaj przez interfejs zdefiniowany
   w module wołającym — żeby podmienić impl na klienta REST/gRPC bez ruszania logiki.
4. **Idempotentne, at-least-once listenery.** Listener znosi duplikaty i zmianę
   kolejności zdarzeń (po wejściu brokera oba dochodzą). Spójne z §5.
5. **`shared` bez przecieków.** Tam tylko czyste typy bazowe i typy zdarzeń. Logika
   domenowa w `shared` = sprzężenie wszystkich przyszłych serwisów.
6. **Brak współdzielonego stanu w pamięci** (statyki, wspólny cache) z innym modułem.
7. **Granice zielone w teście** (`ApplicationModules.verify()`).

Kandydat #1 do wyjścia: `football` — trzymaj go najczystszym z modułów.

---

## 3. Stack
- Spring Boot 4.1.0 (Spring Framework 7) + Spring Modulith, **Java 25**, **Gradle**
  - przy świeżym majorze 4.x: sprawdź, czy Spring Modulith ma wydanie pod Boot 4.1
    (jeśli Initializr go proponuje dla 4.1.0 — jest). Tutoriale pod 3.x mogą mieć
    inne nazwy starterów/pakietów (kodbase rozbity na mniejsze jary, JSpecify).
- PostgreSQL 16 (dane aplikacji), Flyway (migracje)
- Redis 7 (leaderboardy, rate-limit, cache)
- Keycloak 26 (OAuth2/OIDC) — backend jest **resource serverem**, nie loguje userów
- Docker Compose (cała infra lokalnie)

---

## 4. Model domeny (skrót — pełny w `db-uml.txt`)
**FOOTBALL (sync z API, upsert po `apiId`):** Country, League, Season, Venue,
Team, Player, Fixture, FixtureEvent, FixtureStatistic, Standing, TeamStatistics,
PlayerStatistics, Injury, Transfer, Odds, Bookmaker, ApiPrediction(post-MVP).

**USER:** User, UserRank, Achievement, UserAchievement, UserFavorite{Team,League,
Player}, Notification, CurrencyTransaction(post-MVP).

**GAME:** Group, GroupMember, GroupLeague, PointRuleset, UserPrediction.

Kluczowe decyzje modelowe:
- **Season należy do League** → `Standing/TeamStatistics/PlayerStatistics` NIE mają
  `leagueId` (liga wynika z sezonu).
- **Player.teamId = denormalizowany „obecny klub"** (nullable). Historia: `Transfer`
  + `PlayerStatistics(season, team)`. `PlayerTeamSeason` to opcja post-MVP.

---

## 5. REGUŁY SCORINGU (serce aplikacji — czytaj uważnie)
**DECYZJA (2026-07-05): MVP = punktacja STAŁA; kursy wracają POST-MVP.**
Źródłem wymagań frontu jest `typowanie_opis_techniczny.md` (strona „Typowanie").

- **Punktacja stała z `PointRuleset`** (domyślny `isDefault = true`, seed w migracji):
  dokładny wynik = **3 pkt**; sam poprawny zwycięzca/remis = **1 pkt**; każdy bonus
  (strzelec / asysta / kartki) = **1 pkt**; rynek sezonowy (post-MVP) = **5 pkt**.
  Pudło = 0, nigdy ujemne.
- **Kartki (bucket):** NONE = 0 kartek, UNDER_3 = 1–2, OVER_3 = ≥3 (dokładnie 3 → OVER_3).
- **Strzelec/asysta:** karny się liczy; gol samobójczy i niestrzelony karny NIE.
  AET/PEN rozliczane po wyniku z 90 minut (`score.fulltime`).
- **Kursy = POST-MVP:** schema od razu forward-compatible (`user_predictions.odd_snapshot
  NUMERIC NULL`, `point_rulesets.odd_multiplier NUMERIC NULL`, `odds_bookmaker_api_id NULL`).
  W MVP NIE liczymy punktów z kursów; przejście na `round(oddSnapshot * oddMultiplier)`
  ma się odbyć bez łamiącej migracji.
- **Jedna predykcja na `(user, mecz/sezon, type)` — NIE per grupa** (shared
  prediction). To rozwiązuje farming: globalny wynik liczony raz.
- **Dual scoring:**
  - `globalPoints` — wg domyślnego rulesetu; scoring zapisuje granularny `outcome`
    (EXACT_HIT/WINNER_HIT/HIT/MISS/VOID) + `globalPoints` na predykcji; suma punktów
    usera zasila `User.points` (event `UserPointsRecalculatedEvent` z totalem absolutnym).
  - punkty grupowe — wyliczane **na odczyt**: `ruleset_grupy.pointsFor(betType, outcome)`.
    NIE zapisywane w MVP (materializacja później).
- `Group.rulesetId` null → leci na ruleset `isDefault`.

**Rozliczanie (`scoring`) MUSI być idempotentne** — mecz może rozliczyć się tylko
raz, nawet gdy job poleci dwa razy. I odporne na korekty wyniku (VAR, walkower):
zmiana wyniku po fakcie (detekcja: `fixtures.result_signature`) ma przeliczyć punkty
i skorygować rankingi. Mecz odwołany → predykcje VOID (0 pkt).

---

## 6. Warstwa danych — konwencje
- Schemat robi **Flyway** (`db/migration`), nie Hibernate. `ddl-auto: validate`.
- **Pieniądze/kursy = `NUMERIC` w SQL i `BigDecimal` w Javie.** Nigdy `float/double`
  (`oddSnapshot`, `odd`, `currency`, `amount`). `Transfer.fee` to `String`
  (API zwraca też "free"/"loan"/"undisclosed").
- **FK ≠ UNIQUE.** Pamiętaj o composite unique, inaczej sync zrobi duplikaty:
  - `Season(leagueId, year)`
  - `Standing(seasonId, teamId)`, `TeamStatistics(seasonId, teamId)`
  - `PlayerStatistics(seasonId, teamId, playerId)`
  - `FixtureStatistic(fixtureId, teamId)`
  - `Odds(fixtureId, bookmakerId, market, value)`
  - `GroupMember(groupId, userId)`, `GroupLeague(groupId, leagueId)`
  - `UserAchievement(userId, achievementId)`, `UserFavorite*(userId, X)`
  - `apiId` UNIQUE na encjach z API
- **UserPrediction — partial unique indexes:**
  - `(userId, fixtureId, type) WHERE fixtureId IS NOT NULL`
  - `(userId, seasonId, type) WHERE seasonId IS NOT NULL`
  - CHECK: scope=MATCH ⇒ fixtureId NOT NULL & seasonId NULL; scope=SEASON odwrotnie.
- Indeksy na wszystkich FK używanych w joinach/filtrach.

---

## 7. Bezpieczeństwo
- Keycloak = OIDC provider. Backend waliduje JWT przez `issuer-uri` (pobiera JWKS sam).
- `SecurityConfig`: STATELESS, bez sesji, każdy request authenticated poza: health
  (`/actuator/health`,`/info`), `/api/auth/**`, `GET /api/public/**`, Swagger
  (`/swagger-ui/**`,`/swagger-ui.html`,`/v3/api-docs/**`), oraz **publiczny katalog bezosobowy**
  (bez kontekstu usera): `GET /api/sports/**`, `GET /api/competitions/counts`, `GET /api/fixtures/*`,
  `GET /api/fixtures/*/players`. CSRF off (API + JWT).
- **Reguła podziału auth**: endpoint jest chroniony ⇔ dotyka kontekstu usera (typ/grupy).
  Katalog (sporty/rozgrywki/liczniki/mecz/składy) = publiczny (szybszy, bez walidacji JWT).
  User-scoped = 401 bez tokenu: `GET /api/competitions/{id}/fixtures` (summary typu!),
  `PUT/GET /api/fixtures/{id}/prediction|my-prediction|prediction/result`, `GET /api/me/groups`.
  **PUŁAPKA matcherów**: `/api/fixtures/*` (1 segment, publiczny detal) NIE łapie
  `/api/fixtures/{id}/my-prediction` ani `.../prediction/result` (2 segmenty → authenticated).
  Zablokowane testem `SecurityRulesTest` (`webAppContextSetup` + `springSecurity()`).
  Autoryzacja rolami: brak endpointów admin/`@PreAuthorize` — chronione wymagają tylko *authenticated*.
- **`User` w bazie trzyma `externalId` (Keycloak `sub`), nie hasła.** Profil/punkty/
  ranking żyją u nas; Keycloak odpowiada tylko za „kto to jest".
- Mapowanie ról Keycloaka na uprawnienia → `config/KeycloakJwtAuthenticationConverter`
  (`realm_access.roles` → `ROLE_<UPPER>`), podpięty w `SecurityConfig` — ZROBIONE (§10b faza 3).

---

## 7a. Auth (model B — nasz backend fronts Keycloak) — ZROBIONE
Frontend gada **tylko z naszym API** (`/api/auth/*`); Keycloak jest schowany za backendem
i za interfejsem (`IdentityProvider`), więc wymienialny (§2a). Hasła nigdy u nas.

Moduł `com.typer.users.internal`:
- `domain/` — `User` (encja, tabela `users`; `externalId`=KC `sub`, `login`, `email`,
  `role` `UserGlobalRole`, `status` `UserStatus`, `points`, timestampy; factory
  `User.provision(...)`), `UserRepository` (`findByExternalId`, `existsByEmail/Login`).
- `identity/` — `IdentityProvider` (interfejs) + `NewIdentity`, `AuthTokens`; impl
  `identity/keycloak/KeycloakIdentityProvider` (Admin API + token endpoint przez
  `keycloakRestClient`), `KeycloakProperties`/`KeycloakClientConfig`,
  `KeycloakTokenResponse`; wyjątki `IdentityConflict`(409)/`InvalidCredentials`(401)/
  `IdentityProvider`(502).
- `AuthService` — orkiestracja; `web/` — `AuthController` (`POST /api/auth/register`
  201+auto-login, `/login`, `/refresh`), DTO (`RegisterRequest` z walidacją itd.),
  `AuthExceptionHandler` (odpowiedzi bez PII).

Flow `register`: `existsByEmail/Login` → `createUser` (KC Admin API, token service-account
przez client_credentials) → `save User` (provision, `externalId=sub`) → `authenticate`
(password grant) → tokeny. **Kompensacja**: gdy zapis do bazy padnie → `deleteUser` w KC.
**NIE `@Transactional`** — wywołania KC są zdalne, trzymamy je poza transakcją DB.

Keycloak — wymagana konfiguracja (realm `typer`, client `typer-backend`):
- **Client authentication: ON** (confidential) → secret do `KEYCLOAK_CLIENT_SECRET` w `.env`.
- **Direct access grants: ON** (password grant = `/login`).
- **Service accounts: ON** + rola `realm-management: manage-users` (Admin API = `/register`).
- **PUŁAPKA KC 26 — User Profile:** `firstName`/`lastName` są domyślnie *required* + akcja
  „Verify Profile" → user utworzony przez Admin API bez imienia/nazwiska dostaje przy
  password grancie `invalid_grant: "Account is not fully set up"`. **Fix (w realmie):**
  Realm settings → User profile → `firstName`/`lastName` → Required: OFF (albo Authentication
  → Required actions → „Verify Profile": OFF). Musi trafić do eksportu realmu (patrz §9).
- Config: blok `keycloak.*` w `application.yaml` (przez `${}`); w compose serwis `app`
  dostaje `KEYCLOAK_SERVER_URL=http://keycloak:8080` (adres w sieci Dockera!) + realm/
  client-id/secret.

Pułapki techniczne (Boot 4.1):
- **Dwa beany `RestClient`** (`apiFootballRestClient`, `keycloakRestClient`) — wstrzykuj
  **po nazwie pola = nazwie beana** (Lombok `@RequiredArgsConstructor` nie kopiuje
  `@Qualifier` na parametr konstruktora).
- **Boot 4.1 nie wystawia `RestClient.Builder`** do wstrzyknięcia w configach → buduj
  klienty statycznym `RestClient.builder()`.

Provisioning: explicit przy rejestracji — zrobiony. **JIT provisioning** — prymityw
`UsersApi.getOrProvision` + `JwtAuthenticationConverter` (role KC → authorities) ZROBIONE
(§10b faza 3); trigger „przy 1. requeście z ważnym JWT" wpina się w fazie 5 (adapter
`CurrentUserPort` w predictions).

Migracja: `V2__users.sql` (tabela `users`, unique na `external_id`/`login`/`email`).

OpenAPI/Swagger: **springdoc-openapi 2.8.6** (oficjalnie pod Boot 3, ale **zweryfikowane
testem kontekstu, że wstaje na Boot 4.1/Spring 7**). Spec generowana z kontrolerów;
UI: `/swagger-ui.html`, JSON: `/v3/api-docs`. `OpenApiConfig` ustawia tytuł/wersję **oraz
schemat bezpieczeństwa `bearer-jwt`** (HTTP bearer/JWT, globalny) → w Swaggerze jest przycisk
**Authorize** (wklejasz `accessToken` z `/api/auth/login`). Endpointy i DTO są **udokumentowane
adnotacjami springdoc** (`@Tag` per obszar: Auth/Sports/Competitions/Fixtures/Predictions/Groups,
`@Operation`, `@ApiResponse` dla 4xx/5xx, `@Parameter`, `@Schema` na rekordach). **Konwencja:
opisy po angielsku (§12 — tekst w kodzie), NIE Javadoc (zakaz komentarzy) — tylko adnotacje.**
Prod: wyłącz (`SPRINGDOC_API_DOCS_ENABLED=false`, `SPRINGDOC_SWAGGER_UI_ENABLED=false`
lub profil). Uwaga: katalog `http/` z requestami (auth + typing) jeszcze NIE istnieje
w repo — do dodania w fazie 7 (§10b).

---

## 8. Sekrety i dane wrażliwe
Trzy różne kategorie — nie mieszać:

**Sekrety aplikacji** (klucz API-Football, hasła do baz, client-secret Keycloaka,
klucz FCM):
- NIGDY w kodzie, w commitowanym `application.yml`, w `docker-compose.yml` z
  wartościami, ani w obrazie Dockera. `application.yml` czyta wszystko przez
  `${ZMIENNA}` — trzymaj tak.
- Dev: plik `.env` (szablon: `.env.example`), `.env` w `.gitignore`. Compose czyta
  go sam.
- Prod: menedżer sekretów hosta (AWS/GCP/Azure Secret Manager) lub Vault /
  Docker/K8s Secrets przy self-hosted. Ten sam obraz na dev i prod — różni się
  tylko źródło zmiennych środowiskowych.

**Hasła**: nie trzymamy żadnych. Tożsamość i hasła są w Keycloak; `User` ma tylko
`externalId`. (patrz sekcja 7)

**PII userów** (email, dateOfBirth, login) — siedzi w Postgresie, podlega RODO:
- Szyfrowanie at-rest na poziomie wolumenu/dysku bazy (zwykle przełącznik hostingu).
  Szyfrowanie kolumnowe tylko dla naprawdę wrażliwych pól — email/data urodzenia
  zwykle go nie wymagają.
- **Płatności (jeśli kiedyś wejdą): nie trzymać u siebie** — operator (Stripe/
  Przelewy24), dane kart nie dotykają naszej bazy.
- **Usunięcie konta = anonimizacja, nie twardy DELETE** — predykcje i punkty muszą
  przetrwać, żeby nie rozsypać rankingów. Zaprojektuj anonimizację usera.
- **Minimalizacja danych**: zbieraj tylko to, co potrzebne. Jeśli `dateOfBirth`
  służy tylko weryfikacji wieku — rozważ flagę „18+" zamiast pełnej daty.
- **Logi: zero PII i zero tokenów.** Przy structured logging ustaw maskowanie
  emaili/tokenów od startu — wyciek przez logi jest częsty.

---

## 9. Infra (docker-compose)
Serwisy: `app` (8080), `postgres` (5432), `redis` (6379), `keycloak` (8081 — bo 8080
zajmuje app), `kc-postgres` (osobna baza dla Keycloaka), `api-football-mock` (8090).
Sekrety/klucze przez `.env` (`API_FOOTBALL_KEY`, hasła) — NIE commituj.

**Mock API-Football** (`mock-api-football/`, pełny opis w jego README): lokalny,
deterministyczny symulator API-Football v3 (Node, zero zależności, bez bazy — świat
= funkcja `(seed, czas)`). 2 ligi (1001/1002) × 10 drużyn, sezony = rok kalendarzowy
(bieżący + poprzedni), mecz w lidze co `MOCK_CYCLE_MINUTES` (domyślnie 120 min, ligi
przesunięte o pół cyklu → ~2 mecze zawsze live, progresują w czasie rzeczywistym;
wynik/eventy/tabele spójne). Przełączenie backendu na mock w `.env`:
`API_FOOTBALL_BASE_URL=http://api-football-mock:8080` + dowolny niepusty
`API_FOOTBALL_KEY` (z hosta: `http://localhost:8090`). Klucz `force-429` wymusza
HTTP 429 (test `ApiFootballRateLimitException`).

Komendy:
```
cp .env.example .env      # uzupełnij API_FOOTBALL_KEY, hasła, KEYCLOAK_CLIENT_SECRET
docker compose up -d --build
./gradlew bootJar
./gradlew test            # w tym test granic modułów (Spring Modulith)
```

**Seed dev grup** (`dev/seed-dev-groups.sql`, POZA classpath Flyway): membership wymaga
userów sprovisionowanych w runtime, więc Flyway tego nie zna. Rerunnable (`ON CONFLICT DO
NOTHING`). Odpal po starcie stacku i po zarejestrowaniu userów:
```
docker compose exec -T postgres psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" < dev/seed-dev-groups.sql
```

**Realm Keycloaka — auto-import WPIĘTY.** `keycloak` startuje `start-dev --import-realm`
z montażem `./keycloak/realm → /opt/keycloak/data/import:ro`. Na świeżym `kc-postgres`
importuje każdy `*.json` z tego katalogu (pomija, gdy realm już istnieje). `keycloak/realm/*.json`
zostaje w `.gitignore` (zawiera secret + **prywatne klucze podpisujące**) — plik realmu
przekazuje się **poza gitem** (bezpośrednio), nie commituje.

Eksport aktualnego stanu realmu — **`--users realm_file`, NIE `--users skip`**:
```
docker exec typer-keycloak /opt/keycloak/bin/kc.sh export --dir /tmp/export --realm typer --users realm_file
docker cp typer-keycloak:/tmp/export/typer-realm.json ./keycloak/realm/typer-realm.json
```
Łapie client `typer-backend` (+ secret), jego flagi i **User Profile firstName/lastName Required OFF**.
**PUŁAPKA `--users skip`:** rola service-accountu (`realm-management: manage-users`, potrzebna do
Admin API w `/register`) jest zapięta na userze `service-account-typer-backend` — `--users skip`
go pomija → po imporcie `register` daje **502 / „user creation failed 403 FORBIDDEN"**. Dlatego
`--users realm_file`; potem w JSON-ie w tablicy `"users"` **zostaw tylko** wpis z
`"serviceAccountClientId": "typer-backend"` (skasuj testowych userów) — service-account z rolą
odtworzy się przy imporcie.

**Setup kolegi od zera** (pliki `.env` + `typer-realm.json` dostaje bezpośrednio, nie z gita):
1. `git clone`, wrzuca otrzymany `.env` do roota i `typer-realm.json` do `keycloak/realm/`,
2. `docker compose up -d --build`. Realm+client+secret stawiają się same; `.env` ma ten sam
   `KEYCLOAK_CLIENT_SECRET` co secret w JSON-ie (oba z działającego setupu nadawcy) → zgodne.
   Uwaga: JSON musi być na miejscu PRZED pierwszym startem; jeśli `kc-postgres` już istniał →
   `docker compose down -v` (import wchodzi tylko na świeżą bazę). Klucze można zostawić
   (share prywatny, dev) albo wyciąć blok `"components"` (KC wygeneruje świeże) jeśli plik może wyciec.

Swagger UI: http://localhost:8080/swagger-ui.html (patrz §7a).

---

## 10. Stan obecny vs TODO
Jest: docker-compose (z env Keycloaka dla `app`), Dockerfile, struktura modułów
(package-info), klasa główna, `application.yaml`, SecurityConfig, `build.gradle`
z zależnościami (+ springdoc), Flyway V1 (`event_publication`) + **V2 (`users`)**,
test granic modułów + generacja PlantUML, test kontekstu na Testcontainers.
- **Rdzeń klienta API-Football + komplet DTO (22 endpointy)** — patrz §10a.
- **Moduł `users` — auth model B (register/login/refresh) + Swagger** — patrz §7a.
- **Mock API-Football** (`mock-api-football/`, serwis w composie na 8090) — patrz §9.
- **Rdzeń typowania — FAZY 1–6 ZROBIONE (cały rdzeń meczowy)** (shared, `V3__football.sql`,
  football domena/sync/web; `users.UsersApi` + `JwtAuthenticationConverter`; `V4__game.sql`
  + `groups` read-model; predictions: `PUT prediction` + `my-prediction` + lista
  `GET /api/competitions/{id}/fixtures` + `GET .../prediction/result`; `V5` + dual scoring:
  moduł `scoring` [`ResolutionEngine`/listener eventów] + `PredictionScoringApi` +
  `UserPointsRecalculatedEvent` + listener punktów w `users`) — pełny stan faz w §10b.
  **Cały `./gradlew test` zielony łącznie z E2E scoringu i `contextLoads` (Testcontainers)
  — schemat V1–V5 + `validate` + rozliczanie meczu end-to-end zweryfikowane.**

Uwaga wersjonowania Flyway: **`V2` zajęte przez `users`**, **`V3` zajęte przez `football`**,
**`V4` zajęte przez `game`** (`V4__game.sql` = point_rulesets/groups/group_members/
group_leagues/user_predictions). Dalej wg planu: **`V5__users_points_sync.sql`** (kolumna
`points_calculated_at`).

**NAJBLIŻSZY BLOKER:** auto-login po rejestracji zwraca 401 (`"Account is not fully
set up"`), dopóki w realmie `typer` nie odznaczysz *Required* na `firstName`/`lastName`
(User Profile) — patrz PUŁAPKA KC 26 w §7a. Bez tego `register`/`login` nie wydają tokenów.

Do zrobienia (kolejność sugerowana):
1. **Realm `typer`: `firstName`/`lastName` → Required OFF** (odblokowuje auto-login),
   potem re-export realmu → `keycloak/realm` → `--import-realm` w compose (§9).
2. **Faza 7 rdzenia typowania (szlif)** — patrz §10b (fazy 1–6 ZROBIONE; zostaje `http/typing.http`
   z requestami E2E). Rdzeń meczowy funkcjonalnie kompletny.
3. Leaderboardy na Redis sorted sets (po rdzeniu typowania).
4. FCM device tokens w `notifications`.
5. Poza zakresem rdzenia (kolejne podejścia): rynki długoterminowe, zakładki
   Forma/Składy/Statystyki, player-picker dane pod search.

---

## 10b. Rdzeń typowania (strona „Typowanie") — plan i stan faz
Wymagania: `typowanie_opis_techniczny.md`. Zatwierdzony plan implementacji (2026-07-05):
`C:\Users\karol\.claude\plans\swift-snuggling-valley.md`. Zakres MVP: **rdzeń meczowy**
(bez rynków sezonowych, bez Forma/Składy/Statystyki, bez leaderboardów); grupy jako
minimalny read-model (bez tworzenia/dołączania).

Kluczowe decyzje architektoniczne (podjęte, nie podważaj):
- Referencje między modułami po **`apiId` football** (`user_predictions.fixture_api_id`,
  `group_leagues.league_api_id`, ścieżki REST) — zero cross-module FK (§2a.1).
- **Zdarzenia chude** w `com.typer.shared.events` (`fixtureApiId` + `occurredAt`):
  `FixtureFinishedEvent`, `FixtureResultCorrectedEvent`, `FixtureCancelledEvent`,
  `UserPointsRecalculatedEvent(userId, totalPoints, calculatedAt)`. Konsument dociąga
  aktualną prawdę przez własny port — idempotencja + odporność na kolejność.
- Enumy gry w `com.typer.shared.game`: `BetType` (EXACT_SCORE/SCORER/ASSIST/CARDS),
  `PredictionOutcome` (EXACT_HIT/WINNER_HIT/HIT/MISS/VOID), `CardsBucket`, `PredictionScope`.
- **Predykcja bez kolumny statusu** — stan pochodny (saved = wiersz istnieje,
  locked = now ≥ kickoff, resolved/void = kolumny `result`/`outcome`).
- **Scoring nie pisze po tabeli predictions** — woła `PredictionScoringApi.applyOutcomes(...)`;
  predictions persystuje i publikuje event punktowy.
- `users` aktualizuje `User.points` z eventu **totalem absolutnym** z wartownikiem
  `points_calculated_at` (aplikuj tylko nowsze).
- Parametr `date` (liczniki/listy) interpretowany w strefie `app.display-zone`
  (default `Europe/Warsaw`).
- Endpoint złożonej listy meczów (`GET /api/competitions/{id}/fixtures` z summary typów)
  mieszka w **predictions** (port `FixturePort` → `FootballApi`).

Stan faz:
1. **✅ ZROBIONA** — `shared` (enumy + eventy), `V3__football.sql` (leagues/seasons/teams/
   players/fixtures/fixture_events; `fulltime_home/away` do rozliczeń AET/PEN), football:
   encje+repo (`internal/domain`), `SquadDto` (`/players/squads`), gatewaye
   (`internal/gateway`: League/Team/Squad/Fixture), mappery (`internal/mapper`), sync
   (`internal/sync`): `ReferenceSyncService` (bootstrap na ApplicationReady + cron 4:00),
   `FixtureWindowSyncService` (co 15 min, okno -1/+7 dni, sweep korekt w oknie
   `football.sync.correction-window`), `LiveFixtureSyncService` (co 60 s, batch ids po 20),
   `ResultSignatureCalculator` (SHA-256: gole + gole-strzelcy/asysty + liczba kartek),
   `FixtureSyncWriter` (przejścia: FINISHED → announce+event; zmiana sygnatury → corrected;
   CANC → cancelled; eventy meczu delete+reinsert), `FootballApi` + `FootballApiImpl`
   (competitions/counts/fixtures/fixture/fixtureSquads/resultSnapshot; snapshot: karny
   liczy się, samobój/niestrzelony karny nie). Config w `application.yaml`: `football.sync.*`
   (`FOOTBALL_SYNC_ENABLED`, `FOOTBALL_SYNC_LEAGUES` default 1001,1002 = mock,
   `FOOTBALL_SYNC_CORRECTION_WINDOW`) + `app.display-zone`. Testy: `FixtureStatusTest`,
   `MapperSamplesTest` (próbki JSON w `src/test/resources/apifootball/`),
   `ResultSignatureCalculatorTest`, `FixtureSyncWriterTest`; w teście kontekstu
   `football.sync.enabled=false`. Granice modułów zielone.
2. **✅ ZROBIONA** — warstwa web `football` (`internal/web/`, wszystko package-private):
   `SportController` (GET `/api/sports` = statyczna lista, na razie tylko `football` aktywny;
   GET `/api/sports/{id}/competitions` → `FootballApi.competitions()`, nieznany sport → 404
   przez `SportNotFoundException`), `CompetitionController` (GET `/api/competitions/counts?date=`
   z `@DateTimeFormat(iso=DATE)` → `fixtureCounts`), `FixtureController` (GET `/api/fixtures/{id}`
   → `FixtureDetailView` z `lockTime=kickoffAt`, brak → 404 `FixtureNotFoundException`;
   GET `/api/fixtures/{id}/players` = walidacja istnienia meczu, potem `fixtureSquads`
   z rankingiem kandydatów: output=gole+asysty malejąco, fallback pozycja
   ATT→MID→DEF→GK, potem numer). DTO web: `SportView`, `FixtureDetailView`. `FootballApi`
   bez zmian (ranking to sort w warstwie web). **Uwaga Jackson 3:** Boot 4.1 ma główny
   databind `tools.jackson:jackson-databind` (Jackson 2 tylko tranzytywnie) → w testach
   MockMvc używaj `JacksonJsonHttpMessageConverter` (nie przestarzałego `MappingJackson2…`);
   Jackson 3 domyślnie serializuje daty jako ISO-8601 (nie trzeba wyłączać timestampów).
   Testy: `SportControllerTest`/`CompetitionControllerTest`/`FixtureControllerTest`
   (standalone MockMvc + `@RestControllerAdvice`, bez kontekstu Springa). Granice zielone.
   **Endpoint `/api/competitions/{id}/fixtures?date=` NIE tu** — to faza 5 (predictions).
3. **✅ ZROBIONA** — publiczne API modułu `users`: `com.typer.users.UsersApi`
   (`getOrProvision(externalId, login, email)`) + `UserView(id UUID, externalId, login)`
   (bez email — minimalizacja PII §8); impl `internal/UsersApiImpl` (`@Service`,
   `@Transactional`): find-by-externalId → mapuj, else `User.provision` + save (to jest
   JIT provisioning). **Idempotentne na wyścig**: `DataIntegrityViolationException`
   (unique `external_id`) → re-fetch. `JwtAuthenticationConverter` (§7/§10 pkt 3):
   `config/KeycloakJwtAuthenticationConverter` (`realm_access.roles` → `ROLE_<UPPER>`,
   principal = `sub`), podpięty w `SecurityConfig` (`jwt.jwtAuthenticationConverter`).
   Testy: `UsersApiImplTest` (find/provision/wyścig), `KeycloakJwtAuthenticationConverterTest`.
   **Trigger JIT „przy 1. requeście"** dołączy w fazie 5 (adapter `CurrentUserPort`
   w predictions czyta claims JWT i woła `UsersApi`).
4. **✅ ZROBIONA** — `V4__game.sql`: `point_rulesets` (+ seed default `...0001` 3/1/1/1/1/5,
   `odd_multiplier`/`odds_bookmaker_api_id` NULL forward-compat; partial unique na `is_default`),
   `groups`, `group_members` (`UNIQUE(group_id,user_id)`, `role`), `group_leagues`
   (`league_api_id`, `UNIQUE(group_id,league_api_id)`), `user_predictions` (partial unique
   fixture/season + CHECK scope/typ z §6; `odd_snapshot` NULL — encja dopiero w fazie 5).
   Moduł `groups`: publiczne `GroupsApi` (`userGroups`/`groupsForUserAndLeague`/`defaultRuleset`)
   + rekordy `GroupInfo`/`GroupWithRuleset`/`RulesetPoints.pointsFor(BetType,PredictionOutcome)`;
   `internal/domain` (`Group`/`GroupMember`/`GroupLeague`/`PointRuleset`/`MemberRole` +
   `GroupRepository` JPQL po member/league, `PointRulesetRepository.findDefault`); fallback
   rulesetu na default (gdy `ruleset_id` NULL) liczony **w serwisie** (unit-testowalny bez DB);
   `internal/web/MeGroupsController` (`GET /api/me/groups`); `internal/port/CurrentUserPort`
   + `adapter/JwtCurrentUserAdapter` (czyta `sub`/`preferred_username`/`email` z JWT → `UsersApi`
   = **trigger JIT z §7a**). package-info `groups` → {shared, users}. `dev/seed-dev-groups.sql`
   (poza classpath Flyway, rerunnable `ON CONFLICT DO NOTHING`: ruleset „Double points",
   grupy „Ekipa z pracy"/„Studia", membership `INSERT…SELECT FROM users`). §11 własność grupy:
   przyjęto **`group_members.role`** (bez `owner_id`). Testy: `RulesetPointsTest`,
   `GroupsApiImplTest`, `MeGroupsControllerTest`, `JwtCurrentUserAdapterTest`. **Uwaga:**
   `groups` = poprawna nazwa tabeli w Postgresie (`GROUPS` nie jest słowem zarezerwowanym,
   w odróżnieniu od `GROUP`).
5. **✅ ZROBIONA (5a + 5b)** (dzielona na dwa podejścia ze względu na budżet tokenów).
   **5a**: encja `UserPrediction` (`internal/domain`, fabryki per typ + mutatory pod upsert,
   `result` `PENDING`, assigned UUID jak `User`) + `UserPredictionRepository`
   (`findByUserIdAndFixtureApiId`); porty z **lokalnymi rekordami** (`FixturePort.FixtureView`
   = `apiId/leagueApiId/kickoffAt/upcoming`, NIE `FixtureInfo`; `GroupContextPort.GroupRef`;
   `CurrentUserPort`) + adaptery (`FootballFixtureAdapter`/`GroupsContextAdapter`/
   `JwtCurrentUserAdapter` = trigger JIT); `PredictionCommandService` (`PUT /api/fixtures/{id}/prediction`:
   404 gdy brak / 409 gdy `!upcoming || now>=kickoff` **lub wyścig na partial-unique**
   (`DataIntegrityViolationException`→409 w handlerze, komunikat stały) / 422 gdy strzelec-asysta
   spoza squadów; **full-replace** EXACT_SCORE + upsert/delete bonusów w jednej `@Transactional`);
   `PredictionQueryService` (`GET .../my-prediction`, zawsze 200 poza 404 na brak fixture,
   `locked` liczone z `Clock`); `web` (`PredictionController`, `SavePredictionRequest` z jakarta
   `@Valid`→400, `PredictionExceptionHandler`+`ApiError`). Bean `Clock` w `config/ClockConfig`
   (testowalny deadline). package-info `predictions` → {shared, football, groups, users}.
   Testy: `PredictionCommandServiceTest`/`PredictionQueryServiceTest`/`PredictionControllerTest`.
   **5b**: złożona lista `GET /api/competitions/{competitionId}/fixtures?date=&status=&groupId=`
   (D9) w `predictions` — port rozszerzony o `FixturePort.listFixtures` (+ lokalny enum
   `FixtureState`, rekord `FixtureListItem`/`TeamRef`) mapowany z `FootballApi.fixtures`;
   `UserPredictionRepository.findByUserIdAndFixtureApiIdIn`; `PredictionQueryService.competitionFixtures`
   składa kartę `CompetitionFixture` (dane meczu + `Summary` typu: `betsPlaced`/`betsTotal=4`/
   `exactScoreLabel`/`resolved`/`points`); filtr `FixtureFilter` (ALL/TO_PREDICT/LIVE/PLACED/RESOLVED,
   semantyka z D9: TO_PREDICT=UPCOMING∧now<kickoff∧betsPlaced=0, PLACED=betsPlaced>0∧nie po meczu,
   RESOLVED=FINISHED|CANCELLED); `groupId` → zwraca puste, gdy liga nie należy do grup usera
   (przez `GroupContextPort`). `CompetitionFixturesController`. Testy: `CompetitionFixturesQueryTest`
   (wszystkie filtry + groupId), `CompetitionFixturesControllerTest`.
   **Cały pakiet zielony z `contextLoads()`** (Docker wstał): Flyway V1–V4 + `ddl-auto: validate`
   wszystkich encji + JPQL potwierdzone na realnym Postgresie.
   **PUŁAPKI (dla fazy 6):** (a) dwa `@Component` o tej samej nazwie klasy w różnych
   modułach (tu `JwtCurrentUserAdapter` w groups+predictions) → kolizja domyślnej nazwy beana
   `ConflictingBeanDefinitionException` → nadaj jawne nazwy (`@Component("...")`); łapie to
   `contextLoads` PRZED Dockerem. (b) Spring 7: `HttpStatus.UNPROCESSABLE_ENTITY` i
   `status().isUnprocessableEntity()` **deprecated** → `UNPROCESSABLE_CONTENT` /
   `isUnprocessableContent()` (RFC 9110). `PredictionScoringApi` (dla scoring) też dochodzi w fazie 6.
6. **✅ ZROBIONA (6a + 6b)** (dzielona na dwa podejścia ze względu na budżet tokenów).
   **6a**: `V5__users_points_sync.sql` (`users.points_calculated_at TIMESTAMPTZ`); predictions
   publiczne `PredictionScoringApi` (`findMatchPredictions` → `PredictionToScore`;
   `applyOutcomes(fixtureApiId, List<BetOutcome>)`) + `PredictionScoringApiImpl` (nadpisuje
   `outcome`/`result`/`globalPoints` na encjach danego fixture, potem per user
   `sumGlobalPointsByUserId` → publikuje `UserPointsRecalculatedEvent` totalem absolutnym;
   re-runnable; `result` z outcome: VOID→VOID, MISS→LOST, EXACT/WINNER/HIT→WON); repo +
   `findByFixtureApiId`/`sumGlobalPointsByUserId`; `UserPrediction.applyScoring`. users:
   `User.pointsCalculatedAt` + `applyPoints`, `PointsSyncListener` (`@ApplicationModuleListener`
   z `org.springframework.modulith.events`, **wartownik**: aplikuj tylko gdy `calculatedAt`
   ściśle nowszy). Testy: `PredictionScoringApiImplTest` (apply + per-user total + rerunnable),
   `PointsSyncListenerTest` (świeży/nowszy/starszy). Pełny pakiet zielony z `contextLoads`
   (V5 + kolumna na realnym Postgresie).
   **6b**: moduł `scoring` (`FixtureResolutionListener` `@ApplicationModuleListener` na 3 eventach
   fixture → `ScoringService.rescore` [FINISHED] / `voidFixture` [CANCELLED]; `ResolutionEngine`
   czysta logika: EXACT_HIT/WINNER_HIT[po znaku]/MISS, SCORER/ASSIST z setów snapshotu, kartki
   `CardsBucket.fromTotalCards`, `globalPoints=defaultRuleset.pointsFor`; porty
   `FootballResultsPort`[`MatchResult` lokalny]/`PredictionsPort`/`RulesetPort` + adaptery;
   `rescore` idempotentny [snapshot musi być FINISHED, inaczej log+skip]). predictions:
   `GET /api/fixtures/{id}/prediction/result` (`PredictionQueryService.predictionResult`,
   na odczyt: 404 dopóki nierozliczone `PredictionResultNotReadyException`; bety
   [type/predicted/hit/points], `totalGlobalPoints`, `pointsPerGroup` = per grupa
   `ruleset.pointsFor(type,outcome)` przez `GroupContextPort.scoringGroups`; `FixturePort.fixtureOutcome`
   po actual score). package-info `scoring` → {shared, predictions, football, groups}. Testy:
   `ResolutionEngineTest`, `ScoringServiceTest`, `PredictionResultQueryTest`, **`ScoringIntegrationTest`
   E2E** (`@SpringBootTest`+Testcontainers+`@Sql` seed zakończonego meczu → `rescore` → asercje
   `result/outcome/global_points` JdbcTemplate; `TestcontainersConfiguration` upubliczniony).
   **Cały `./gradlew test` zielony łącznie z E2E i `contextLoads`.**
7. Szlif: `http/typing.http`, aktualizacja tego pliku po każdej fazie.

Zmiany w package-info przy kolejnych fazach: `predictions` → {shared, football, groups,
users}; `scoring` → {shared, predictions, football, groups}; `groups` → {shared, users}.

---

## 10a. Warstwa klienta API-Football (konwencje — TRZYMAJ SIĘ ich)
Wszystko w `com.typer.football.internal.client` (niewidoczne dla innych modułów).

Warstwy: **API JSON → DTO → mapper → encja JPA**. Żelazna zasada: **DTO ≠ encja.**
DTO odwzorowuje brzydki kształt API (nullable, snake_case), encja to nasz czysty
model (§4). Nigdy nie używaj DTO jako encji.

Struktura pakietu:
- `ApiFootballClient` (rdzeń transportu, publiczny), `ApiResponse<T>`, `Paging` — w korzeniu.
- `config/` — `ApiFootballClientConfig` (bean `RestClient` na JDK `HttpClient`,
  nagłówek `x-apisports-key`, timeouty), `ApiFootballProperties` (`apifootball.*`),
  `ApiFootballLoggingInterceptor` (loguje rate-limit, NIGDY klucza).
- `exception/` — `ApiFootballException`, `ApiFootballRateLimitException` (429).
- `dto/<zasób>/` — DTO per zasób; `dto/common/` — współdzielone refy (`TeamRef`,
  `LeagueRef`, `PlayerRef`, `VenueDto`, `GoalsDto`, `ScoreDto`, `BirthDto`).

Reguły DTO (pod pułapki API i scoring §5/§6):
- **`odd` zostaje `String`** w DTO → `BigDecimal` dopiero w mapperze (nigdy float/double).
- **`value` w oddsach i `fixtures/statistics` = `Object`** (raz liczba, raz string, raz null).
- `@JsonIgnoreProperties(ignoreUnknown = true)` na każdym rekordzie.
- Pole JSON `for` (słowo kluczowe Javy) → `@JsonProperty("for")` **na komponencie
  rekordu** (nie jawny konstruktor — Sonar S6207). Daty: `OffsetDateTime`/`LocalDate`.
- Kształty specyficzne dla zasobu = rekordy zagnieżdżone; powtarzalne kubełki
  (minuty, over/under) jako `Map<String, …>`.
- Każdy nowy zasób = nowy gateway, który zna swój `path` + parametry i woła
  `ApiFootballClient.get(path, query, ParameterizedTypeReference<ApiResponse<…>>)`.

---

## 11. OTWARTE DECYZJE (dopytaj usera przed implementacją)
- **Shared-prediction**: przyjęto, że typ jest jeden i wspólny dla wszystkich grup.
  Jeśli user chce typy niezależne per grupa — wraca `groupId` na `UserPrediction`
  i temat farmingu do osobnego rozwiązania.
- **`Achievement.rewardPoints`** wpada do `points` (ranking) czy `currency`?
- **Właściciel grupy**: kanoniczne jest `Group.ownerId` czy `MemberRole.OWNER`?
  (teraz są oba — ustal jedno źródło prawdy).

---

## 12. Styl pracy z tym repo
- **ŻADNYCH komentarzy w kodzie** — zero `//`, `/* */`, `/** */`. Kod ma być
  samoopisowy. Tekst nieunikniony w kodzie (logi, komunikaty wyjątków, identyfikatory,
  nazwy testów) → po angielsku. Proza/dokumentacja/`CLAUDE.md` → po polsku.
- Trzymaj kod w odpowiednim module; nie przeciekaj logiki do `shared`.
- Nowy schemat = nowa migracja Flyway (nie edytuj już zaaplikowanych).
- Każda zmiana w modelu pieniędzy/kursów → sprawdź, czy to `BigDecimal`/`NUMERIC`.
- Po zmianach uruchom `./gradlew test` — pilnuje też granic modułów.

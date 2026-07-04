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
- Punkty bazują na **kursach**: `points = round(oddSnapshot * oddMultiplier)`.
  Przykład: kurs 1.5, multiplier 100 → 150 pkt. Tylko gdy `result = WON`.
- **`oddSnapshot` jest ZAMRAŻANY w momencie typowania** i zapisywany na
  `UserPrediction`. Kursy płyną w czasie — NIGDY nie licz punktów z aktualnego
  `Odds` po meczu.
- **Jedna predykcja na `(user, mecz/sezon, type)` — NIE per grupa** (shared
  prediction). To rozwiązuje farming: globalny wynik liczony raz.
- **Dual scoring:**
  - `globalPoints` — wg domyślnego `PointRuleset` (zasady założycieli,
    `isDefault = true`). Liczone RAZ, zapisywane na predykcji, zasila `User.points`
    → `UserRank`.
  - punkty grupowe — wyliczane **na odczyt** z `oddSnapshot * ruleset_grupy.oddMultiplier`
    (lub stały fallback). NIE zapisywane w MVP (materializacja później).
- **Rynki bez kursu** (dokładny wynik, strzelec, król strzelców, zwycięzca ligi)
  → stałe punkty z rulesetu (`exactScorePoints`, `scorerPoints`, ...).
- `Group.rulesetId` null → leci na ruleset `isDefault`.
- **`oddsBookmakerId`** w rulesecie wskazuje, z którego bukmachera bierzemy kurs
  do scoringu (różni mają różne kursy — musi być jeden kanoniczny).

**Rozliczanie (`scoring`) MUSI być idempotentne** — mecz może rozliczyć się tylko
raz, nawet gdy job poleci dwa razy. I odporne na korekty wyniku (VAR, walkower):
zmiana wyniku po fakcie ma przeliczyć punkty i skorygować rankingi.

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
  (`/swagger-ui/**`,`/swagger-ui.html`,`/v3/api-docs/**`). CSRF off (API + JWT).
- **`User` w bazie trzyma `externalId` (Keycloak `sub`), nie hasła.** Profil/punkty/
  ranking żyją u nas; Keycloak odpowiada tylko za „kto to jest".
- Mapowanie ról Keycloaka na uprawnienia → osobny `JwtAuthenticationConverter` (do dorobienia).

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

Provisioning: explicit przy rejestracji — zrobiony. **JIT fallback** (User przy 1. requeście
z ważnym JWT) + `JwtAuthenticationConverter` (role KC → authorities) — TODO (§7).

Migracja: `V2__users.sql` (tabela `users`, unique na `external_id`/`login`/`email`).

OpenAPI/Swagger: **springdoc-openapi 2.8.6** (oficjalnie pod Boot 3, ale **zweryfikowane
testem kontekstu, że wstaje na Boot 4.1/Spring 7**). Spec generowana z kontrolerów;
UI: `/swagger-ui.html`, JSON: `/v3/api-docs`. `OpenApiConfig` ustawia tytuł/wersję.
Prod: wyłącz (`SPRINGDOC_API_DOCS_ENABLED=false`, `SPRINGDOC_SWAGGER_UI_ENABLED=false`
lub profil). Bonus: `http/auth.http` — requesty do odpalenia w IntelliJ.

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

**Realm Keycloaka nie jest jeszcze automatyczny.** `keycloak` startuje `start-dev` bez
importu → domyślnie tylko realm `master`. Realm `typer` + client `typer-backend` na razie
zakłada się **ręcznie w konsoli** (http://localhost:8081, admin/`KEYCLOAK_ADMIN_PASSWORD`) —
wymagania w §7a. Eksport realmu (zawiera secret + **prywatne klucze podpisujące** →
`keycloak/realm/*.json` jest w `.gitignore`, NIE commituj surowego eksportu):
```
docker exec typer-keycloak /opt/keycloak/bin/kc.sh export --dir /tmp/export --realm typer
docker cp typer-keycloak:/tmp/export/typer-realm.json ./keycloak/realm/typer-realm.json
```
TODO: podmienić `command` na `start-dev --import-realm` + montaż `keycloak/realm` (po
zsanityzowaniu kluczy) — wtedy realm stawia się sam.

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

Uwaga wersjonowania Flyway: **`V2` zajęte przez `users`**; pełny DDL football/game
idzie jako **`V3__schema.sql`** (nie `V2`).

**NAJBLIŻSZY BLOKER:** auto-login po rejestracji zwraca 401 (`"Account is not fully
set up"`), dopóki w realmie `typer` nie odznaczysz *Required* na `firstName`/`lastName`
(User Profile) — patrz PUŁAPKA KC 26 w §7a. Bez tego `register`/`login` nie wydają tokenów.

Do zrobienia (kolejność sugerowana):
1. **Realm `typer`: `firstName`/`lastName` → Required OFF** (odblokowuje auto-login),
   potem re-export realmu → `keycloak/realm` → `--import-realm` w compose (§9).
2. `JwtAuthenticationConverter` (role KC → authorities) + **JIT provisioning** usera.
3. DDL ze schematu UML → **`V3__schema.sql`** (z unique/partial/CHECK z sekcji 6).
4. Encje JPA + repozytoria per moduł.
5. Klient API-Football w `football`: ~~rdzeń transportu + DTO~~ zrobione; zostają
   **gatewaye per zasób** (`FixtureApiClient`…), **mappery DTO→encja**, **scheduler
   syncu** (uwaga na limity API → cache). Test parsujący próbki z `api.txt` — TODO.
6. Flow typowania w `predictions` (deadline = start meczu, zamrożenie `oddSnapshot`).
7. Rozliczanie w `scoring` (idempotentne, na zdarzeniach z `football`).
8. Leaderboardy na Redis sorted sets.
9. FCM device tokens w `notifications`.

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

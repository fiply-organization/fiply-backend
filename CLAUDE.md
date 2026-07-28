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
| `users`         | profil, rangi, osiągnięcia, ulubione. Tożsamość passwordless: `user_identities` (Apple/Google/EMAIL) + tokeny wydawane u nas (§7a). |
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
- **Auth passwordless** (Apple/Google/kod e-mail 6 cyfr) — backend **sam wystawia i waliduje JWT** (§7a),
  brak zewnętrznego IdP. Mail (kod logowania): dev Mailpit, prod Amazon SES SMTP
- Docker Compose (cała infra lokalnie)

---

## 4. Model domeny (skrót — pełny w `db-uml.txt`)
**FOOTBALL (sync z API, upsert po `apiId`):** Country, League, Season, Venue,
Team, Player, Fixture, FixtureEvent, FixtureStatistic, Standing, TeamStatistics,
PlayerStatistics, Injury, Transfer, Odds, Bookmaker, ApiPrediction (**już NIE post-MVP** — decyzja usera 2026-07-28, zakładka „Forma" go używa; tabela `fixture_predictions`, §10b faza 3).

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
- **Backend jest własnym wystawcą tokenów** (self-issued), NIE resource serverem cudzego IdP.
  Access = podpisany **JWT RS256** (`JwtKeyConfig`: `JwtEncoder`+`JwtDecoder` z pary RSA — PEM
  z sekretu na prodzie, efemeryczny keypair w dev). Resource server sam bierze nasz `JwtDecoder`
  (Boot backoff `@ConditionalOnMissingBean`), waliduje podpis + `iss` (`app.auth.issuer`).
- `SecurityConfig`: STATELESS, bez sesji, każdy request authenticated poza: health
  (`/actuator/health`,`/info`), `/api/auth/**`, `GET /api/public/**`, Swagger
  (`/swagger-ui/**`,`/swagger-ui.html`,`/v3/api-docs/**`), oraz **publiczny katalog bezosobowy**
  (bez kontekstu usera): `GET /api/sports/**`, `GET /api/competitions/counts`, `GET /api/fixtures/*`,
  `GET /api/fixtures/*/players`, `GET /api/fixtures/*/events`. CSRF off (API + JWT).
- **Reguła podziału auth**: endpoint jest chroniony ⇔ dotyka kontekstu usera (typ/grupy).
  Katalog (sporty/rozgrywki/liczniki/mecz/składy) = publiczny (szybszy, bez walidacji JWT).
  User-scoped = 401 bez tokenu: `GET /api/competitions/{id}/fixtures` (summary typu!),
  `PUT/GET /api/fixtures/{id}/prediction|my-prediction|prediction/result`, `GET /api/me/groups`.
  **PUŁAPKA matcherów**: `/api/fixtures/*` (1 segment, publiczny detal) NIE łapie
  `/api/fixtures/{id}/my-prediction` ani `.../prediction/result` (2 segmenty → authenticated).
  Zablokowane testem `SecurityRulesTest` (`webAppContextSetup` + `springSecurity()`).
  Autoryzacja rolami: brak endpointów admin/`@PreAuthorize` — chronione wymagają tylko *authenticated*.
- **`User` w bazie NIE trzyma haseł ani `external_id`.** `sub` naszego JWT = `users.id` (UUID);
  federowane tożsamości (Google/Apple/EMAIL) w tabeli `user_identities`. Profil/punkty/ranking u nas.
- Role z claimu `roles` → `config/AppJwtAuthenticationConverter` (`roles` → `ROLE_<UPPER>`,
  principal = `sub`), podpięty w `SecurityConfig`. Brak endpointów admin/`@PreAuthorize` —
  chronione = tylko *authenticated*.

---

## 7a. Auth (passwordless — nasz backend wystawia tokeny) — ZROBIONE
**DECYZJA (2026-07-18): Keycloak USUNIĘTY.** Logowanie/rejestracja = 3 metody passwordless
(Apple, Google, **kod e-mail 6-cyfrowy**) na jednym ekranie („Kontynuuj z Apple / Google / e-mailem").
Backend jest **własnym wystawcą tokenów**; hasła nigdy u nas. Pełny plan/decyzje: **`auth-plan.md`** w repo.

Model: frontend robi natywne logowanie i posyła do NAS `id_token` (Apple/Google) albo email +
6-cyfrowy kod; backend weryfikuje i wydaje **własne** tokeny (access JWT RS256 + opaque refresh).
Frontend gada tylko z `/api/auth/*`.

Moduł `com.typer.users.internal`:
- `domain/` — `User` (tabela `users`; `id`=principal, `login` auto-generowany, `email`, `role`,
  `status`, `points`; `User.provision(login,email)`), `UserIdentity` (`user_identities`:
  `provider`/`subject`/`email`, `UNIQUE(provider,subject)`), `RefreshToken` (`refresh_tokens`:
  hash+`revoked_at`/`rotated_to`), `EmailLoginCode` (`email_login_codes`: `code_hash`+TTL+`attempts`); repozytoria.
- `identity/` — `Provider{GOOGLE,APPLE,EMAIL}`, `VerifiedIdentity`, `Tokens` (random + SHA-256 hex + `sixDigitCode`),
  `AuthProperties`(`app.auth.*`), `OAuthClientProperties`(`app.oauth.*`), `EmailCodeService`
  (start=6-cyfrowy kod na mail, verify po `email`+`code` z limitem prób=5), `AuthTokens`,
  `exception/*` (Conflict 409/InvalidCredentials 401/Provider 502).
  - `identity/social/` — `SocialIdentityVerifier` + `Google`/`AppleIdentityVerifier` (walidacja
    natywnego `id_token` po JWKS dostawcy: `iss`+`aud∈client-ids`+podpis+`exp`), `SocialVerifiers` (registry).
  - `identity/token/` — `JwtKeyConfig` (`JwtEncoder`/`JwtDecoder` z RSA), `TokenIssuer` (access JWT:
    `sub`=userId/`preferred_username`/`email`/`roles`), `RefreshTokenService` (rotacja +
    **reuse-detection** = rewokacja całej rodziny), `TokenService` (fasada → `AuthTokens`).
- `AccountService` — resolve-or-create: po `(provider,subject)`, inaczej **link po zweryfikowanym
  mailu** do istniejącego usera, inaczej nowy `User`+`UserIdentity`; idempotentne na wyścig; auto-`login` z maila.
- `AuthService` — orkiestracja. **NIE `@Transactional`** wokół całości (JWKS/SMTP są zdalne); DB w wąskich tx.
- `web/` — `AuthController`: `POST /api/auth/social {provider,idToken}`, `/email/start {email}`
  (zawsze 200 — no-leak istnienia konta), `/email/verify {email,code}`, `/refresh {refreshToken}`,
  `/logout {refreshToken}` (204); DTO + `AuthExceptionHandler` (bez PII).

Config (`application.yaml`): `app.auth.{issuer, access-ttl 15m, refresh-ttl 30d, email-code-ttl 10m,
mail-from, rsa-private-key, rate-limit.*}`, `app.oauth.{google,apple}.client-ids` (CSV
akceptowanych `aud`), `spring.mail.*`. **Klucz podpisujący**: `AUTH_RSA_PRIVATE_KEY` (PKCS#8 PEM)
na prodzie; pusty w dev → efemeryczny keypair na starcie (access krótki, refresh w bazie żyje niezależnie).

Provisioning: **przy logowaniu** (user powstaje zanim istnieje jakikolwiek token) — dawny JIT „przy
1. requeście" zbędny. Adaptery `CurrentUserPort` (predictions/groups) czytają userId wprost z `sub`
(`UUID.fromString(jwt.getSubject())`), bez `UsersApi`.

Migracja: `V2__users.sql` (users + user_identities + refresh_tokens + email_login_codes) — nowe
tabele **wpięte do V2** (decyzja: migracje edytujemy w miejscu, bez nowych wersji; dev resetuje
`docker compose down -v`).

OpenAPI/Swagger: **springdoc-openapi 2.8.6** (oficjalnie pod Boot 3, ale **zweryfikowane
testem kontekstu, że wstaje na Boot 4.1/Spring 7**). Spec generowana z kontrolerów;
UI: `/swagger-ui.html`, JSON: `/v3/api-docs`. `OpenApiConfig` ustawia tytuł/wersję **oraz
schemat bezpieczeństwa `bearer-jwt`** (HTTP bearer/JWT, globalny) → w Swaggerze jest przycisk
**Authorize** (wklejasz `accessToken` z `/api/auth/social` lub `/api/auth/email/verify`). Endpointy
i DTO są **udokumentowane adnotacjami springdoc** (`@Tag` per obszar: Auth/Sports/Competitions/
Fixtures/Predictions/Groups, `@Operation`, `@ApiResponse` dla 4xx/5xx, `@Parameter`, `@Schema` na
rekordach). **Konwencja: opisy po angielsku (§12 — tekst w kodzie), NIE Javadoc (zakaz komentarzy) —
tylko adnotacje.** Prod: wyłącz (`SPRINGDOC_API_DOCS_ENABLED=false`, `SPRINGDOC_SWAGGER_UI_ENABLED=false`
lub profil). Requesty manualne: `http/auth.http` (auth) + `http/typing.http` (pełny przebieg
typowania E2E).

---

## 8. Sekrety i dane wrażliwe
Trzy różne kategorie — nie mieszać:

**Sekrety aplikacji** (klucz API-Football, hasła do baz, `AUTH_RSA_PRIVATE_KEY` = klucz
podpisujący JWT, SMTP dostawcy maili, klucz FCM):
- NIGDY w kodzie, w commitowanym `application.yml`, w `docker-compose.yml` z
  wartościami, ani w obrazie Dockera. `application.yml` czyta wszystko przez
  `${ZMIENNA}` — trzymaj tak.
- Dev: plik `.env` (szablon: `.env.example`), `.env` w `.gitignore`. Compose czyta
  go sam.
- Prod: menedżer sekretów hosta (AWS/GCP/Azure Secret Manager) lub Vault /
  Docker/K8s Secrets przy self-hosted. Ten sam obraz na dev i prod — różni się
  tylko źródło zmiennych środowiskowych.

**Hasła**: nie trzymamy żadnych i nie ma żadnych — auth jest passwordless (Apple/Google/magic
link). `User` nie ma `external_id`; tożsamości federowane siedzą w `user_identities`. (patrz §7/§7a)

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
Serwisy: `app` (8080), `postgres` (5432), `redis` (6379), `mailpit` (SMTP 1025 / UI 8025 —
łapie kody logowania w dev), `api-football-mock` (8090). **Keycloak USUNIĘTY** (§7a).
Sekrety/klucze przez `.env` (`API_FOOTBALL_KEY`, hasła, `AUTH_RSA_PRIVATE_KEY`) — NIE commituj.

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
cp .env.example .env      # uzupełnij API_FOOTBALL_KEY, hasła; opcj. GOOGLE/APPLE_CLIENT_IDS + AUTH_RSA_PRIVATE_KEY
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

**Mail (kod logowania).** Dev: `mailpit` w composie (SMTP `1025`, UI `http://localhost:8025`) —
`app` wskazuje `MAIL_HOST=mailpit`, 6-cyfrowe kody lądują w UI Mailpita, nic nie wychodzi na świat.
Prod: **Amazon SES SMTP** (`MAIL_HOST`/`MAIL_USERNAME`/`MAIL_PASSWORD` + `MAIL_SMTP_AUTH=true`,
`MAIL_SMTP_STARTTLS=true`) — **NIE wysyłać kodów z SMTP samego VPS-a** (Hetzner: IP na
blacklistach, deliverability kodu logowania jest krytyczna). Host aplikacji: Hetzner CX33.

**Klucz podpisujący JWT.** Dev: `AUTH_RSA_PRIVATE_KEY` pusty → efemeryczny keypair na starcie
(tokeny nie przeżywają restartu, refresh w bazie żyje niezależnie). Prod: stały PKCS#8 PEM w sekrecie
(ten sam dla wszystkich instancji). **Social login w dev**: ustaw `GOOGLE_CLIENT_IDS`/`APPLE_CLIENT_IDS`
(CSV akceptowanych `aud`), inaczej weryfikacja `id_token` odrzuca wszystko (401).

**Setup kolegi od zera**: `git clone` → wrzuca otrzymany `.env` do roota → `docker compose up -d --build`.
Zero ręcznej konfiguracji IdP (Keycloak zniknął). Reset lokalnej bazy po zmianie migracji: `docker compose down -v`.

Swagger UI: http://localhost:8080/swagger-ui.html (patrz §7a).

---

## 10. Stan obecny vs TODO
Jest: docker-compose (`postgres`/`redis`/`mailpit`/`api-football-mock`/`app`), Dockerfile, struktura modułów
(package-info), klasa główna, `application.yaml`, SecurityConfig, `build.gradle`
z zależnościami (+ springdoc), Flyway V1 (`event_publication`) + **V2 (`users`)**,
test granic modułów + generacja PlantUML, test kontekstu na Testcontainers.
- **Rdzeń klienta API-Football + komplet DTO (22 endpointy)** — patrz §10a.
- **Moduł `users` — auth PASSWORDLESS (social + kod e-mail 6 cyfr, self-issued tokeny) + Swagger** — patrz §7a.
- **Mock API-Football** (`mock-api-football/`, serwis w composie na 8090) — patrz §9.
- **Rdzeń typowania — FAZY 1–6 ZROBIONE (cały rdzeń meczowy)** (shared, `V3__football.sql`,
  football domena/sync/web; `users.UsersApi` + `JwtAuthenticationConverter`; `V4__game.sql`
  + `groups` read-model; predictions: `PUT prediction` + `my-prediction` + lista
  `GET /api/competitions/{id}/fixtures` + `GET .../prediction/result`; `V5` + dual scoring:
  moduł `scoring` [`ResolutionEngine`/listener eventów] + `PredictionScoringApi` +
  `UserPointsRecalculatedEvent` + listener punktów w `users`) — pełny stan faz w §10b.
  **Cały `./gradlew test` zielony łącznie z E2E scoringu i `contextLoads` (Testcontainers)
  — schemat V1–V5 + `validate` + rozliczanie meczu end-to-end zweryfikowane.**

**Migracje edytujemy W MIEJSCU** (decyzja usera 2026-07-28: projekt nie jest jeszcze na
produkcji, więc zamiast dokładać `V7`, `V8`… przepisujemy istniejące pliki). Konsekwencja:
**po każdej zmianie schematu lokalna baza wymaga `docker compose down -v`** — inaczej Flyway
wywali się na niezgodnym checksumie. Zawartość: **`V2`** = `users` + `user_identities`/
`refresh_tokens`/`email_login_codes` (bez `external_id` — auth passwordless, §7a),
**`V3`** = `football` (leagues/seasons/teams/players/fixtures [+`version` = optimistic
locking, T9]/fixture_events/**standings**/**player_statistics**/**fixture_lineups**
+ **fixture_lineup_players**/**fixture_statistics**/**fixture_predictions**), **`V4`** = `game`
(point_rulesets/groups/group_members/group_leagues/user_predictions),
**`V5`** = `users.points_calculated_at`.

**Auth passwordless — ZROBIONE** (branch `feature/passwordless-auth`, cały `./gradlew test`
zielony z Testcontainers). Dawny bloker realmu Keycloaka zniknął wraz z Keycloakiem. Plan/status
w `auth-plan.md`. **Hardening ZROBIONY**: rate-limit `/api/auth/**` (`AuthRateLimitFilter`, Redis,
fixed window per IP) + CORS (`SecurityConfig.corsConfigurationSource`, whitelist
`CORS_ALLOWED_ORIGINS`) + `http/auth.http`. Zostaje: opcjonalny social E2E, ujednolicenie
komunikatu konfliktu (anty-enumeracja).

**Faza 7 (szlif rdzenia) — ZROBIONA**: `http/typing.http` (pełny przebieg E2E) +
`GET /api/fixtures/{id}/events` (timeline z `fixture_events`).

**Przegląd makiet `widoki.pdf` (2026-07-26).** Plansza Figmy obejmuje **tylko flow „Typy"**
(typowanie meczu + długoterminowe); Grupy/Ranking/Profil nie mają jeszcze widoków. Rdzeń
meczowy jest z makietami zgodny — żadna decyzja z §5/§10b nie została podważona. Pełna lista
braków (`[W]`), rozjazdów kontraktu (`Z1–Z8`) i **plan krok po kroku** siedzi w **`todo.md` §8**;
to jest bieżące źródło prawdy o pozostałym zakresie.

Do zrobienia (kolejność sugerowana — szczegóły w `todo.md` §8):
1. **Etap 1 (szlif kontraktu) — w toku.** ZROBIONE: kod drużyny w `TeamInfo`/`TeamCard`,
   sezon w `CompetitionInfo`, `outcome`/`result` zamiast `hit` w wyniku typu, nazwa zawodnika
   zamiast `playerApiId`, `GET /api/fixtures/{id}/events`, `GroupInfo.leagueApiIds`,
   `http/typing.http`, **Z1** (4 zakłady meczowe są **niezależne** — decyzja usera 2026-07-28).
   **Etap 1 zamknięty.**
2. **Etap 2 (fundament danych) — w toku.** ZROBIONE: `D8` paginacja (`getAllPages`, §10a),
   `T9` (`@Version` na `Fixture`), timeouty na JWKS Google/Apple, **tabela rozgrywek**
   (`standings`, `QualificationZone`, `StandingSyncService` co 30 min,
   `GET /api/competitions/{id}/standings`), **statystyki zawodników** (`player_statistics`,
   `PlayerStatisticsSyncService` cron 4:30, `GET /api/competitions/{id}/leaders` — strzelcy
   i asystenci **oraz czyste konta bramkarzy i obrońców — liczone u nas ze składów**,
   bo API-Football ich nie zwraca; definicja: start w wyjściowej XI w meczu bez straconego
   gola, dane tylko od momentu wejścia sync-u składów), **picker z wyszukiwarką** (`?search=` na `/api/fixtures/{id}/players`
   + `GET /api/competitions/{id}/players|teams`; skład rozgrywek z `fixtures` bieżącego
   sezonu, bo `teams` nie ma FK do ligi). **ETAP 2 ZAMKNIĘTY.**
   **⚠️ Czyste konta per zawodnik: API-Football ich NIE ZWRACA** (`goals` ma tylko
   `total/conceded/assists/saves`). Blokują 2 z 4 list „Statystyki rozgrywek" **i 2 z 6
   rynków długoterminowych** — trzeba je policzyć u nas z `lineups` (patrz `todo.md` §3.10).
3. **Pionowe ekranu meczu — w toku.** ZROBIONE: **Składy** (`fixture_lineups`
   + `fixture_lineup_players`, `LineupSyncService` co 5 min w oknie `kickoff ± 1h`,
   `GET /api/fixtures/{id}/lineups` — publiczny; `availableFrom` = `kickoff - 1h`, przed
   czasem `available=false` + puste składy zamiast 404) oraz **Statystyki meczu**
   (`fixture_statistics`, sync co 5 min dla live + 2h po meczu, `GET /api/fixtures/{id}/stats`;
   kolumny **nullowalne** — brak danej to `null`, nie `0`; `StatisticValues` parsuje `Object`
   z API: liczba / `"62%"` / `"1.87"` / `null`) oraz **Forma** (`GET /api/fixtures/{id}/form`
   `?competition=`: forma obu drużyn + H2H + „Potencjał obu zespołów"; **osobnego `/h2h` nie ma**,
   makieta ma to na jednej zakładce. Forma liczona z **naszych** `fixtures`, więc na starcie
   listy są krótsze niż 5 — świadomie nie wołamy API na odczycie. `/predictions` **WCHODZI**
   [decyzja usera 2026-07-28, wcześniej post-MVP w §4]: `fixture_predictions`
   + `FixturePredictionSyncService`; 7 wierszy `comparison` mapuje się 1:1 na 7 wierszy makiety).
   **ETAP 3 ZAMKNIĘTY.**
   Składy odblokowały **czyste konta** (policzone, patrz wyżej) i tym samym 2 z 6 rynków
   długoterminowych.
4. Warstwa społeczna z makiet (rozkład % typów, ranking meczu, typy znajomego) + leaderboardy
   na Redis sorted sets.
5. Rynki długoterminowe (6 rynków), FCM device tokens w `notifications`, CRUD grup.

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
3. **✅ ZROBIONA — później zrewidowana w auth passwordless (§7a).** Pierwotnie: publiczne
   `UsersApi.getOrProvision` + JIT provisioning + `KeycloakJwtAuthenticationConverter`
   (`realm_access.roles`). **Po usunięciu Keycloaka (2026-07-18):** `UsersApi`/`getOrProvision`/JIT
   **USUNIĘTE** (user provisionowany przy logowaniu, nie „przy 1. requeście"); konwerter →
   `config/AppJwtAuthenticationConverter` (claim `roles` → `ROLE_<UPPER>`, principal=`sub`=userId);
   adaptery `CurrentUserPort` (predictions/groups) czytają userId wprost z `sub`. Aktualny auth: §7a.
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
   spoza squadów; **full-replace** wszystkich 4 zakładów w jednej `@Transactional` — pole
   pominięte = zakład skasowany. **DECYZJA (2026-07-28): 4 zakłady meczowe są NIEZALEŻNE**
   — wynik nie jest już obowiązkowy (`Z1`, makiety pokazują liczniki 0/4…4/4). Walidacja
   `SavePredictionRequest`: `homeGoals`/`awayGoals` **oba naraz albo żadne** (400) i
   **min. jeden z 4 zakładów** (400) — pusty `{}` NIE kasuje typu, żeby zgubione ciało
   requestu nie wyczyściło 4/4; świadome kasowanie całości = przyszły `DELETE`);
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
   [type/predicted/player/outcome/result/points — `hit` USUNIĘTY w fazie 7, bo nie odróżniał
   LOST od VOID; `predicted` dla SCORER/ASSIST to nazwa zawodnika, nie `apiId`],
   `totalGlobalPoints`, `pointsPerGroup` = per grupa
   `ruleset.pointsFor(type,outcome)` przez `GroupContextPort.scoringGroups`; `FixturePort.fixtureOutcome`
   po actual score). package-info `scoring` → {shared, predictions, football, groups}. Testy:
   `ResolutionEngineTest`, `ScoringServiceTest`, `PredictionResultQueryTest`, **`ScoringIntegrationTest`
   E2E** (`@SpringBootTest`+Testcontainers+`@Sql` seed zakończonego meczu → `rescore` → asercje
   `result/outcome/global_points` JdbcTemplate; `TestcontainersConfiguration` upubliczniony).
   **Cały `./gradlew test` zielony łącznie z E2E i `contextLoads`.**
7. **✅ ZROBIONA** — szlif: `http/typing.http` (E2E: login → katalog → lista → zapis typu →
   `my-prediction` → wynik), `GET /api/fixtures/{id}/events` (timeline z `fixture_events`,
   sortowanie po minucie+doliczonym czasie, publiczny — dopisany do `SecurityConfig`
   i `SecurityRulesTest`). Przy okazji, z przeglądu makiet (`widoki.pdf`): `TeamInfo.code`
   + `CompetitionFixture.TeamCard.code` (skróty FCB/REA na kartach), `CompetitionInfo`
   + `seasonYear`/`seasonLabel` (label z `seasons.current`: „26/27" gdy sezon przechodzi przez
   dwa lata kalendarzowe, inaczej rok), `BetResult` bez `hit` (patrz faza 6b),
   `FootballApi.playerNames(fixtureApiId, ids)` (nazwy z `players`, fallback
   `fixture_events.player_name`), `GroupInfo.leagueApiIds` (front dzieli katalog na „turnieje
   przypisane do grup" / „resztę"). **Dalszy zakres: `todo.md` §8.**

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
- **Zasób listowy → ZAWSZE `getAllPages(...)`, nigdy `get(...)`.** API-Football paginuje
  (`/players` co 20!), a `get` widzi tylko pierwszą stronę — braki wyglądają jak „liga ma
  mniej zawodników", nie jak błąd. `getAllPages` chodzi po stronach do `paging.total`,
  z limitem `apifootball.max-pages` (default 20) i WARN-em, gdy limit uciął dane.
  `get` zostaje wyłącznie dla zapytań z natury jednowynikowych (`?id=`, `?team=`,
  `?fixture=`, `/status`).

---

## 11. OTWARTE DECYZJE (dopytaj usera przed implementacją)

**Runda decyzyjna 2026-07-28 — ROZSTRZYGNIĘTE, nie podważaj** (pełne uzasadnienia w `todo.md` §7):
- **4 zakłady meczowe są NIEZALEŻNE** — wynik nieobowiązkowy; `homeGoals`/`awayGoals` oba
  naraz albo żadne (400), min. jeden z 4 zakładów (400), pusty `{}` NIE kasuje typu.
- **Rozkład % typów: globalnie**, ale `groupId` w kontrakcie od początku (dziś ignorowany).
- **„Znajomi" = członkowie moich grup** — encji `friendship` NIE budujemy; przy kilku grupach
  suma wszystkich, bez duplikatów.
- **Cudze typy widoczne PO LOCKU** (od gwizdka), nie po rozliczeniu.
- **Rynków długoterminowych jest 6** (nie 4 — licznik „0/4" w makiecie jest nieaktualny):
  zwycięzca, spadkowicz, król strzelców, król asyst, czyste konta GK, czyste konta DEF.
- **`SeasonMarketType` = nowy enum + osobna kolumna**; `BetType` zostaje meczowy.
- **Rynki sezonowe rozstrzygane AUTO** ze `standings` i `player_statistics` — bez wariantu
  ręcznego, więc bez kolumny `resolution_method` i bez endpointów admina.
- **`GET /api/competitions/counts` dostaje `status` i `groupId`** i tym samym **wypada
  z publicznych** (dziś jest w `permitAll` — do zmiany razem z `SecurityRulesTest`).
- **Wiersz „Sytuacje bramkowe" wypada z projektu graficznego** — API-Football nie ma
  statystyki „big chances" i nie ma czym jej zastąpić. Do naniesienia w Figmie.
- **`ApiPrediction` NIE jest już post-MVP** — zakładka „Forma" go używa (§4, §10b faza 3).

Nadal otwarte:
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

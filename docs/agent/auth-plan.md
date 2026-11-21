# Auth rework — passwordless (Apple / Google / kod e-mail 6-cyfrowy)

> **AKTUALIZACJA (2026-07-18): magic LINK → 6-cyfrowy KOD e-mail.** Na życzenie usera trzecia
> metoda to kod OTP (nie klikalny link): `EmailCodeService`/`EmailLoginCode`/`email_login_codes`,
> `/email/verify {email, code}`, weryfikacja po `email`+`code`, limit prób=5, `attempts` w bazie,
> `email-code-ttl`. Niżej w dokumencie „magic link/MagicLink*" = historyczne nazwy tej samej metody.
>
> Zmiana kierunku (2026-07-18): rezygnacja z Keycloaka i modelu B (backend fronts
> KC, password grant) na rzecz **własnego wystawcy tokenów** + federacji Apple/Google
> i kodu e-mail. Powód: przy trzech metodach passwordless Keycloak daje głównie
> wydawanie tokenów, a kosztuje całym serwisem + jego pułapkami (§7a/§9 CLAUDE.md).
> Ekran logowania = 3 własne przyciski: „Kontynuuj z Apple / Google / e-mailem".

## Zamrożony rejestr decyzji (Faza 0 — ZATWIERDZONE)

- **D1** — Wystawca tokenów: **nasz backend** (self-issued). Keycloak wypada w całości.
- **D2** — Access = **JWT RS256** (Spring `JwtEncoder`, bez nowych zależności).
  Refresh = **opaque token** zahashowany w Postgresie, z rotacją + reuse-detection.
- **D3** — Kształt claimów naszego JWT = `sub`, `preferred_username`, `email`, `roles`
  (czysty `roles` zamiast `realm_access.roles`).
- **D4** — `sub` = `users.id` (UUID). **`external_id` USUNIĘTE** (bez KC było martwe);
  adaptery `CurrentUserPort` czytają userId wprost z `sub`; tożsamości federacyjne
  w nowej tabeli `user_identities`. **[ZROBIONE w sprzątaniu]**
- **D5** — Linkowanie kont po **zweryfikowanym mailu** (Google/Apple/magic link dają
  verified email → dopięcie tożsamości do istniejącego usera, nie duplikat).
  Niezweryfikowany adres (`email_verified` ≠ true) **nie zakłada konta wcale** (401; audyt 2026-11-21):
  założone na cudzy adres przejmowałoby później logowanie kodem prawdziwego właściciela.
- **D6** — `login` auto-generowany z maila/imienia + deduplikacja; zmiana w onboardingu.
- **D7** — Apple/Google: weryfikacja natywnego `id_token` po JWKS dostawcy
  (bez token-exchange, bez Apple client-secret-JWT).
- **D8** — Klucze podpisujące: PEM z sekretu na prodzie; brak PEM w dev → efemeryczny
  keypair na starcie (refresh w bazie żyje niezależnie).
- **D9** — Jeden endpoint social: `POST /api/auth/social {provider, idToken}`.
- **D10** — Magic link w naszym backendzie. Wysyłka maili: **dev = Mailpit**,
  **prod = Amazon SES**. Host aplikacji: **Hetzner CX33** (ortogonalne do maili —
  nie wysyłać przez SMTP samego VPS-a, deliverability magic-linka jest krytyczna).

## Plan faz

- **Faza 0 — decyzje** ✅ (ten rejestr).
- **Faza 0.5 — sprzątanie pod nową implementację** ✅ (patrz niżej).
- **Faza 1** — zależności (`spring-boot-starter-mail`) + config (`app.auth.*`, `app.oauth.*`,
  `spring.mail.*`); usunięcie resztek KC z yaml.
- **Faza 2** — tabele `user_identities`, `refresh_tokens`, `magic_link_tokens` **wpięte do
  istniejącej `V2__users.sql`** (decyzja usera: migracje edytujemy w miejscu, NIE dodajemy
  nowych wersji — dev, bazę resetujemy `docker compose down -v`).
- **Faza 3** — wystawianie tokenów: `JwtKeyConfig` (`JwtEncoder`/`JwtDecoder`), `TokenIssuer`,
  `RefreshTokenService` (+ encja/repo).
- **Faza 4** — weryfikacja tożsamości: `SocialIdentityVerifier` (Google/Apple JWKS),
  `MagicLinkService` (+ encja/repo, mail).
- **Faza 5** — orkiestracja + web: `AccountService`, `AuthService`, `AuthController`
  (`/social`, `/email/start`, `/email/verify`, `/refresh`, `/logout`) + DTO + handler.
- **Faza 6** — security: własny `JwtDecoder` w `SecurityConfig`; konwerter
  `AppJwtAuthenticationConverter` (claim `roles`); usunięcie `issuer-uri` KC.
- **Faza 7** — infra: Mailpit w compose (dev); `.env.example` (`GOOGLE_CLIENT_IDS`,
  `APPLE_CLIENT_IDS`, `AUTH_RSA_PRIVATE_KEY`, `MAIL_*` / SES).
- **Faza 8** — testy: unit (verifiery, issuer, refresh, magic link, account linking),
  web slice, `SecurityRulesTest` (mint naszym encoderem), granice modułów,
  contextLoads (Testcontainers, `V1–V5`), E2E magic-link + social.
- **Faza 9** — dokumentacja: przepisać `CLAUDE.md` §7/§7a/§9/§10/§10b; pogodzić `docs/todo.md`
  (B1/D1 o Keycloaku są nieaktualne); zaktualizować memory `football-auth-state.md`.

## Faza 0.5 — sprzątanie (ZROBIONE, branch `feature/passwordless-auth`)

Usunięte:
- pakiet `users.internal.identity.keycloak/*`, `IdentityProvider`, `NewIdentity`,
  `AuthService`, `AuthController`, `AuthExceptionHandler`, DTO `RegisterRequest`/`LoginRequest`,
  publiczne `UsersApi`/`UserView`/`UsersApiImpl` (+ testy `AuthServiceTest`/`UsersApiImplTest`).
- Keycloak z `docker-compose.yml` (`keycloak`, `kc-postgres`, wolumen `kc-pg-data`, env
  KC z `app`), blok `keycloak.*` z `application.yaml`, zmienne KC z `.env.example`,
  sekcja Keycloak z `.gitignore`.

Zmienione (D4):
- `User` bez `external_id` (`provision(login, email)`); `UserRepository` bez `findByExternalId`.
- oba `JwtCurrentUserAdapter` (predictions/groups) → `UUID.fromString(jwt.getSubject())`.
- `package-info` predictions/groups → usunięte `users` z `allowedDependencies` (czyste granice).
- **`external_id` wycięte u źródła z `V2__users.sql`** (kolumna + `uq_users_external_id`) —
  migracje edytowane w miejscu, bez nowej wersji; `scoring-e2e-seed.sql` bez `external_id`.
  Wymaga `docker compose down -v` na lokalnej bazie (zmiana checksumu V2; Testcontainers zawsze świeże).
- testy `UserTest`/`PointsSyncListenerTest`/`groups JwtCurrentUserAdapterTest` pod nowe sygnatury.

Zachowane do reużycia: `AuthTokens`, `identity/exception/*`, `web/ApiError`,
`web/dto/{RefreshRequest,TokenResponse}` (opis Schema „Keycloak" do poprawy w Fazie 5).

Weryfikacja: `compileJava`/`compileTestJava` OK; `ModularityTests` + testy `users` +
adapter `groups` — **BUILD SUCCESSFUL** (granice zielone). Pełny `./gradlew test`
(Testcontainers/contextLoads) do puszczenia przy działającym Dockerze — schemat `V1–V6`
+ `validate` spójny (drop `external_id` + seed poprawiony).

Stan przejściowy: `SecurityConfig`/`issuer-uri` wciąż wskazują KC (lazy decoder →
kontekst wstaje). Auth endpointy chwilowo NIE istnieją — odbudowa w Fazach 1–6.

## Postęp implementacji (branch `feature/passwordless-auth`)

- **Faza 1 ✅** — `spring-boot-starter-mail`; config `app.auth.*`/`app.oauth.*`/`spring.mail.*`;
  `.env.example` z nowymi zmiennymi (Google/Apple client-ids, RSA key, MAIL_*).
- **Faza 2 ✅** — `user_identities`/`refresh_tokens`/`magic_link_tokens` wpięte do `V2__users.sql`.
- **Faza 3 ✅** — `AuthProperties`, `JwtKeyConfig` (bean `JwtEncoder`+`JwtDecoder`, RSA z PEM lub
  efemeryczny), `TokenIssuer`, `RefreshToken`+repo, `RefreshTokenService` (rotacja+reuse-detection),
  `TokenService` (fasada → `AuthTokens`).
- **Faza 4 ✅** — `Provider`/`VerifiedIdentity`/`Tokens`; `SocialIdentityVerifier` +
  `Google`/`AppleIdentityVerifier` (JWKS+iss+aud) + `SocialVerifiers`; `MagicLinkToken`+repo,
  `MagicLinkService` (start/verify, mail, single-use).
- **Faza 5 ✅** — `UserIdentity`+repo, `UserRepository.findByEmail`; `AccountService`
  (resolve-or-create + link po zweryfikowanym mailu, idempotentne na wyścig, auto-login);
  `AuthService`; web: `AuthController` (`/social`, `/email/start`, `/email/verify`, `/refresh`,
  `/logout`) + DTO + `AuthExceptionHandler`.
- **Faza 6 ✅** — własny `JwtDecoder` (auto-użyty przez resource server), konwerter
  `AppJwtAuthenticationConverter` (claim `roles`), usunięty `issuer-uri` KC z yaml.
- **Faza 8 ✅ (bez social E2E)** — unit: `TokenIssuerTest`, `RefreshTokenServiceTest`,
  `MagicLinkServiceTest`, `AccountServiceTest`, `AppJwtAuthenticationConverterTest`;
  web slice `AuthControllerTest`; E2E `MagicLinkAuthIntegrationTest` (Testcontainers:
  start→mail→verify→access token→protected endpoint 200, oraz 401 bez tokenu).
  Naprawiono kolizję beana `jwtDecoder` (usunięty stub z `TestcontainersConfiguration`);
  `management.health.mail.enabled=false` w E2E (kolizja `@MockitoBean JavaMailSender` z mail health).
  **Cały `./gradlew test` zielony przy Dockerze** — walidacja `V2` z nowymi tabelami na realnym Postgresie.
- **Faza 7 ✅** — Mailpit w `docker-compose.yml` (SMTP 1025 / UI 8025); `app` wskazuje
  `MAIL_HOST=mailpit` + przekazuje `AUTH_*`/`GOOGLE_CLIENT_IDS`/`APPLE_CLIENT_IDS`. `compose config` OK.
  Prod: ustawić `MAIL_HOST`/`MAIL_USERNAME`/`MAIL_PASSWORD` na Amazon SES SMTP + `MAIL_SMTP_AUTH/STARTTLS=true`.

- **Faza 9 ✅** — `CLAUDE.md` §2/§3/§7/§7a/§8/§9/§10/§10b przepisane pod passwordless;
  `docs/todo.md` pogodzone (B1/D1 oznaczone nieaktualne).
- **CORS ✅** — `SecurityConfig.corsConfigurationSource` (whitelist `app.cors.allowed-origins`,
  `CORS_ALLOWED_ORIGINS`), test preflightu w `SecurityRulesTest`.

- **Rate-limit `/api/auth/**` ✅** — `AuthRateLimitFilter` (Redis, fixed-window per IP,
  `app.auth.rate-limit.{requests,window}`, fail-open gdy Redis padnie); test jednostkowy.
  Listę objętych prefiksów trzyma `config/RateLimitedPaths` — czyta ją **i filtr, i generator
  OpenAPI**, żeby `429` w dokumencie nie mogło rozjechać się z zachowaniem serwera.

- **Rate-limit wysyłek kodu per adres ✅** (2026-09-06) — `EmailCodeSendBudget` (Redis,
  `app.auth.code-sends.{max,window}`, domyślnie 5/h, fail-open). Sam limit per IP nie wystarczał:
  jednym adresem dało się zasypać czyjąś skrzynkę, rozkładając wysyłki w czasie albo zmieniając IP.
  Liczy **per adres niezależnie od tego, czy konto istnieje** (inaczej limit sam byłby wyroczną
  istnienia konta) i sprawdza się **przed** `EmailCodeAttemptBudget.refill`, bo odwrotna kolejność
  dawałaby darmowy reset licznika prób. Odpowiedź: `429` + `Retry-After`.

### Zostaje
- **Social E2E** (opcjonalnie) — lokalny keypair + JWKS pod verifiery Google/Apple
  (wymaga wstrzyknięcia JWKS URI do `JwksIdentityVerifier`; teraz stałe). Niskie ryzyko.

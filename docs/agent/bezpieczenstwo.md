# Bezpieczeństwo, auth, push, RODO, sekrety (§7, §8)

Wydzielone z `CLAUDE.md` 2026-10-11 bez zmian treści. Numery paragrafów (§) zostały, więc odwołania między plikami dalej działają — mapa w `CLAUDE.md`.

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
- **Autoryzacja rolami: jedna reguła — `/api/admin/**` wymaga `ROLE_ADMIN`** (od 2026-10-12, lista zgłoszeń
  graczy w `moderation`); każdy inny chroniony endpoint wymaga tylko *authenticated*. Wcześniejsza reguła
  `ROLE_ADMIN` (zapis punktacji grupy) zniknęła razem z tą punktacją (2026-09-28, §5). Nowy endpoint
  zaplecza kładź pod `/api/admin/`, wtedy reguła łapie go sama. Mechanizm: role z claimu `roles` mapuje
  `config/AppJwtAuthenticationConverter` (`roles` → `ROLE_<UPPER>`, principal = `sub`),
  a claim wypełnia `TokenIssuer` z kolumny `users.role` (`UserGlobalRole`: `USER`/`ADMIN`).
  Dokładając regułę roli, dopisz ją w `SecurityConfig`, **nie** jako `@PreAuthorize` — reguła
  dostępu ma stać tam, gdzie ją widać obok pozostałych i gdzie sprawdza ją `SecurityRulesTest`.
- **Zablokowane konto (`SUSPENDED`) odcinają dwa miejsca, oba potrzebne.** `TokenService` nie wydaje mu tokenów
  (logowanie, refresh), a `SuspendedAccountFilter` (filtr servletu za łańcuchem security, więc widzi już
  uwierzytelnienie) odrzuca żądania z access tokenem wydanym przed blokadą — po znaczniku w Redisie, nie po bazie,
  żeby nie dokładać zapytania do każdego żądania. **Filtrów servletu nie łapie `webAppContextSetup` w MockMvc**:
  test musi go dodać przez `addFilters` (`AdminAccountIntegrationTest`).
  Ten sam klucz (`users:suspended:{id}`) z wartością `deleted` i TTL równym TTL access tokenu stawia
  **usunięcie konta** (§7e) — filtr odpowiada wtedy 401 z `reason: ACCOUNT_DELETED`. Usunięcie przez admina
  nadpisuje znacznik zawieszenia, zamiast go kasować, więc stary token zawieszonego gracza nie ożywa.
  `TokenService` nie wydaje tokenów także kontu `DELETED` (refresh następcy, który przeżył usunięcie).
  **Refresh mówi, dlaczego odmawia** (K164, 2026-12-06): `RefreshTokenService.rotate` czyta status właściciela
  tą samą instrukcją, która blokuje jego wiersz (`lockOwnerOfToken`), i **przed** wykrywaniem powtórek odpowiada
  401 `reason: ACCOUNT_DELETED` (konto usunięte) albo 403 `ACCOUNT_SUSPENDED` (zawieszone). Bez tego token
  unieważniony przez usunięcie albo zawieszenie (nie ma następcy) wyglądał jak kradzież: zwykłe 401, `WARN`
  o reuse, a drugi telefon wylogowywał się bez komunikatu. Masowego unieważniania wtedy nie ma (i tak nie ma
  czego). Konto skasowane twardo (porzucona rejestracja) i token skasowany nocnym jobem to dalej „unknown token”
  — zwykłe 401 bez `reason`, bo nie ma już po czym rozpoznać właściciela.
  Łączenie tożsamości (`IdentityLinkService`) odmawia, gdy którekolwiek z kont jest zawieszone
  (403 `ACCOUNT_SUSPENDED`) albo usunięte — inaczej zawieszony gracz przenosił logowanie Google na nowe konto,
  a stare znikało razem z zawieszeniem (audyt 2026-11-21).
- **Mail o nowym zgłoszeniu gracza** (`moderation.ReportAlert`, 2026-12-06) idzie po commicie przez `MailQueue`
  (async, z ponawianiem); pełna kolejka kończy się linią w logu, nie błędem zgłoszenia. Treść bez danych
  osobowych poza id zgłoszonego (szczegóły i powód: `decyzje.md`).
- **ADMIN-a nadaje i odbiera inny admin w panelu, potwierdzając kodem z własnego maila** (od 2026-11-05,
  `PUT /api/admin/users/{id}/role` z kodem z `POST /api/admin/role-changes/code`, cel kodu `ADMIN_ROLE`).
  Kod idzie do **nadającego**, nie do awansowanego: przejęta sesja admina sama nikogo nie awansuje. Nikt nie zmienia
  własnej roli, zablokowane konto nie zostaje adminem, a zmieniony dostaje maila o zmianie. Pierwszego admina
  dalej nadaje się w bazie (`update users set role = 'ADMIN' where …`).
- **Rola z tokenu nie wystarcza dla `/api/admin/**`.** `AdminRoleFilter` (filtr servletu, jak `SuspendedAccountFilter`)
  sprawdza w bazie, czy konto wciąż jest aktywnym adminem, więc odebranie roli zamyka panel od razu, a nie po
  15 minutach życia access tokenu. Odczyt z bazy przy każdym żądaniu admina jest celowy: ruch admina jest znikomy.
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
- ⚠️ **Klient IPv6 liczy się po sieci /64, nie po pełnym adresie** (decyzja usera 2026-11-11, D-22;
  `AuthRateLimitFilter.clientKey`). `api.fiply.app` ma rekord AAAA, a operator daje klientowi całą pulę /64.
  Przy liczeniu po pełnym adresie wystarczyło zmieniać końcówkę, żeby każde żądanie trafiało do nowego kubełka.
  IPv4 liczy się jak dotąd po pełnym adresie.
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
Pełen rejestr decyzji: **`docs/agent/auth-plan.md`**.

Model: frontend robi natywne logowanie i posyła do NAS `id_token` (Apple/Google) albo
email + 6-cyfrowy kod; backend weryfikuje i wydaje **własne** tokeny (access JWT RS256
+ **opaque** refresh w Postgresie). Frontend gada wyłącznie z `/api/auth/*`.

Trzy rzeczy, które trzeba wiedzieć, zanim ruszysz ten moduł:

1. **Refresh ma rotację i reuse-detection** — użycie zużytego tokenu rewokuje **wszystkie aktywne refresh tokeny gracza** (każdą sesję na każdym urządzeniu; wydane access tokeny dożywają TTL)
   (`RefreshTokenService`). To nie jest opcjonalny detal, tylko cała ochrona przed kradzieżą.
   **Dwie rzeczy trzymają ją przy życiu i obie są nieoczywiste** (poprawione 2026-08-23 po przeglądzie):
   `rotate` ma `@Transactional(noRollbackFor = InvalidCredentialsException.class)`, bo rewokacja
   rodziny to brudne encje, a wyjątek zgłaszający kradzież **wycofywałby własną obronę**;
   `findByTokenHash` bierze `PESSIMISTIC_WRITE`, bo bez blokady dwa równoległe odświeżenia tym
   samym tokenem widzą go jako aktywny i **tworzą dwie żywe rodziny**, po czym detekcja nie
   odpali się już nigdy. Nie zdejmuj żadnego z tych dwóch.
   **Trzecia (audyt 2026-11-21): blokada wiersza gracza.** `rotate` najpierw blokuje wiersz `users` właściciela
   tokenu (`lockOwnerOfToken`), a każde masowe unieważnianie (usunięcie konta, zawieszenie, wylogowanie innych
   urządzeń przy zmianie adresu) robi to samo (`lockOwner`), zanim przeczyta aktywne tokeny. Bez tego
   unieważnianie czytało migawkę sprzed commitu równoległej rotacji i następca zostawał żywy
   (`RefreshRevocationRaceIntegrationTest`). Kolejność blokad jest zawsze ta sama: najpierw gracz, potem tokeny.
   **Okno łaski (K88, 2026-10-13):** zużyty token pokazany ponownie w ciągu `auth.refresh-reuse-grace`
   (30 s) od swojej rotacji, gdy jego następca **nie był jeszcze użyty**, nie jest kradzieżą, tylko
   powtórką klienta, który zginął przed zapisaniem odpowiedzi. **Od 2026-12-18 dostaje tego samego następcę**
   (`SuccessorCache`): przy rotacji surowy następca trafia na czas okna do Redisa, zaszyfrowany AES-GCM kluczem
   z surowego starego tokenu, więc odczyta go tylko posiadacz starego tokenu; zwracamy go po sprawdzeniu hasha.
   Powód: aplikacja odświeżała 6–7 zapytaniami naraz, każde wycofywało poprzedniego następcę, a zapisanie
   nie-ostatniego kończyło się detekcją i wylogowaniem wszędzie (konto Karola, 2026-12-18). Access log Caddy'ego
   pokazał, że serie (po 8 POST-ów, każdy z własnym preflightem, w 60–170 ms) szły wyłącznie z wersji webowej
   na `https://fiply.app` (Safari na iPhonie, Chrome na Windows); aplikacje natywne (`okhttp`, `CFNetwork`) ani razu.
   Caddy ponawia POST tylko przy błędzie połączenia z backendem, więc to nie proxy. Każde odświeżenie loguje
   `Refresh requested: trace=… agent=…` z nagłówka `X-Fiply-Refresh` aplikacji
   (`<id uruchomienia>.<id odświeżenia>.<próba>`) i User-Agenta. Gdy w Redisie nic nie ma
   (awaria, wygasło), jak dawniej: następca jest unieważniany i wydajemy nową parę. Okno liczy się od pierwszej rotacji,
   więc powtórki go nie przedłużają. Następca już użyty → rewokacja całej rodziny jak dotąd. Koszt: złodziej, który zdąży w 30 s przed klientem, dostaje
   sesję, ale następne odświeżenie klienta tym wycofanym następcą odpala detekcję i zamyka obie
   (tak robią Auth0/Okta).
   **Po oknie, z wciąż nieużytym następcą (decyzja usera 2026-10-19, #68):** kończymy **tylko tę jedną
   sesję** — następca jest unieważniany, odpowiedź 401, gracz loguje się ponownie na tym telefonie,
   reszta urządzeń żyje. Powód: aplikacja zamknięta w trakcie odświeżania wraca ze starym tokenem po
   godzinach, a pełne wylogowanie wszędzie karało za zgubioną odpowiedź. Okna celowo **nie wydłużyliśmy
   do 15 min**: przy access tokenie 15 min następca zwykle jest nieużyty przez cały ten czas, więc
   detekcja byłaby wyłączona prawie zawsze, a powrót następnego dnia i tak by z okna wypadł.
   Złodziej ze starym tokenem po oknie nic nie dostaje (401); jeśli ofiara pokaże potem wycofanego
   następcę, detekcja zamyka wszystko jak wyżej.
   **Token zamknięty celowo nie odpala detekcji (decyzja usera 2026-12-18, wylogowania Patryka):** `refresh_tokens.revoke_reason`
   (`ROTATED`, `WITHDRAWN`, `SIGNED_OUT`, `ENDED`) mówi, czemu token umarł. Token unieważniony bez rotacji (`/logout`,
   masowe unieważnienie: detekcja, admin, zmiana adresu, usunięcie konta; także stare wiersze bez powodu) albo
   zrotowany, którego następca umarł nieużyty, daje **samo 401**, reszta urządzeń żyje. Powód: na prodzie detekcja
   wylogowała wszystkie urządzenia, a potem każde z nich budziło się ze swoim zabitym tokenem i jako „kradzież”
   kończyło świeżo zalogowaną sesję na drugim telefonie (19 razy w dobę na jednym koncie). Detekcja zostaje dla
   tokenu zrotowanego, którego następca był użyty, i dla wycofanego następcy z okna łaski (`WITHDRAWN`, ochrona z K88).
   **Każde odrzucenie refresha i każde wylogowanie zostawia linię w logu** (2026-10-13): `WARN` przy
   reuse (z liczbą odwołanych sesji, kiedy zużyty token zrotował i w co), `INFO` przy nieznanym albo
   wygasłym tokenie, przy powtórce wybaczonej w oknie łaski i przy `/logout`. Logujemy `userId` i `id`
   wiersza `refresh_tokens`, **nigdy** samego tokenu ani hasha. Bez tego „wylogowało mnie” było nie do
   odróżnienia od kliknięcia „Wyloguj” (sprawa Jokione z 2026-10-13).
2. **`AuthService` NIE jest `@Transactional` wokół całości** — w środku są wywołania zdalne
   (JWKS dostawcy, SMTP). DB tylko w wąskich transakcjach. Nie owijaj tego „dla porządku".
   To samo dotyczy `EmailCodeService` (poprawione 2026-09-24): metody `start*` były `@Transactional`
   i wołały SMTP w środku, trzymając połączenie z bazą przez cały round-trip (do 3 × 5 s timeoutu).
   Dziś kod zapisuje się w `TransactionOperations` wokół samego `replacePendingCode`, a mail idzie
   **po commicie**. Kolejność z §11 (2026-09-06) zostaje: `sendBudget` przed `budget.refill`,
   a zajęty adres dostaje wystawiony kod bez wysyłki.
   **Od 2026-10-19 (C7, #42) mail z kodem nie idzie w żądaniu**: `EmailCodeService` oddaje go do
   `config.mail.MailQueue` (do 2026-10-29 w `users.internal.mail`), czyli na własną pulę (od 2026-11-22
   `codeMailExecutor`, osobną od petycji: 2 wątki, kolejka 1000, `MAIL_CODE_QUEUE_*`; wcześniej wspólny
   `mailExecutor`), a `/email/start` odpowiada od razu po zapisie kodu.
   **Globalny budżet kodów** (2026-11-22, audyt): ponad limit na adres i na IP cały serwis wysyła najwyżej
   `AUTH_CODE_SENDS_GLOBAL_PER_HOUR` (1000) kodów na godzinę; dalej 429 z `Retry-After`, jak przy limicie adresu.
   Chroni nadawcę SES przed kodami rozsyłanymi na tysiące różnych adresów. Fail-open jak reszta limitów.
   **Pula dla adresów bez konta** (2026-12-21, audyt N1, decyzja usera): limit per IP (20/min = 1200/h) był wyższy
   niż globalny budżet, więc z jednego IP dało się losowymi adresami zablokować logowanie mailem wszystkim graczom.
   Kod logowania na adres **bez konta** najpierw bierze z osobnej puli `AUTH_CODE_SENDS_NEWCOMERS_PER_HOUR` (400/h).
   Po jej wyczerpaniu kod **po cichu nie wychodzi** (odpowiedź bez zmian, kod nie powstaje, globalny budżet nietknięty),
   więc istniejący gracze logują się dalej, a odpowiedź nie zdradza, czy konto istnieje. Limit na adres liczy się
   przed pulą, żeby zachowanie przy 6. prośbie było takie samo dla obu rodzajów adresów. Koszt: w trakcie ataku nowi
   gracze nie dostają kodu. Powód: test obciążenia
   (S3a) — przy ~40 kodach/s synchroniczny SMTP dawał p95 5,2 s i 503, choć backend i baza stały bezczynne.
   Chwilowy błąd dostawcy (np. limit SES na sekundę) kolejka ponawia w tle (`attempts` 3, przerwa
   `retry-delay` × numer próby); mail, którego nie da się zbudować, nie jest ponawiany. Nieudana wysyłka
   ląduje tylko w logu (bez adresu, `LogMasking`) — gracz po minucie prosi o nowy kod, jak przy zgubionym mailu.
   **503 `ProblemDetail` zostaje na pełną kolejkę** (`TaskRejectedException` w `AuthExceptionHandler`), nie 500
   z catch-alla: kod jest zapisany, ale nie wyszedł, więc klient może bezpiecznie poprosić o nowy — następny
   i tak zastępuje wiszący. Pula ma **sztywne** `maxPoolSize` = `pool-size`: przy ograniczonej kolejce domyślne
   „max bez limitu” z buildera mnożyłoby wątki zamiast odmawiać. Przy zamykaniu kolejka dostaje
   `await-termination-period` (20 s), więc blue/green nie gubi maili w locie. Ubocznie znika różnica czasu
   odpowiedzi między adresem zajętym (bez wysyłki) a wolnym przy zmianie e-maila. Mail eksportu danych
   (`AccountExportService`) idzie dalej prosto przez `MailOutbox`.
3. **Provisioning dzieje się przy logowaniu**, nie „przy pierwszym requeście". User istnieje,
   zanim powstanie jakikolwiek token. Dawny JIT provisioning i `UsersApi.getOrProvision`
   zostały usunięte — nie przywracaj ich. Konto porzucone na kroku nazwy kasuje nocny job (§7e);
   przesunięcie zakładania konta za krok nazwy odrzucono, bo wymagałoby tokenu bez usera.

`AccountService` robi resolve-or-create: po `(provider, subject)`, inaczej **link po
zweryfikowanym mailu** do istniejącego usera, inaczej nowy `User` + `UserIdentity`.
Ukryty adres Apple niczego nie dopasuje — drugie konto łączy potem `POST /api/me/account/identities`
(`IdentityLinkService`, decyzja 2026-10-19 w `decyzje.md`): weryfikacja `id_token` poza transakcją, przeniesienie
tożsamości jak przy zmianie adresu (delete + `flush()` + insert), odrzucone konto przez wspólne `AccountDeletion`.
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
z odmową** i bezpiecznik nigdy nie przepalał (poprawione 2026-08-23 po przeglądzie). **Próbę zajmuje się przed
porównaniem kodu, a kod zużywa jedną instrukcją** (audyt 2026-11, A1): `claimAttempt` to
`UPDATE … SET attempts = attempts + 1 WHERE attempts < 5 AND consumed_at IS NULL AND expires_at > now`, `markConsumed` to
`UPDATE … SET consumed_at WHERE consumed_at IS NULL`, a 0 wierszy to odmowa. Sprawdzenie w Javie i zapis osobno dawały
~N prób przy N równoległych żądaniach i dwie sesje z jednego kodu; dwa równoległe „zweryfikuj” z poprawnym kodem to
teraz jeden sukces i jedno 401 (decyzja usera 2026-11-10, D-24). Trzymaj tę własność przy każdej zmianie; do domknięcia zostaje
ujednolicenie komunikatu konfliktu (anty-enumeracja, `docs/todo.md` §6 K1).

**Maile wychodzą wyłącznie przez `config.mail.MailOutbox`** (2026-10-11, do `config` przeniesiony 2026-10-29): HTML w barwach aplikacji
(szablony `resources/mail/*.html`, wszystkie wstawki escapowane) plus wersja tekstowa, nadawca `MAIL_FROM_NAME`
(„Fiply”) przed `AUTH_MAIL_FROM`. Logo jest **hostowanym PNG** (`MAIL_LOGO_URL`, domyślnie ikona z landingu),
nie załącznikiem — mail zostaje lekki, a bez obrazków nagłówek i tak niesie napis „Fiply”; SVG odpada, bo Gmail
go nie wyświetla. Testy mockują `MailOutbox` i czytają `BrandedMail.text()`. Język maila z kodem: konto ma
własny `language`, a adres bez konta dostaje język z `Accept-Language` żądania (`Language.preferredIn`,
domyślnie EN) — aplikacja powinna wysyłać ten nagłówek z językiem telefonu. **Ten sam nagłówek przy
`/email/verify` i `/social` ustala język zakładanego konta** (2026-10-13). Wcześniej konto zawsze startowało
z EN, więc pierwszy mail z kodem szedł po polsku, a każdy następny już po angielsku. Istniejące konto
nagłówka nie słucha; język zmienia się wyłącznie przez `PUT /api/me/account/language`.

**Zmiana adresu e-mail to CZTERY kroki (rozszerzone 2026-09-13), nie dwa:** kod na **obecny** adres
(`/email/current/start`, `/email/current/verify`), dopiero potem nowy adres i kod na niego
(`/email/start`, `/email/verify`). Powód jest jeden i konkretny: bez pierwszej pary skradziona sesja
wyprowadzała adres z konta bez dotykania skrzynki właściciela. Trzy rzeczy, które to trzymają:

- **Kod potwierdzający obecny adres ma własny cel** — `EmailCodePurpose.EMAIL_CHANGE_CURRENT`.
  Gdyby leciał jako `EMAIL_CHANGE`, dałby się podać w kroku 4 jako potwierdzenie „nowego" adresu
  równego obecnemu; gdyby jako `LOGIN` — byłby kodem logowania. To ta sama zasada co niżej w pkt 1.
- **Zgoda mieszka w Redisie i wygasa sama** (`EmailChangeTicket`, `app.auth.email-change-ttl`,
  domyślnie 30 min), a krok 4 ją **zużywa**, więc druga zmiana zaczyna się od nowa. **Zgoda należy do
  sesji, nie do gracza** (audyt 2026-11-21): bilet pamięta `sid` sesji, która potwierdziła obecny adres,
  a kroki 3–4 przechodzą tylko z tej sesji albo z jej następcy po łańcuchu `rotated_to` (access token
  odświeża się w trakcie 30 minut). Wcześniej skradziona sesja mogła poczekać, aż właściciel sam
  potwierdzi adres, i przepiąć go na swój. Token bez `sid` nie potwierdzi adresu wcale. Lookup jest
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

**Konto dla recenzentów sklepów** (decyzja usera 2026-11-07). Google Play i App Store logują się kontem,
którego kod nie przychodzi mailem: `AUTH_REVIEW_EMAIL` + `AUTH_REVIEW_CODE` (sześć cyfr, bo tyle przyjmuje pole
w aplikacji; inny kod wywraca start). `start` dla tego adresu zapisuje **zwykły** kod logowania o stałej wartości
i nie wysyła maila, więc weryfikacja idzie tą samą ścieżką co zawsze: te same limity wysyłek i prób, ten sam
TTL, a kod istnieje tylko dla tego jednego adresu i nigdzie indziej nie przejdzie. Wartość kodu jest sekretem
(`${ZMIENNA}`), nie trzymamy jej w repo. Puste zmienne wyłączają mechanizm.
**Licznik błędów konta review** (2026-11-22, audyt, trop 6): zwykły limit prób liczy się per wystawiony kod, a
każdy nowy kod daje pięć prób więcej — przy stałym sekrecie to ~25 strzałów na godzinę. Dlatego
`ReviewAccountLock` liczy złe kody dla tego adresu w Redisie i **nowy kod go nie zeruje**: po
`AUTH_REVIEW_MAX_FAILURES` (10) w oknie `AUTH_REVIEW_FAILURE_WINDOW` (24 h) logowanie review odpada, także
poprawnym kodem. Blokada jest fail-closed (bez Redisa konto review nie wejdzie). Poza recenzją trzymaj
`AUTH_REVIEW_EMAIL` pusty.

Konto recenzenta i jego otoczenie zakłada `deploy/review-account.sql` (idempotentny): gracza `jamie_k`
na `review@fiply.app`, pięć kont z mailami `@demo.fiply.invalid` (nikt się na nie nie zaloguje), dwie grupy
w dwóch bieżących rozgrywkach, znajomych z jednym oczekującym zaproszeniem, typy na zakończone i nadchodzące
mecze oraz rynek sezonowy. Typy na zakończone mecze wstawia jako oczekujące, a rozlicza je prawdziwy silnik:
skrypt wypisuje mecze, a admin woła dla każdego `POST /api/admin/fixtures/{id}/settlement`
(rozliczenie jest idempotentne, cudzych typów nie zmienia). Punkty, rangi i odznaki idą zwykłymi zdarzeniami.

**Konta demo (`users.demo`) nie istnieją dla prawdziwych graczy**: nie ma ich w globalnym rankingu rang (każdy
widzi w nim tylko siebie spośród kont demo), nie da się ich znaleźć po nicku i nie liczą się do procentów typów
na meczu ani na rynku sezonowym. W zakładce „Znajomi" są, bo znajomi to wyłącznie konta demo.

**Skąd i kiedy gracz wchodzi** (decyzja usera 2026-11-07, po pytaniu „skąd to konto?”). Aplikacja nie wysyła
platformy ani wersji, więc `ClientKind` czyta zwykły `User-Agent`: `okhttp` to Android, `CFNetwork`/`Darwin`
to iOS, `Mozilla/` to przeglądarka, reszta `OTHER`. `PlayerSightingFilter` po każdym udanym żądaniu z JWT zapisuje
`users.last_seen_at`/`last_seen_client`, najwyżej raz na 10 minut na gracza (klucz `users:seen:<id>` w Redisie,
więc baza dostaje jeden zapis na kwadrans aktywności, nie na żądanie). `signup_client` wypełnia ten sam zapis,
ale tylko dla konta młodszego niż doba — konto sprzed wdrożenia nie dostaje jako „rejestracji” telefonu z dziś.
Panel widzi te pola w `GET /api/admin/users/{id}`. Wersji aplikacji nie znamy, dopóki aplikacja jej nie wyśle.

**Panel: co się zacięło.** `GET /api/admin/fixtures/unsettled` — mecze sprzed ponad 3 h z typami wciąż czekającymi
na punkty (bez wstrzymanych `PST`); zakończony na tej liście przegapił rozliczenie i naprawia go
`POST /api/admin/fixtures/{id}/settlement`. `GET /api/admin/health` — zdarzenia modułów bez zakończonego
listenera (jak metryka `events.publications.*`) i maile wysłane/porzucone od startu instancji (`MailQueue.stats`,
w pamięci, wdrożenie zeruje).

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
⚠️ **Sam `AFTER_COMMIT` połączenia nie oddaje** (audyt 2026-10, 2.1): Spring woła `afterCommit` przed
`afterCompletion`, a dopiero tam zamyka `EntityManager`, więc listener działa na wciąż pożyczonym połączeniu —
w `FriendNotifier` i `GroupNotifier` w wątku requestu. Dlatego każdy listener `AFTER_COMMIT` ma też `@Async`
(pula z `AsyncConfig`), a pilnuje tego `AfterCommitListenersTest`. Kolejność się nie zmienia: push dalej
wychodzi wyłącznie po udanym commicie.
**Powiadamiamy tylko tych, u których coś się zmieniło** — bez tego korekta VAR i ponowna dostawa
zdarzenia (at-least-once) wysyłały duplikaty wszystkim obstawiającym.
**Mecz odwołany to nie przegrana** — `push.settled.void.*`, nie `push.settled.lost.*`.

**Dwa zestawy tekstów, wybór per urządzenie** (2026-11-11, kontrakt z Patrykiem). `PushMessage` niesie stary
tekst (`titleKey`, `bodyKey`, `bodyArgs`) i opcjonalnie `richText` (`PushText`: klucze plus argumenty tytułu
i treści). `NotificationsApiImpl` daje `richText` tylko urządzeniu z `device_tokens.push_texts >= 2`, a to
pole ustawia `PUT /api/me/devices` (`pushTexts`, przy każdej rejestracji). Gdy brakuje danych do bogatszego
tekstu (np. nie znamy drużyn), `richText` jest `null` i wszyscy dostają stary push. FCM dostaje argumenty
tytułu jako `title_loc_args` (Android) i `title-loc-args` (iOS). Klucze `push_v2_*` i ich argumenty:

| klucz | argumenty |
|---|---|
| `push_v2_kickoff_title` | gospodarze, goście |
| `push_v2_kickoff_pick_body` / `push_v2_kickoff_body` | gole gospodarzy i gości z typu na wynik / brak (gracz nie typował wyniku) |
| `push_v2_goal_title` | gospodarze, gole gospodarzy, gole gości, goście |
| `push_v2_goal_body`, `_penalty_body`, `_own_body` | minuta, strzelec |
| `push_v2_goal_minute_body` | minuta (strzelca nie znamy) |
| `push_v2_settled_title` | gospodarze, gole gospodarzy, gole gości, goście |
| `push_v2_settled_won_body` | punkty, trafione, wszystkie |
| `push_v2_settled_perfect_body` | punkty |
| `push_v2_settled_lost_body` | — |
| `push_v2_cancelled_title` / `_body` | gospodarze, goście |
| `push_v2_postponed_title` / `_body` | gospodarze, goście |
| `push_v2_lineups_title` / `_body` | gospodarze, goście |
| `push_v2_corrected_title` | — |
| `push_v2_corrected_body` | gospodarze, gole gospodarzy, gole gości, goście, punkty |
| `push_v2_rank_first_title` / `_body` | ranga („Srebro III”, najwyższa „Fiply Elite”) |
| `push_v2_rank_up_title` / `_body`, `push_v2_rank_down_title` / `_body` | ranga poprzednia, ranga nowa |
| `push_v2_act_started_title` / `_body` | rok, akt („I”/„II”), ostatni dzień aktu („13.06”) |
| `push_v2_act_ending_title` / `_body` | rok, akt, liczba dni do końca, ostatni dzień aktu |
| `push_v2_act_ended_title` / `_body` | rok, akt, ranga końcowa, pierwszy dzień aktu II |
| `push_v2_season_ended_title` / `_body` | rok, ranga końcowa, pierwszy dzień nowego sezonu |
| `push_v2_no_group_title` / `_body` | — |

Pushe rang (kategoria `RANKS`) mają tytuł i treść z **tymi samymi argumentami** i idą **wyłącznie na urządzenia
z `pushTexts >= 3`** (`PushTexts.RANKS`, `PushMessage.requiringPushTexts`; buildy iOS 4 / Android 9 tych kluczy nie
znają, więc nie dostają nic — decyzja Patryka 2026-12-10), a w `data`
niosą `type` (`RANK_FIRST`, `RANK_UP`, `RANK_DOWN`, `ACT_STARTED`, `ACT_ENDING`, `ACT_ENDED`, `SEASON_ENDED`),
`seasonKey` i — gdy push odpowiada zdarzeniu z `/api/me/rank/events` — `eventId`.

Ustalenia, które teksty aplikacji zakładają:
- **Minuta** to tekst bez apostrofu: `45` albo `90+3`.
- **Strzelec gola** pochodzi z ostatniego gola na osi zdarzeń, które polling na żywo zapisuje razem z wynikiem.
  Gole liczymy bez niestrzelonych karnych i bez serii rzutów karnych. Gdy liczba goli na osi nie zgadza się
  z wynikiem (oś nie nadąża albo VAR cofnął gola), nie zgadujemy strzelca. Wysyłamy wtedy
  `push_v2_goal_minute_body` z minutą meczu.
- **„Trafione z wszystkich”** liczy zakłady meczowe gracza z rozliczeniem innym niż VOID, a trafiony to taki
  z punktami.
- **Komplet** (`perfect`) oznacza, że każdy taki zakład ma maksimum punktów. Sam zwycięzca przy typie
  na wynik to trafienie, ale nie komplet.
- **Korekta** zachodzi, gdy zmienia się rozliczenie zakładu, który miał już wynik. Wszystko na VOID daje
  `push_v2_cancelled_*` także przy korekcie.
- **Wynik w tytule rozliczenia** to wynik meczu z listy meczów, ten sam, który gracz widzi w aplikacji.

**Gol wykrywamy jako zmianę wyniku, ale tylko gdy suma goli WZROSŁA** (poprawione 2026-08-23). Polling na
żywo zapisuje wynik i zdarzenia meczu w jednej transakcji, więc push gola czyta już aktualną oś zdarzeń.
Stąd `FixtureScoreChangedEvent` publikowany
przez `FixtureSyncWriter.upsertFixture` po porównaniu goli sprzed i po aktualizacji.
Samo „coś się zmieniło" nie wystarczyło: mecz przed gwizdkiem ma gole `null`, więc pierwszy odczyt
`0:0` wyglądał jak gol i wysyłał „GOL!" na stanie bezbramkowym, a korekta VAR w dół (2:1 → 1:1)
robiła to samo dla gola, którego cofnięto.

**Start meczu to przejście `UPCOMING`/`POSTPONED` → `LIVE` w `upsertFixture`** (2026-09-28,
`FixtureKickedOffEvent`), czyli ta sama ścieżka co gol, więc push przychodzi z opóźnieniem pollingu na
żywo (do minuty). Mecz wznowiony po przerwaniu (`ABANDONED` → `LIVE`) startu nie ogłasza. Push niesie
nazwy obu drużyn jako argumenty (`push_kickoff_*`), a wychodzi tylko do obstawiających.

**Co user dostaje, wybiera user — jeden przełącznik na rodzaj pusha.** `notification_settings` trzyma
przełącznik per `PushCategory` (`match_start`, `match_goals`, `match_results`, `friends`, `groups`), a
`NotificationsApi.send` odsiewa po kategorii **zanim** dotknie tokenów. Brak wiersza = wszystko włączone,
więc świeże konto nie musi nic wołać. **Przełącznik wchodzi razem ze swoim pushem, nie wcześniej**
(decyzja usera 2026-09-28, K74): z sześciu rodzajów z decyzji aplikacji są gol, start meczu, wynik
i znajomi, a od 2026-10-05 także **grupa: push A do właściciela, gdy ktoś sam dołączy kodem**
(`push.group.joined.*`, argumenty: nick i nazwa grupy; `GroupNotifier` w `groups`, po commicie). Kartka
czeka na zdarzenia na żywo (P2-1). Od 2026-11-12 jest **push B: zaproszenie konkretnego gracza do grupy**
(`push_group_invited_title` / `_body`, argumenty: nick zapraszającego i nazwa grupy, `data.type = GROUP_INVITED`
z `groupId` i `userId` zapraszającego; kategoria `GROUP_INVITED`, przełącznik `groupInvites`, w `PUT` opcjonalny,
K162 w `decyzje.md`). Od 2026-11-13 jest **push C: składy ogłoszone** do wszystkich, którzy obstawili mecz, póki
typy są otwarte — **wyłącznie na urządzenia z `pushTexts >= 2`** (`push_v2_lineups_title` / `_body` z drużynami
w tytule i treści; starsze buildy nie mają tych tekstów, więc nie dostają nic — `PushMessage.richOnly`), `data.type = LINEUPS_ANNOUNCED`
z `fixtureId`; kategoria `MATCH_LINEUPS`, przełącznik `matchLineups`, w `PUT` opcjonalny; `LineupNotifier`
w `predictions`). Od 2026-12-10 są **pushe rang i sezonów** (kategoria `RANKS`, przełącznik `ranks`, w `PUT`
opcjonalny, tylko `pushTexts >= 2`; `RankNotifier` i `RankAnnouncementJob` w `ranks`, §11 2026-12-10). Od 2026-12-22 jest **push do gracza bez grupy**
(kategoria `NO_GROUP`, `data.type = NO_GROUP`, `NoGroupPushJob` w `groups`): raz na osobę, najwcześniej 24 h po
założeniu konta, tylko między 10:15 a 19:15 czasu Warszawy, dla aktywnych z wybraną nazwą, którzy nadal nie są
w żadnej grupie. Idzie wyłącznie na `pushTexts >= 5` (`PushTexts.NO_GROUP`), a `NotificationsApi.reachable` pomija
resztę **przed** zapisem do `no_group_pushes`, żeby stary build nie zużył jedynej szansy. Zapis idzie przed wysyłką
(najwyżej raz, nie co najmniej raz). Osobnego przełącznika nie ma: wyłącza go `groupInvites`. Od 2026-12-31 jest **push o odznace miesiąca** (kategoria
`BADGES`, przełącznik `badges`, w `PUT` opcjonalny, tylko `pushTexts >= 4`, `data.type = BADGE_EARNED` z `badgeKey`;
`BadgeNotifier` w `achievements`, tekst składa backend w kluczach `push_v2_announcement_*`). O odznakach
z `/api/me/achievements` pusha nie ma (decyzja aplikacji 71), a pusha o otwarciu rynku **nie będzie**. Dokładając kategorię, dokładasz **wartość enuma, kolumnę, pole w `PushSwitches`
i w kontrakcie ustawień naraz** — `allows(...)` jest `switch`em bez `default`, więc kompilator przypomni
o reszcie. Pola w `PUT` są wymagane wszystkie poza `groupInvites`, `matchLineups`, `ranks` i `badges`: nowy przełącznik dokładaj jako
opcjonalny (brak pola = bez zmian), inaczej wydana aplikacja dostanie 400 przy zapisie ustawień.
Wyłączenie obu wycisza push **bez wyrejestrowywania urządzenia** — po ponownym włączeniu
po prostu działa.

**Wyciszenia nie ma** (usunięte 2026-10-14, aplikacja z niego zrezygnowała). Kolumny `muted`
i `muted_until` z V6 zostały w `notification_settings` (domyślnie `false`/`null`), ale encja ich nie
mapuje i nikt ich nie czyta — przed usunięciem nikt na prod ani dev nie był wyciszony. Skasować je
można osobną migracją, gdy żadna wdrożona wersja już ich nie zna.

**Wybór sendera zależy od konfiguracji, nie od kolejności beanów.** `FcmPushSender` wstaje, gdy
ustawiono `FCM_CREDENTIALS_PATH` albo `FCM_CREDENTIALS_B64`; bez nich wstaje `LoggingPushSender`,
który tylko loguje, co poszłoby na telefon. Oba mają `@ConditionalOnExpression` na tej samej
właściwości — **nie `@ConditionalOnMissingBean`**, bo ten na skanowanym komponencie zależy od
kolejności rejestracji i bywa niedeterministyczny.
**Na profilu `prod` brak obu zmiennych blokuje start** (`ProductionConfigurationCheck`, decyzja usera
2026-11-11, D-21): `LoggingPushSender` na produkcji to po cichu martwe pushe.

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
Wyjątek (decyzja usera 2026-10-29): **HTTP 404 bez kodu messaging** też kasuje token. FCM odpowiada na martwy
token 404 z treścią oznaczoną jako gzip, której `google-http-client` nie umie odczytać (`ZipException: Not in
GZIP format` w logu), więc `UNREGISTERED` ginie, a token zostawał na zawsze. Ten sam 404 dałby zły
identyfikator projektu Firebase — dlatego fallback działa tylko, gdy w tej samej paczce coś doszło albo
paczka ma jedną wiadomość; 404 na całej paczce nie czyści nikomu urządzeń.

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

**Wymagalność i `null` w kontrakcie (2026-11-15, #40, K115).** Jackson zawsze wysyła klucz, także z `null`,
więc `RecordSchemaNullability` (`config`) oznacza **każde pole rekordu odpowiedzi jako `required`**.
Schematy, które trafiają do ciała żądania (także pośrednio), zostają bez tego, bo tam pominięte pole coś znaczy.
Pole, które **może** być `null`, nosi JSpecify **`@Nullable`** przy typie komponentu (`@Nullable Integer roundsTotal`),
a customizer zamienia je na `type: [X, "null"]` albo, dla `$ref`, na `anyOf: [{$ref}, {type: "null"}]` (OpenAPI 3.1).
**Zasada właściciela: w razie wątpliwości `@Nullable`.** Kontrakt może zawyżać nullowalność, ale nie może jej zaniżać,
bo wtedy kompilator aplikacji przestaje ostrzegać. `OpenApiContractTest` czerwieni się na polu odpowiedzi bez
`required` i na opisie mówiącym o `null` („null when…”) przy typie bez `null`. **Nowy rekord odpowiedzi:
przy każdym polu obiektowym zdecyduj o `@Nullable`.**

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

### 7g. Petycje na stronie (decyzje usera 2026-10-29)

Moduł `petitions` zbiera podpisy pod petycjami kibiców z podstron fiply.app. Pierwsza to `lewandowski-2020`
(Złota Piłka 2020): strona PL `/lewandowski-zlota-pilka-2020` i EN `/en/lewandowski-ballon-dor-2020`, wspólna
baza i jeden licznik. Petycja to wpis w enumie `Petition` (slug, wersja treści zgód, strona w każdym języku),
tabeli katalogu nie ma. Progi (20 200 / 100 000 / 550 000) zna wyłącznie front.

- **Double opt-in.** `POST /api/petition-signatures` zapisuje podpis i wysyła mail z linkiem
  `?confirm=<token>` na stronę petycji w języku podpisu. Strona woła `POST …/confirm`. Licznik
  (`GET /api/petitions/{slug}`) liczy **wyłącznie potwierdzone** podpisy. Potwierdzenie przez `GET`
  w linku odpada, bo skanery poczty otwierają linki i potwierdzałyby za ludzi.
- **Bez wycieku.** Podpis zawsze odpowiada 202, a mail idzie przez `MailQueue`, więc ani treść, ani czas
  odpowiedzi nie zdradzają, czy adres już podpisał. Ponowny podpis przed potwierdzeniem wysyła świeży link
  najwyżej raz na `resend-spacing` (10 min) i nadpisuje dane; wcześniejszy link przestaje działać.
  Potwierdzonego podpisu nic nie zmienia. Odstęp sprawdza warunkowy `UPDATE` w jednej instrukcji.
- **Token** ma 32 losowe bajty, w bazie leży tylko jego SHA-256. Ten sam token z linku `?withdraw=`
  wycofuje podpis (twardy `DELETE`) w każdej chwili. Niepotwierdzony podpis po `confirm-ttl` (7 dni) przestaje
  się dać potwierdzić i kasuje go nocny `UnconfirmedSignatureCleanupJob`.
- **Dwie zgody, jedna wymagana.** `signed` (wymagany checkbox) to podpis **razem ze zgodą na przekazanie
  imienia, kraju i miasta organizatorowi plebiscytu**. Celowo nie ma trzeciego checkboxa (decyzja usera),
  bo podpis, którego nie wolno przekazać, nie ma sensu. `marketingConsent` jest osobny, niezaznaczony
  i nie warunkuje podpisu (art. 7 ust. 4 RODO). Przy podpisie zapisujemy `consent_version` (wersję treści
  zgód z enumu) — zmiana tekstu checkboxów na stronie = nowa wersja w `Petition`. Zgoda marketingowa
  zaczyna obowiązywać dopiero po potwierdzeniu adresu (`confirmed_at`).
- **Adresy e-mail nigdy nie wychodzą od nas.** Z petycją idą tylko imię, kraj i miasto.
- **Podpisujący nie są kontami**, więc nie ma tu `PersonalDataContributor` ani sprzątania na `UserDeletedEvent`.
  Prawo do usunięcia realizuje link wycofania. Mailingu marketingowego jeszcze nie ma — kiedy powstanie,
  każdy mail musi mieć link wypisania, który zdejmuje samą zgodę marketingową.
- **Limit zapytań:** `/api/petition-signatures` leży pod `AuthRateLimitFilter` (20/min na IP, **wspólny
  kubełek** z logowaniem). Licznik (`/api/petitions/*`) celowo nie ma limitu, bo czyta go każde wejście
  na stronę. Ryzyko: przy fali udostępnień za jednym CGNAT-em operatora komórkowego część podpisów dostanie
  429. Jeśli to wyjdzie w praktyce, następny krok to osobny, wyższy limit, nie zdejmowanie limitu.
- **Globalny budżet maili petycji** (2026-11-22, audyt, trop 5; decyzja usera: 500/h i 3000/dobę,
  `PETITIONS_MAILS_PER_HOUR`/`_PER_DAY`). Formularz wysyła maila na dowolny adres, więc sam limit na IP
  pozwalał z kilku adresów zjeść dzienny limit SES i reputację nadawcy, od którego zależy logowanie.
  `PetitionMailBudget` (Lua w Redisie, oba okna sprawdzane i liczone atomowo) odmawia **przed** zapisem
  podpisu: 429 z `Retry-After`, strona pokazuje swój komunikat „za dużo prób”. Fail-open.
- **Turnstile** (Cloudflare, 2026-11-22): `captchaToken` z widżetu sprawdzamy w `siteverify`, gdy ustawiony
  jest `TURNSTILE_SECRET`; pusty sekret wyłącza sprawdzanie. Brak lub zły token → 400. Cloudflare
  nieosiągalny → przepuszczamy (fail-open, budżet i tak trzyma). **Kolejność włączania:** najpierw klucz
  witryny w `fiply-web` (`TURNSTILE_SITE_KEY` w `src/sections/petition.ts`), dopiero potem sekret na serwerze —
  odwrotnie każdy podpis dostałby 400.
- **Zaproszenie po nazwie** (`POST /api/me/friends/by-login`, K126) leży pod tym samym filtrem i kubełkiem —
  bez limitu dałoby się nim sprawdzać, które nazwy istnieją. Ten sam kompromis CGNAT co wyżej.

### 7e. Usunięcie konta (decyzja 2026-08-22)

`DELETE /api/me/account` **anonimizuje** (§8), nie kasuje: `login`/`email` na wartości
techniczne, awatar (`avatar_*`) na `null`, `status = DELETED`, kasacja `user_identities` (żaden dostawca
nie wejdzie już na to konto), rewokacja refresh tokenów i kasacja kodów z maila (własnych i `LOGIN` na ten adres —
inaczej adres zostawał w `email_login_codes`). Wygasłe refresh tokeny i kody (dobę po `expires_at`) kasuje nocny
`ExpiredCredentialsCleanupJob` (05:20). **Punkty i predykcje zostają** — inaczej
posypałyby się cudze rankingi.

**Sprzątanie w innych modułach idzie zdarzeniem `UserDeletedEvent`, nie zapytaniem.** `users`
tylko ogłasza fakt, a nasłuchujący sprzątają u siebie: `groups` kasuje członkostwa, a grupę, w której
usunięty był sam, **kasuje razem z nim**, `friends` kasuje znajomości, zaproszenia i osobisty link,
`notifications` kasuje device-tokeny i ustawienia,
`ranks` kasuje rangę z historią, `achievements` kasuje odznaki, `blocks` kasuje blokady ustawione przez gracza
i przeciw niemu (sekcja eksportu `blocks` niesie tylko te pierwsze).
**Dokładając moduł z danymi per user, dopisz go do tej listy** — `leaderboard` wypadł z niej przy
pierwszym podejściu i usunięte konto zostawało w (usuniętym 2026-10-14) globalnym rankingu jako wiersz
z samym UUID (przegląd 2026-08-23).

**Skasowane dane nie mogą odrosnąć.** Typy usuniętego gracza zostają i rozliczają się dalej, więc
`UserPointsRecalculatedEvent` przychodzi także po `UserDeletedEvent` (albo przed nim, bo oba idą async).
`ranks` odbudowywał wtedy rangę i w globalnym rankingu pojawiał się `deleted_…` (zgłoszenie 2026-11-07).
Tak samo odrastały odznaki. Dlatego `RankService.recalculate` i `AchievementService.unlockEarned` dla
nieaktywnego gracza tylko kasują, a `forget` bierze tę samą blokadę gracza, żeby przeliczenie, które zaczęło się
przed usunięciem, nie zapisało nic po sprzątaniu. Dawne wiersze skasowała `V39__ranks_achievements_forget_deleted_players`. **Listener, który na zdarzeniu o punktach albo typach coś
zakłada, sprawdza, czy gracz jest aktywny.**

**Gracz prowadzący grupę z innymi osobami nie usunie konta, dopóki jej nie przekaże** (decyzja usera
2026-09-28, K72). Odmowa to 409 z `reason: GROUPS_TO_HAND_OVER` i listą `groups` (`id`, `name`). Grup
**nie da się rozwiązać** (§11), więc to jedyny sposób, żeby grupa nie została bez nikogo, kto ją prowadzi.
`users` nie może zapytać `groups` o własność (cykl: `groups` zależy od `users`), więc pytanie odwraca
interfejs **`shared.LedGroups`**, implementowany przez `groups` — ta sama sztuczka co `PlayerActivity`
niżej. Sprawdzenie i zdarzenie to dwa momenty, więc między nimi ktoś może dołączyć do grupy, w której
gracz był sam; wtedy `groups` przy sprzątaniu **przekazuje ją najdłużej obecnemu członkowi**, zamiast
ją kasować albo zostawiać bez właściciela. To siatka bezpieczeństwa, nie ścieżka, którą obsługuje front.

**Access token usuniętego konta przestaje działać od razu** (audyt 2026-11-21, wcześniej „świadoma luka”
15 minut). Po commicie usunięcia `SuspendedAccounts.markDeleted` stawia znacznik z TTL access tokenu, a
`SuspendedAccountFilter` odbija nim każde żądanie (401 `ACCOUNT_DELETED`). Bez tego przez kwadrans dało się
ponownie zarejestrować urządzenie, zapisać ustawienia czy zgłosić gracza, a sprzątanie na `UserDeletedEvent`
już się odbyło, więc te wiersze zostawały na zawsze. Znacznik jest fail-open jak zawieszenie: przy
niedostępnym Redisie wraca stara szpara, nic więcej.

**Porzucone rejestracje sprząta serwer** (decyzja usera 2026-10-11). Od tej daty „Anuluj” na kroku nazwy w
aplikacji tylko wylogowuje (`POST /api/auth/logout`), a konto z wygenerowaną nazwą zostaje. Nocny
`AbandonedSignUpCleanupJob` (05:10, `ACCOUNT_ABANDONED_SIGN_UP_CRON`) kasuje je twardo, gdy konto ma `login_generated`, status `ACTIVE`, jest starsze niż
`ACCOUNT_ABANDONED_SIGN_UP_TTL` (30 dni) i `PlayerActivity` nic nie zgłasza. Warunki są sprawdzane
ponownie w transakcji każdego konta, bo gracz mógł w międzyczasie wybrać nazwę. Do tego czasu takie konto
jest niewidoczne: typy, grupy i znajomi odbijają `NICKNAME_REQUIRED`, a ranking bierze się z punktów.

**Porzucone konto job kasuje twardo** (`SignUpAbandonService.removeAbandoned`). Endpoint
`DELETE /api/me/account/sign-up` (decyzja 2026-09-28) usunięto 2026-10-14, bo aplikacja go nie woła.
Twarde skasowanie jest bezpieczne **wyłącznie** dla konta, które nic po sobie nie zostawiło: bez typu
i bez członkostwa w grupie. Te dwa fakty leżą w `predictions` i `groups`, a `users` nie może ich zapytać
(cykl), więc pytanie odwraca interfejs **`shared.PlayerActivity`** — ta sama sztuczka co
`PersonalDataContributor` (§7f). Kasowane są `users`, `user_identities`, `refresh_tokens` i kody
(własne plus `LOGIN` na ten adres), a potem leci **ten sam `UserDeletedEvent`**, więc urządzenia,
ustawienia pushy i reszta sprzątają się tą samą drogą co przy usunięciu konta.
**Dokładając moduł, w którym gracz może zostawić ślad, którego nie wolno skasować twardo (typ, wynik,
członkostwo), dopisz mu `PlayerActivity`** — inaczej job skasuje konto, na które ten ślad wskazuje.
Ustawień i tokenów urządzeń to nie dotyczy: te sprząta zdarzenie.

---

## 8. Sekrety i dane wrażliwe

Trzy różne kategorie — nie mieszać:

**Sekrety aplikacji** (klucz API-Football, hasła do baz, `AUTH_RSA_PRIVATE_KEY`, SMTP, klucz FCM):
- NIGDY w kodzie, w commitowanym `application.yaml`, w `docker-compose.yml` z wartościami,
  ani w obrazie Dockera. Konfiguracja czyta wszystko przez `${ZMIENNA}` — trzymaj tak.
- Dev: `.env` (szablon `.env.example`), w `.gitignore`. Compose czyta go sam.
- Serwer (decyzja usera 2026-10-14): `/srv/fiply-<env>/.env`, właściciel `deploy`, uprawnienia `600`.
  **Źródłem prawdy jest menedżer haseł** (osobny wpis dla dev i prod), a `.env` na serwerze to jego kopia
  robocza. Zmiana sekretu = najpierw menedżer, potem `.env`, potem wdrożenie. Bez kopii poza serwerem
  utrata serwera kasuje m.in. `AUTH_RSA_PRIVATE_KEY`, a z nim wszystkie sesje graczy.
  **Nie zostawiaj kopii `.env.before-*`** obok — to dodatkowe egzemplarze sekretów, także tych już
  wymienionych. Kopię przed zmianą trzymaj w menedżerze haseł.
- GitHub sekretów aplikacji **nie dostaje** — bramka SSH wpuszcza Actions tylko do `receive|deploy|rollback`,
  a obraz jest ten sam na dev i prod; różni się wyłącznie `.env`.
- Na później: Docker secrets (`/run/secrets` + `spring.config.import=configtree:`) dla klucza RSA i hasła do
  bazy, żeby nie były zmiennymi środowiskowymi widocznymi w `docker inspect`; SOPS + age, gdy dojdzie druga
  osoba do backendu. Vault i inne menedżery sekretów to przy jednym serwerze przerost.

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
  **Access log Caddy'ego trzyma adres IP** (dana osobowa) — dlatego retencja 30 dni i redakcja nagłówków
  z poświadczeniami (`docs/agent/infra.md`, „Logi”). Nie włączaj `log_credentials` i nie wydłużaj retencji bez powodu.

---


# Do ustawienia — czego kod nie zrobi sam

Stan na 2026-10-05. Lista dla człowieka: konfiguracja, reset bazy, zmiany po stronie aplikacji
i decyzje, na które czeka praca. Po wykonaniu punktu odhacz go albo usuń.

Szczegóły techniczne są w `CLAUDE.md`, lista pracy w `todo.md`. Sprawy sprzed wdrożenia, które nie
wynikają z ostatnich zmian (plan API-Football, SES, kopie zapasowe, monitoring, CI), są w
`prod-readiness.md`, sekcja **O**. Tutaj ich nie powtarzam.

---

## 0. Następne kroki (stan na 2026-10-11)

Zrobione 2026-10-10/11: domena `fiply.app` (OVH, skrzynka `contact@` + aliasy `support@`, `privacy@`, `noreply@`,
`kontakt@`), SES w produkcji (O-2), serwer `fiply-prod` (§2), landing z `/privacy` i `/delete-account` pod
https://fiply.app, repo przeniesione do organizacji `fiply-organization` (`fiply-backend`, `fiply-web`, `fiply-app`).

- [x] **GitHub (2026-10-12):** sprawdzić, że ty i Patryk macie 2FA na kontach, potem w organizacji Settings → Authentication
      security → Require two-factor authentication (bez 2FA GitHub usuwa członka z organizacji).
- [x] **GitHub (2026-10-12, zielone):** raz odpalić CI po przeniesieniu: `gh workflow run ci.yml --repo fiply-organization/fiply-backend`.
- [x] **Decyzja (2026-10-11): najpierw testy bez firmy, spółka za ~2–3 miesiące** (gdy projekt ruszy na serio).
      Konta w sklepach na razie osobiste, bez zarabiania (w UE deklaracja „nie jestem przedsiębiorcą” w DSA,
      więc bez publicznego adresu). Potem aplikacje przechodzą na konta spółki.
- [x] **Logo nadawcy w Gmailu** (2026-10-11): konto Google na `noreply@fiply.app` ze zdjęciem = logo, widoczność
      „Każdy”. Działa tylko w Gmailu; hasło i 2FA w menedżerze haseł.
- [ ] **Po starcie: DMARC `p=quarantine`, potem BIMI** — logo nadawcy we wszystkich skrzynkach. Wymaga logo w SVG Tiny PS,
      rekordu `default._bimi.fiply.app` i certyfikatu VMC (znak towarowy) albo CMC (logo w użyciu od roku). Sprawa dla spółki.
- [x] **Konta osobiste na Patryka** (2026-10-11) — jego nazwisko jest wydawcą w sklepach.
- [ ] **Administrator danych w `/privacy`:** dziś Karol Wojnar, wydawca to Patryk — ustalić: Karol, Patryk albo
      obaj jako współadministratorzy (art. 26 RODO), i poprawić stronę.
      Login kont: `contact@fiply.app` (e-mail nie zmienia właściciela; Apple i Google weryfikują osobę dokumentem).
      Drugą osobę dodać jako członka zespołu (App Store Connect / użytkownicy Play Console), nie dzielić hasła.
- [x] **Google Play Console** założone i opłacone 2026-10-11 (konto osobiste na `contact@fiply.app`),
      czeka na weryfikację tożsamości Patryka.
- [x] **Apple Developer Program** aktywny 2026-10-11 (indywidualny, Patryk, `contact@fiply.app`).
      `APPLE_TEAM_ID=UQWKFNH6ZB` (wartość publiczna, idzie do `.env` na `fiply-prod`).
- [ ] **Apple Developer Program** (99 USD/rok) i **Google Play Console** (25 USD) jako osoba prywatna. Testy:
      TestFlight i zamknięte testy Google (12 testerów przez 14 dni to i tak warunek publikacji z konta osobistego —
      zbierać chętnych od razu). W sklepach: polityka `https://fiply.app/privacy`, usuwanie konta
      `https://fiply.app/delete-account`, kontakt `support@fiply.app`.
- [ ] **Od Patryka:** client ID Google i Apple (`GOOGLE_CLIENT_IDS`, `APPLE_CLIENT_IDS`), service account Firebase
      (`FCM_CREDENTIALS_B64`), `APPLE_TEAM_ID` i `ANDROID_CERT_SHA256` (linki zaproszeń).
- [ ] **Przeczytać `/privacy`** i potwierdzić: administrator = właściciel kont, wiek 16+, ścieżka w aplikacji
      Ustawienia → Konto → Eksportuj dane / Usuń konto (potwierdzić z Patrykiem).
- [ ] **Później, przy zakładaniu spółki:** umowa wspólników, sp. z o.o. przez S24, przeniesienie praw do kodu
      i domeny na spółkę, D-U-N-S, konta organizacji, transfer aplikacji, `/privacy` na spółkę.
      ⚠️ **Apple: konwersja konta, nie transfer aplikacji.** Apple pozwala zamienić członkostwo osobiste na organizację
      (przez wsparcie Apple Developer, z D-U-N-S) z zachowaniem Team ID — wtedy `sub` z Sign in with Apple się
      nie zmienia. Transfer aplikacji na inne konto zmienia `sub` (jest per zespół, a `user_identities` wiąże konto
      po `(provider, subject)`) i wymagałby migracji identyfikatorów Apple (transfer identifier, 60 dni).
      Potwierdzić z Apple przed rozpoczęciem.
- [x] **Backend na `fiply-prod` w etapie testowym** (działa od 2026-10-11 pod `https://dev-api.fiply.app`) (mock API-Football, prawdziwy SES) — kroki w §2 „Etap testowy”.
      Aplikacja Patryka na 2026-10-11 nie woła jeszcze API (same mocki), więc integruje się z tym serwerem.
- [ ] **API-Football Pro** — kupić dopiero przed testami zamkniętymi (płatne co miesiąc).
- [x] **Prod na prawdziwym API** (2026-10-12): `/srv/fiply-prod` pod `https://api.fiply.app`, plan Pro (O-1), klucz
      wpisany ręcznie w `.env`, nowy `AUTH_RSA_PRIVATE_KEY` i hasło bazy, SES skopiowany z deva.
- [ ] **Po pierwszej nocy na prod:** checklista P2-1 (`prod-readiness.md`) — terminarz sezonu, statystyki zawodników
      i poprzednie sezony schodzą dopiero o 04:15–04:50. Potem backupy (O-3), monitoring (O-4), zamrożenie migracji (O-5).
- [ ] **`GOOGLE_CLIENT_IDS` puste na prod i dev** — logowanie przez Google nie zadziała, dopóki Patryk nie poda identyfikatorów.

## 1. Lokalnie, na komputerze deweloperskim

- [ ] **`docker compose down -v` jeszcze raz** — 2026-10-05 zmieniły się `V2` (`login_generated` domyślnie
      `FALSE`), `V3` (`search_name`, `history_synced_at`, `season_team_results`, `clean_sheet_backlog`,
      `elapsed_extra`), `V5` (`held_at`) i `V6` (przełącznik `groups` zamiast `achievements`).

- [ ] **`docker compose down -v`** przed najbliższym `docker compose up`. Zmieniły się migracje
      `V4` (zniknęło `groups.ruleset_id`, grupa śledzi sezony), `V5` (unikat `season_market_results`,
      `user_predictions.max_points` i `fixture_season_year`), `V6` (przełączniki
      `match_start` i `friends`) i `V7` (ranga napisana od nowa pod sezony rang), a doszła `V9` (znajomi),
      więc Flyway odrzuci starą bazę. Do tego stare typy kartek (`UNDER_3`, `OVER_3`) nie dadzą się odczytać.
      Uwaga: to kasuje lokalne dane, łącznie z kontami testowymi.
- [ ] W `.env` możesz dopisać `PUBLIC_URL=http://localhost:8080`. To wartość domyślna, więc
      bez wpisu też działa. Mail z linkiem do eksportu danych zobaczysz w Mailpicie
      (`http://localhost:8025`).

## 2. Serwer produkcyjny

- [ ] **Serwer `fiply-prod` stoi** (Hetzner CX33, Helsinki, `62.238.4.89` / `2a01:4f9:c015:cb90::1`, od 2026-10-11).
      Logowanie wyłącznie `ssh -i ~/.ssh/fiply_prod deploy@62.238.4.89`; `root` i hasła są wyłączone
      (`/etc/ssh/sshd_config.d/10-fiply.conf`). Docker, swap 2 GB, automatyczne łatki bezpieczeństwa.
      DNS `fiply.app` i `www` (A/AAAA) wskazuje na serwer.
- [x] ~~**Landing działa z tymczasowego Caddy'ego**~~ (zastąpiony Caddym z compose 2026-10-11) (kontener `fiply-landing`, strona w `/srv/fiply-web`, Caddyfile
      w `/srv/fiply-landing`). Compose stawia własnego Caddy'ego na tych samych portach, więc **przed pierwszym
      `docker compose up` usuń tymczasowy**: `docker rm -f fiply-landing`. W `.env`: `SITE_ADDRESS=fiply.app` (bez
      `www`, przekierowanie `www` robi Caddyfile), `WEB_DIST_PATH=/srv/fiply-web`, a API ma osobny host (`API_ADDRESS`).
      Aktualizacja strony: z `D:\fiply-web` skopiować pliki do `/srv/fiply-web` (opis w README tego repo).

### Etap testowy: backend z mockiem API-Football

Profil `prod`, prawdziwy SES i HTTPS, tylko dane piłkarskie z mocka (2 ligi, ~2 mecze zawsze na żywo).
Mailpit nie wstaje. Wszystko jako `deploy`, w `ssh.exe deploy@62.238.4.89`.

- [x] **1–2. Kod na serwerze** (2026-10-11): `/srv/fiply-dev`, wysyłany z komputera, bo organizacja ma wyłączone
      deploy keys (`HTTP 422: Deploy keys are disabled`), a na serwerze nie trzymamy poświadczeń do GitHuba:
      ```
      git archive --format=tar HEAD | ssh.exe deploy@62.238.4.89 'tar -C /srv/fiply-dev -xf -'
      ```
      Produkcja dostanie osobny katalog `/srv/fiply-prod`, a w `.env` `COMPOSE_PROJECT_NAME=fiply-prod`. Klucz `~/.ssh/fiply_backend` na serwerze
      został wygenerowany, ale nie jest nigdzie dodany — gdyby kiedyś `git pull`, trzeba włączyć deploy keys
      w ustawieniach organizacji.
- [x] **3. `.env`** — `cp .env.production.example .env`, `chmod 600 .env`, a w nim:
      ```
      COMPOSE_PROFILES=proxy,mock
      SPRING_PROFILES_ACTIVE=prod
      SITE_ADDRESS=fiply.app
      API_ADDRESS=dev-api.fiply.app
      PUBLIC_URL=https://dev-api.fiply.app
      WEB_DIST_PATH=/srv/fiply-web
      CORS_ALLOWED_ORIGINS=https://fiply.app
      APPLE_TEAM_ID=UQWKFNH6ZB
      POSTGRES_PASSWORD=<openssl rand -hex 32>
      AUTH_ISSUER=https://dev-api.fiply.app
      AUTH_RSA_PRIVATE_KEY=<jedna linia, niżej>
      AUTH_MAIL_FROM=noreply@fiply.app
      APPLE_CLIENT_IDS=com.fiply.app
      MAIL_USERNAME=<SES SMTP z menedżera haseł>
      MAIL_PASSWORD=<SES SMTP z menedżera haseł>
      FOOTBALL_ALLOW_MOCK=true
      API_FOOTBALL_KEY=mock
      API_FOOTBALL_BASE_URL=http://football-mock:8080
      FOOTBALL_SYNC_LEAGUES=1001,1002
      ```
      Klucz RSA (PKCS#8, nagłówki i białe znaki aplikacja ignoruje, więc mieści się w jednej linii):
      `openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 | grep -v -- ----- | tr -d '\n'`.
      Hasło bazy i klucz RSA zapisz też w menedżerze haseł.
- [x] **4. Start** (najpierw build, żeby landing nie leżał w czasie kompilacji):
      ```
      cd /srv/fiply-dev
      docker compose build
      docker rm -f fiply-landing
      docker compose up -d
      ```
      `docker compose config --services` musi pokazać `football-mock postgres redis backend proxy` — bez `mailpit`.
- [x] **5. Sprawdzenie** (2026-10-11: landing 200, `www` 301, `fiply.app/api` 404, `dev-api` `/api` 200, actuator/Swagger 404, AASA z Team ID, WARN mocka, sync 2 ligi / 77 meczów):
      - `docker compose ps` — wszystko `healthy`/`Up`; `docker compose logs backend | grep FOOTBALL_ALLOW_MOCK` — jeden WARN.
      - `https://fiply.app`, `/privacy`, `/delete-account` — landing jak wcześniej.
      - `curl https://dev-api.fiply.app/api/scoring-rules` — JSON; `https://dev-api.fiply.app/actuator/health` — 404;
        `curl https://fiply.app/.well-known/apple-app-site-association` — `UQWKFNH6ZB.com.fiply.app`.
      - Kod logowania na własny adres (Postman, folder auth) przychodzi z `noreply@fiply.app`.
- [ ] **6. Patrykowi:** adres API z `EXPO_PUBLIC_API_URL` w profilach `eas.json` — development/preview
      `https://dev-api.fiply.app`, production `https://api.fiply.app`; kontrakt `api/openapi.json` jak dotąd.
- [ ] **Aktualizacja:** `git archive` jak w kroku 1–2 do `/srv/fiply-dev` albo `/srv/fiply-prod`, potem w tym katalogu
      `deploy/deploy.sh` (bez przestoju; `deploy/deploy.sh rollback` wraca do poprzedniego obrazu, opis w
      `docs/agent/infra.md`). Dawniej `docker compose up -d --build`, które zatrzymywało backend na ~30 s.
      Od 2026-10-13 robi to GitHub: push na `master` → dev, „Run workflow” → `prod` (`deploy.yml`). Ręcznie tylko awaryjnie.
- [x] **CI/CD z GitHuba** (2026-10-13): sekrety `DEPLOY_SSH_KEY`, `DEPLOY_KNOWN_HOSTS`, `DEPLOY_HOST`; na serwerze
      `~/ci-gate.sh` i klucz z `command=…,restrict` w `~/.ssh/authorized_keys` (sprawdzone: `whoami` odrzucone). Migracje wolno jeszcze edytować w miejscu — wtedy `docker compose down -v`
      (kasuje konta testowe; na prod tylko przed startem, potem O-5).
- [x] **Start produkcji na `api.fiply.app`** (2026-10-12): osobny stack `fiply-prod` z portami hosta 18080/15432/16379.
      **Jeden Caddy** stoi w stacku prod i obsługuje `fiply.app`, `api.fiply.app` oraz `dev-api.fiply.app`; do deva
      sięga przez zewnętrzną sieć `fiply-edge` (`deploy/compose.edge.yml`, `deploy/Caddyfile.edge`). Oba `.env` mają
      `COMPOSE_FILE=docker-compose.yml:deploy/compose.edge.yml`; dev ma `COMPOSE_PROFILES=mock` (bez `proxy`), ligi
      mocka `1001,1002,1003,1004` i `KNOCKOUT_LEAGUE_IDS=2,3,848,1004`. Stary `.env` deva: `.env.before-edge`.

- [ ] **`APPLE_TEAM_ID` i `ANDROID_CERT_SHA256`** w `.env` serwera, gdy Patryk je poda (K32). Bez nich
      linki `https://<domena>/join/KOD` i `/friend/KOD` otworzą się w przeglądarce, a nie w aplikacji.
      `APP_BUNDLE_ID` ma domyślnie `com.fiply.app`. Sprawdzenie po wdrożeniu:
      `curl https://<domena>/.well-known/apple-app-site-association`.

- [ ] **`PUBLIC_URL=https://<API_ADDRESS>`** w `.env` serwera — host API z przedrostkiem `https://`
      (link eksportu prowadzi pod `/api`). Bez tego profil `prod` **nie wystartuje**
      (`ProductionConfigurationCheck`), bo mail z eksportem danych niósłby martwy link.
- [ ] Plik `.env` na serwer twórz ze wzoru **`.env.production.example`**, nie z `.env.example`.
      Pozostałe wymagane zmienne są we wzorze, a walidator przy starcie wypisze, czego brakuje.
- [ ] Przed deployem: sekcja **O** w `prod-readiness.md`.
- [ ] **Kopie zapasowe bazy (O-3)** — skrypty `deploy/backup-postgres.sh` i `deploy/restore-postgres.sh`.
      **Stan 2026-10-12:** na prod działa cron użytkownika `deploy` (`crontab -l`): kopia codziennie 03:30 UTC do
      `/var/backups/fiply-prod` (14 dni), próba odtworzenia w poniedziałki 06:00 UTC, log `/var/log/fiply-backup.log`.
      Pierwsza kopia i próba odtworzenia przeszły (do pierwszego konta próba kończy się „the restored database has no
      users”). **Brakuje kroków 1–2:** zewnętrzny storage w `rclone` i monitor — do tego czasu kopie leżą na tym samym
      dysku (i w backupie Hetznera, 7 dni). Pełna instrukcja:
  1. Zewnętrzny storage w `rclone` (np. Hetzner Storage Box po SFTP albo bucket S3): `rclone config`.
     **Na nim zrób remote typu `crypt`** (np. `fiply-crypt` wskazujący na `storagebox:fiply`) i jego używaj
     w cronie — kopia zawiera e-maile graczy, a bez szyfrowania leży jawnym tekstem u obcego dostawcy (RODO).
     Hasła `crypt` zapisz poza serwerem: bez nich kopie są bezużyteczne. Bez rclone kopie leżą tylko na
     tym samym dysku co baza.
  2. Opcjonalnie monitor „dead man's switch” (np. healthchecks.io): skrypt pinguje adres po sukcesie,
     a `/fail` po błędzie, więc brak kopii przyjdzie jako alert, nie jako niespodzianka przy awarii.
  3. Cron na serwerze, przed nocnymi jobami (04:00–04:50):
     ```
     30 3 * * * BACKUP_RCLONE_REMOTE=fiply-crypt: BACKUP_PING_URL=https://hc-ping.com/<uuid> /srv/fiply-prod/deploy/backup-postgres.sh >> /var/log/fiply-backup.log 2>&1
     0 6 * * 1 /srv/fiply-prod/deploy/restore-postgres.sh >> /var/log/fiply-backup.log 2>&1
     ```
     Druga linia to **cotygodniowa próba odtworzenia** (poniedziałek 06:00): sprawdzenie w samym skrypcie
     kopii czyta tylko spis treści zrzutu, a uszkodzone dane wychodzą dopiero przy prawdziwym odtworzeniu.
     Próba nie dotyka żywej bazy; jej błąd widać w logu (warto podpiąć pod alerty z O-4).
     Zmienne: `BACKUP_COMPOSE_PROJECT` (domyślnie `fiply-prod`), `BACKUP_DIR` (domyślnie `/var/backups/<projekt>`), `BACKUP_KEEP_DAYS` (14 dni lokalnie),
     `BACKUP_REMOTE_KEEP_DAYS` (60 dni zdalnie), `BACKUP_PG_CONTAINER` (`<projekt>-postgres-1`).
  4. **Próba odtworzenia** po pierwszej nocy: `deploy/restore-postgres.sh` odtwarza najnowszą kopię do bazy
     `fiply_restore_check`, porównuje liczbę wierszy z żywą bazą i ją kasuje. Żywej bazy nie dotyka.
     Warto to powtarzać raz w miesiącu.
  5. Prawdziwe odtworzenie po awarii: `deploy/restore-postgres.sh --into-live --yes <plik.dump>`.
     - Najpierw odtwarza kopię obok (`fiply_restore_incoming`); gdy to się nie uda, żywa baza zostaje nietknięta.
     - Dopiero potem zamienia bazy nazwami w jednej transakcji; stara zostaje jako `fiply_before_<czas>`,
       dopóki jej sam nie skasujesz.
     - Wylogowuje wszystkich (unieważnia tokeny odświeżania) i usuwa z rankingu w Redisie graczy, których kopia
       nie zna. Punkty w rankingu wyrównają się przy nocnym uzgadnianiu (04:45).
     - ⚠️ **Konta usunięte po wykonaniu kopii wracają.** Skrypt sam wypisuje te, które stara baza pokazuje jako
       usunięte (`WARNING: these accounts were deleted after the dump…`). Gdy starej bazy nie ma (padł dysk),
       jedynym śladem jest log aplikacji: `Account <id> deleted at the player's request`. Takie konta trzeba
       usunąć ponownie — to obowiązek z RODO, a endpointu admina do tego nie ma, więc to dziś ręczna operacja
       w bazie (anonimizacja jak w `User.anonymize`).
  6. ✅ **Backup serwera w Hetznerze włączony** (sprawdzone 2026-10-12): codziennie ok. 14:50 UTC, 7 dni wstecz, +20% ceny.
     To kopia całego dysku z działającą bazą (crash-consistent), u tego samego dostawcy — punkty 1–5 nadal potrzebne
     przed pierwszymi prawdziwymi użytkownikami.

## 3. Aplikacja mobilna — do przekazania autorowi aplikacji

**Odpowiedź na BACKEND-NEEDS.md z 2026-10-05** (wszystko poniżej jest już na serwerze; wygenerować typy od nowa):

- [ ] **Łamie dzisiejszą aplikację:**
  - `PUT /api/me/notification-settings`: pole **`groups`** zamiast `achievements` (K74). Push o odznace zniknął;
    nowy push do właściciela grupy, gdy ktoś dołączy kodem: `push.group.joined.title`/`.body`, argumenty: nick
    i nazwa grupy, `data.type = GROUP_JOINED`.
  - Mecz przełożony (K8, decyzja 9): typy są **wstrzymane, nie `VOID`**; push `push.postponed.title`/`.body`
    (argumenty: gospodarz, gość), `data.type = FIXTURE_POSTPONED`. Klucze `push.settled.postponed.*` zniknęły.
  - Filtr `status` (K81): `TO_PREDICT` = przed gwizdkiem i nie wszystkie rynki obstawione, `PLACED` = wszystkie
    rynki obstawione, w każdej fazie, nigdy mecz odwołany. Lista meczów dnia idzie po godzinie, potem po id.
  - `SeasonMarketRow.betsTotal` i `SeasonMarketSummary.betsTotal` liczą rynki zamknięte (decyzja 87).
  - Ranking grupy i znajomych: remis po skuteczności, potem po **id gracza** (decyzja 37).
  - Profil, statystyki i ranga **każdego** gracza (K80); 404 tylko dla konta nieistniejącego albo usuniętego.
  - Turniej reprezentacji podpisany rokiem, „2026” (K75).
  - `LineupPlayer.seasonGoals`/`seasonAssists`/`seasonCleanSheets` są `null`, gdy nieznane (potrzeba 231).
- [ ] **Nowe, nie łamie:**
  - `zone` jest wreszcie w kontrakcie (K55) przy liście meczów, licznikach i kalendarzu.
  - `MatchPredictionSummary` przychodzi **zawsze** (`betsPlaced` 0, gdy nic nie obstawiono) i niesie `hits`
    (potrzeby 31, 32). `MyPrediction` niesie `summary` oraz `scorer`/`assist` z nazwiskiem i zdjęciem (42, 44).
  - `FixtureDays.markers`: dla każdego dnia `inMyGroups` i `elsewhere`, czyli dwa kolory kropek (25).
  - `SeasonMarketRow`: `deadlineUnknown` (K83), `resolved`, `hits`, `points` (40).
  - `ProblemDetail.reason` przy 409 zapisu typu (`PREDICTION_LOCKED`, `CONCURRENT_UPDATE`) i typów
    sezonowych (`MARKET_CLOSED`, `MARKET_NOT_OPEN`), a przy 422 sprzecznych typów `CONTRADICTORY_PICKS` (K84, 79, 243).
  - Wyszukiwanie zawodników i drużyn ignoruje polskie znaki (47, 74); `GET /api/fixtures/{id}/players?market=ASSIST`
    układa pod asystę (46).
  - `GET /api/leaderboard`: `around=ME` i `previousCursor`, jak na tabeli rangi (118).
  - `GET /api/leaderboard/ladder?family=GOLD` (także `MASTER`, `UNRANKED`…) (146, 150).
  - `RankView.windowPredictions` i `windowSize` — „Ostatnie typy” i liczba 50 (157, K85).
  - Picker sezonowy (decyzja 22): `PlayerCandidate.previousSeasonLabel` + `previousSeason`
    (`goals`, `assists`, `cleanSheets`), `TeamCandidate.previousSeasonLabel` + `previousSeason`
    (`place`, `stage`, `stageLabel`, `finalPlace`); kolejność kandydatów idzie za poprzednim sezonem, a
    `GET /api/competitions/{id}/teams` przyjmuje `market` (mistrz od góry tabeli, spadkowicz od beniaminków).
    `previousSeason == null` przy niepustym `previousSeasonLabel` = „Nowy w lidze” / „Beniaminek” / „Brak w …”.
    Czyste konta z poprzedniego sezonu są zwykle `null` (nieznane) — patrz niżej.
  - `AccountView.loginMethods`: `EMAIL`, `APPLE`, `GOOGLE` (K86).
  - Karta meczu: `liveExtraMinute` i `livePeriod` (`FIRST_HALF`, `HALF_TIME`, `SECOND_HALF`, `BREAK`,
    `EXTRA_TIME`, `PENALTIES`, `INTERRUPTED`), w detalu meczu `elapsedExtra` i `livePeriod` (K82) — „45+2'”
    i przerwa. Odświeżane z listą, więc mogą się spóźnić do minuty.
  - Czyste konta poprzedniego sezonu (decyzja 22) dociągamy ze składów; `previousSeason.cleanSheets` jest
    `null`, dopóki cała kolejka danej ligi nie zostanie policzona (około półtora dnia na ligę).
- [ ] **Odpowiedzi na pytania K bez zmian w kodzie:**
  - K78: mecz przełożony z nowym terminem to **ten sam mecz** (to samo id) — API-Football przesuwa datę,
    nie zakłada nowego meczu; serwer na tym polega.
  - K79: nie, nazwa wygenerowana nie pokaże się nikomu: serwer odmawia 409 `reason: NICKNAME_REQUIRED`
    każdej akcji, która postawiłaby gracza przed innymi (typ, typy sezonowe, grupa, znajomi), dopóki nie
    wybierze nazwy. Aplikacja nie musi nic zmieniać, ale może obsłużyć ten `reason`, wracając na krok nazwy.
  - Potrzeba 91 (pary drabinki z nieznanymi drużynami): **nie zrobimy** — puchar krajowy losuje przed każdą
    rundą, więc przyszłych par nie ma u dostawcy (CLAUDE.md §11, 2026-09-06).

Pełny opis w `ODPOWIEDZI-BACKEND.md`, sekcja 0. Ten plik **nie jest w repo**, więc trzeba go
wysłać albo dodać do repozytorium.

- [ ] Wygenerować typy od nowa z `/v3/api-docs`. Zmiany, które łamią dzisiejszą aplikację:
  - `cardsBucket`: wartości `NONE`, `ONE_TO_FOUR`, `FIVE_OR_MORE` zamiast `UNDER_3` i `OVER_3`;
    etykiety „Brak kartek”, „1–4 kartki”, „5 i więcej”.
  - `SeasonMarketView.result` zamieniło się w listę **`results`**, bo rynek może mieć kilku
    zwycięzców (każdy spadkowicz, remis liderów).
  - Eksport danych: **`POST /api/me/account/export`** (202, link przychodzi mailem).
    `GET /api/me/account/export` zniknął.
  - `SeasonMarketView.status` ma nową wartość **`UPCOMING`** (rynki finału LM/LE/LK przed końcem baraży):
    karta zablokowana, bez pickera.
  - `/api/groups/{id}/scoring-rules` zniknęło w całości. Zasady punktacji tylko z
    `GET /api/scoring-rules`. Z wyniku typu zniknęło `pointsPerGroup`.
  - `DELETE /api/groups/{id}` zniknął: grupy nie da się rozwiązać. Ostatni członek wychodzi zwykłym
    „Opuść grupę” i grupa znika. `DELETE /api/me/account` odpowiada 409 `GROUPS_TO_HAND_OVER` z listą
    `groups`, dopóki gracz prowadzi grupę z innymi osobami.
- [ ] Lista meczów rozgrywek, liczniki i kalendarz przyjmują parametr **`zone`** (strefa IANA z
      telefonu, np. `Europe/London`). Aplikacja powinna go wysyłać zawsze; bez niego dzień liczy
      się po polsku. Nie łamie to dzisiejszej aplikacji.
- [ ] Picker zawodników na rynku sezonowym powinien wysyłać **`market`**
      (`GET /api/competitions/{id}/players?market=MOST_CLEAN_SHEETS_GK`). Wtedy na rynkach czystych kont
      dostaje wyłącznie bramkarzy albo obrońców. Bez parametru działa jak dotąd.
- [ ] Nowe, do podpięcia zamiast mocków: **`GET /api/users/{userId}/predictions`** (rozliczone typy
      członka wspólnej grupy, luka 36), **`GET /api/users/{userId}/stats`** i **`/stats/competitions`**
      (profil innego gracza, luka 52), pole **`points`** w wierszu rozgrywek (luka 51) i
      **`CompetitionInfo.progress`** na karcie „Rozgrywki” w grupie (luka 32), a także
      **`GroupDetail.membersRemovable`** i **`leaguesInPlay`** do wyłączenia usuwania członków i rozgrywek
      w trakcie sezonu (luka 55).
- [ ] **Znajomi:** podpiąć `/api/me/friends` (wiersz na profilu, lista, zaproszenia, osobisty link) i zakładkę
      „Znajomi” na `GET /api/leaderboard?scope=FRIENDS`, która **zmieniła znaczenie**: to znajomi i gracz, nie
      członkowie jego grup. Napisy dla pushy `push.friend.invited.*` i `push.friend.accepted.*` (argument: nick).
      Do potwierdzenia przez autora aplikacji: otwarcie osobistego linku robi znajomych od razu, bez akceptacji.
- [ ] **Ustawienia powiadomień:** `PUT /api/me/notification-settings` wymaga nowych pól **`matchStart`**
      i **`friends`**. Stara aplikacja wysyłająca trzy pola dostanie 400. Napisy dla nowego pusha o starcie
      meczu `push.kickoff.*` (argumenty: gospodarz, gość).
- [ ] **Ranking grupy z sezonów** (K63): arkusz „Widok rankingu grupy” z `GroupDetail.seasons`, filtr
      `leagueApiId` + `season` na `/api/leaderboard?groupId=`, `finished` dla tabeli końcowej,
      `LeaderboardRow.accuracy` w wierszu. `leagueApiIds` w grupie to już tylko rozgrywki aktywne.
- [ ] **Skuteczność zmieniła znaczenie** (K70): `accuracy` to punkty ÷ maksimum możliwe, nie odsetek trafień.
      Kształt się nie zmienia (0..1), ale opisy w aplikacji („X% trafionych”) trzeba dopasować.
- [ ] **Ranga po nowemu** (2026-09-29): `RankView.rating` to pasek 0–100 w dywizji, nie punkty; do rangi
      trzeba **15** rozliczonych typów meczowych (było 10). Nowe pola `sport`, `peakTier`, `season`,
      `nextSeasonStartsOn`, a w historii `seasonKey`. Nowe endpointy do podpięcia zamiast mocków:
      `/api/me/rank/form` (wykres 7 dni), `/api/me/rank/seasons` (poprzednie sezony) i `/api/users/{userId}/rank/**`.
      Szczegóły i odpowiedzi na K43–K46, K23, K77 w `ODPOWIEDZI-BACKEND.md`, sekcja 3.
- [ ] **Odpowiedź na plik kolegi z 2026-09-28** jest w `ODPOWIEDZI-BACKEND.md`, sekcja 5a: `codeExpired`
      i `attemptsLeft` już są w kontrakcie (wystarczy odświeżyć `openapi.json`), a do odliczania doszły
      `RankView.season.endsAt` i `RankView.nextSeasonStartsAt`. Poprosić o aktualny `BACKEND-NEEDS.md` —
      w naszej kopii nie ma K78 i K79.
- [ ] **Zakładka „Ranking”:** tabela graczy według rangi z `GET /api/leaderboard/ladder` (`around=ME`, kursory
      w obie strony, `scope=FRIENDS` dla „Znajomych”) zamiast mocka, a na ekranie rangi **najdłuższa seria**
      z `ProfileStats.longestPointsStreak`. Ostatnim kryterium kolejności jest stały identyfikator gracza,
      nie nazwa — opisane w `ODPOWIEDZI-BACKEND.md`.
- [ ] Napisy dla nowego pusha **`push.settled.postponed.title`** i **`.body`** (mecz przełożony, typy
      unieważnione, obstawisz ponownie po nowym terminie). Bez nich telefon pokaże surowy klucz.
- [ ] „Przerwij” na kroku nazwy ma wołać **`DELETE /api/me/account/sign-up`**. Konto jest wtedy
      kasowane całkowicie, więc tekst „Twoje dane nie zostaną zapisane” staje się prawdą.

## 4. Do sprawdzenia na prawdziwym API

Uzupełnienie listy „Dry-run” z `prod-readiness.md`:

- [ ] **Opisy baraży o utrzymanie w tabeli** (`standings.description`). Rynek spadkowicza zakłada,
      że baraż jest opisany inaczej niż bezpośredni spadek (spadkowcami są wiersze z tym samym
      opisem co ostatnie miejsce). Jeśli dostawca opisuje je tak samo, barażowicz dostanie
      punkty. Sprawdź przy pierwszym sezonie z barażem (np. Bundesliga, 16. miejsce).
- [ ] **Nazwy rund w Lidze Mistrzów** (`fixtures.round`): kod zakłada „League Stage - N”,
      „Knockout Round Play-offs” i „Round of 16”. Od nich zależy, kiedy zamykają się rynki fazy ligowej
      i kiedy otwierają się rynki finału. Sprawdź przy pierwszym sezonie europejskim na prawdziwym API.

## 5. Decyzje, na które czeka praca

Tego nie zbuduję bez odpowiedzi:

Rozstrzygnięte 2026-09-28: K8 (typy przełożonego meczu gracz ustawia od nowa), K65/K72 (ostatni wychodzi
i grupa znika), K74 (przełącznik razem ze swoim pushem), K66 (do znajomych można zaprosić każdego: linkiem,
z grupy albo z rankingu), push o odznace zostaje ze swoim przełącznikiem, push o otwarciu rynku wypada.
Rozstrzygnięte 2026-09-29: model rangi (K43, K44, K45, K46, K23, K77) zaprojektował agent-analityk na polecenie usera i jest wdrożony bez zmian. Liczby siedzą w `app.rank.*` w `application.yaml` (zmienne `RANK_*`), więc da się je stroić bez nowego kodu.
- [ ] **Otwarte po stronie aplikacji:** K15, K17, K18 (liczby przy kandydatach), K29, K30 (limity),
      K33, K34 (zgłoszenia).
- [ ] ~~**Brak źródła danych:** ranking FIFA i UEFA (K19, K52), liczby zawodników turnieju
      z sezonu klubowego (K20).~~ Zamknięte decyzją aplikacji 22: rankingi niepotrzebne, liczby z poprzedniej edycji.
- [x] ~~Czyste konta z poprzedniego sezonu~~, ~~K79~~, ~~K82~~ — rozstrzygnięte i zrobione 2026-10-05.
      Dociąganie składów kosztuje jednorazowo ~380 zapytań na ligę, po 300 dziennie (`FOOTBALL_SYNC_CLEAN_SHEET_BACKFILL_BATCH`);
      na planie darmowym (100/dobę) ustaw mniej albo `0`, żeby wyłączyć.
- [ ] **Push o kartce** (K74) czeka na P2-1 z `prod-readiness.md`; **push B** (zaproszenie do grupy) na potrzebę 192.

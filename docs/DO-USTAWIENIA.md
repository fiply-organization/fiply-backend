# Do ustawienia — czego kod nie zrobi sam

> **Statusy otwartych zadań żyją od 2026-10-15 w [projekcie Fiply na GitHubie](https://github.com/orgs/fiply-organization/projects/1).** Punkt z linkiem do ticketu zamyka się w tickecie (`Fixes #nr` w PR), nie tutaj; tutaj zostaje kontekst.

Stan na 2026-10-05. Lista dla człowieka: konfiguracja, reset bazy, zmiany po stronie aplikacji
i decyzje, na które czeka praca. Po wykonaniu punktu odhacz go albo usuń.

Szczegóły techniczne są w `CLAUDE.md`, lista pracy w `docs/todo.md`. Sprawy sprzed wdrożenia, które nie
wynikają z ostatnich zmian (plan API-Football, SES, kopie zapasowe, monitoring, CI), są w
`docs/prod-readiness.md`, sekcja **O**. Tutaj ich nie powtarzam.

---

## 0. Następne kroki (stan na 2026-10-11)

- [ ] **Zamknięcie `dev-api` kluczem (audyt 2026-12-21)** — dopiero gdy dev i preview buildy aplikacji wysyłają
      nagłówek `X-Fiply-Dev-Key` (Patryk) i środowisko Postmana `fiply-dev` też go ma: wygeneruj klucz
      (`openssl rand -hex 24`, do menedżera haseł), dopisz `DEV_API_KEY=<klucz>` do `/srv/fiply-prod/.env`, potem
      `cd /srv/fiply-prod && docker compose up -d proxy`. Sprawdzenie: `curl -s -o /dev/null -w '%{http_code}'
      https://dev-api.fiply.app/api/scoring-rules` → 404, z nagłówkiem → 200. Szczegóły: `docs/agent/infra.md`.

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
- [#53](https://github.com/fiply-organization/fiply-backend/issues/53) **Po starcie: DMARC `p=quarantine`, potem BIMI** — logo nadawcy we wszystkich skrzynkach. Wymaga logo w SVG Tiny PS,
      rekordu `default._bimi.fiply.app` i certyfikatu VMC (znak towarowy) albo CMC (logo w użyciu od roku). Sprawa dla spółki.
- [x] **Konta osobiste na Patryka** (2026-10-11) — jego nazwisko jest wydawcą w sklepach.
- [#46](https://github.com/fiply-organization/fiply-backend/issues/46) **Administrator danych w `/privacy`:** dziś Karol Wojnar, wydawca to Patryk — ustalić: Karol, Patryk albo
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
- [x] [#38](https://github.com/fiply-organization/fiply-backend/issues/38) **Od Patryka (wpisane na dev i prod, sprawdzone 2026-10-19):** client ID Google i Apple (`GOOGLE_CLIENT_IDS`, `APPLE_CLIENT_IDS`), service account Firebase
      (`FCM_CREDENTIALS_B64`), `APPLE_TEAM_ID` i `ANDROID_CERT_SHA256` (linki zaproszeń).
- [#46](https://github.com/fiply-organization/fiply-backend/issues/46) **Przeczytać `/privacy`** i potwierdzić: administrator = właściciel kont, wiek 16+, ścieżka w aplikacji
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
- [x] **API-Football Pro** — kupione 2026-10-12 razem ze startem prod.
- [x] **Prod na prawdziwym API** (2026-10-12): `/srv/fiply-prod` pod `https://api.fiply.app`, plan Pro (O-1), klucz
      wpisany ręcznie w `.env`, nowy `AUTH_RSA_PRIVATE_KEY` i hasło bazy, SES skopiowany z deva.
- [x] [#37](https://github.com/fiply-organization/fiply-backend/issues/37) **Po pierwszej nocy na prod** (2026-10-19): checklista P2-1 przeszła, backupy (O-3) zrobione,
      migracje zamrożone (O-5). Monitoring (O-4) w #36.
- [ ] **Petycja „Złota Piłka 2020 dla Lewego” (2026-10-29) — przed publikacją strony:** dopisać do `/privacy`
      (PL i EN) nowy cel przetwarzania: podpis pod petycją (imię, kraj, miasto, e-mail; przekazanie imienia, kraju
      i miasta organizatorowi plebiscytu; e-mail zostaje u nas), osobno zgodę marketingową, okres przechowywania
      i wycofanie podpisu linkiem z maila. Treść checkboxów na stronie musi się zgadzać z
      `Petition.LEWANDOWSKI_2020.consentVersion` — zmiana tekstu = nowa wersja (§7g). Bez zdjęć zawodnika
      i logo Ballon d'Or; w stopce zastrzeżenie, że to inicjatywa kibiców.

## 1. Lokalnie, na komputerze deweloperskim

- [ ] **`docker compose down -v`**, jeśli lokalna baza jest sprzed 2026-10-12 (migracje edytowane wtedy w miejscu,
      Flyway odrzuci starą bazę). Kasuje lokalne dane, łącznie z kontami testowymi. **Nigdy na serwerze.**
- [ ] W `.env` możesz dopisać `PUBLIC_URL=http://localhost:8080`. To wartość domyślna, więc
      bez wpisu też działa. Mail z linkiem do eksportu danych zobaczysz w Mailpicie
      (`http://localhost:8025`).

## 2. Serwer produkcyjny

- [ ] **Turnstile przy petycji** (2026-11-22). W panelu Cloudflare: Turnstile → „Add widget”, domena
      `fiply.app`, tryb „Managed”. **Kolejność:** (1) klucz witryny (site key, publiczny) wpisz w `fiply-web`
      do `TURNSTILE_SITE_KEY` w `src/sections/petition.ts` i wdróż stronę; (2) dopiero potem sekret
      (secret key) do `.env` na prodzie jako `TURNSTILE_SECRET` i restart backendu. Odwrotnie każdy podpis
      dostanie 400 (`docs/agent/bezpieczenstwo.md` §7g).
- [ ] **Mail o nowym zgłoszeniu gracza** (2026-12-06). Na prodzie nic nie trzeba: domyślnie idzie na
      `contact@fiply.app`. Inny adres: `MODERATION_REPORT_ALERT_EMAIL` w `.env` i restart. Na stosie testowym
      (dev) ustaw `MODERATION_REPORT_ALERT_EMAIL=` (puste), jeśli zgłoszenia z testów nie mają trafiać do skrzynki.
- [ ] **`AUTH_REVIEW_EMAIL` pusty poza recenzją sklepu** (audyt 2026-11). Ustawiaj go na czas recenzji,
      potem czyść; licznik błędów i tak blokuje konto po 10 złych kodach na dobę.

- [ ] **Konto dla recenzentów Google Play / App Store** (2026-11-07). Kod w sklepie musi mieć **6 cyfr**
      (tyle przyjmuje aplikacja). W `.env` na prodzie: `AUTH_REVIEW_EMAIL=review@fiply.app`,
      `AUTH_REVIEW_CODE=<kod ze sklepu>`, wdrożenie, potem `deploy/review-account.sql` przez `psql` i
      `POST /api/admin/fixtures/{id}/settlement` dla każdego meczu, który skrypt wypisze
      (`docs/agent/bezpieczenstwo.md` §7a).

- [ ] **Serwer `fiply-prod` stoi** (Hetzner CX33, Helsinki, `62.238.4.89` / `2a01:4f9:c015:cb90::1`, od 2026-10-11).
      Logowanie wyłącznie `ssh -i ~/.ssh/fiply_prod deploy@62.238.4.89`; `root` i hasła są wyłączone
      (`/etc/ssh/sshd_config.d/10-fiply.conf`). Docker, swap 2 GB, automatyczne łatki bezpieczeństwa.
      DNS `fiply.app` i `www` (A/AAAA) wskazuje na serwer.
- [x] ~~**Landing działa z tymczasowego Caddy'ego**~~ (zastąpiony Caddym z compose 2026-10-11) (kontener `fiply-landing`, strona w `/srv/fiply-web`, Caddyfile
      w `/srv/fiply-landing`). Compose stawia własnego Caddy'ego na tych samych portach, więc **przed pierwszym
      `docker compose up` usuń tymczasowy**: `docker rm -f fiply-landing`. W `.env`: `SITE_ADDRESS=fiply.app` (bez
      `www`, przekierowanie `www` robi Caddyfile), `WEB_DIST_PATH=/srv/fiply-web`, a API ma osobny host (`API_ADDRESS`).
      Aktualizacja strony: od 2026-10-26 sama, push na `master` w `fiply-web` (`docs/agent/infra.md`).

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
      `~/ci-gate.sh` i klucz z `command=…,restrict` w `~/.ssh/authorized_keys` (sprawdzone: `whoami` odrzucone).
- [x] **Start produkcji na `api.fiply.app`** (2026-10-12): osobny stack `fiply-prod` z portami hosta 18080/15432/16379.
      **Jeden Caddy** stoi w stacku prod i obsługuje `fiply.app`, `api.fiply.app` oraz `dev-api.fiply.app`; do deva
      sięga przez zewnętrzną sieć `fiply-edge` (`deploy/compose.edge.yml`, `deploy/Caddyfile.edge`). Oba `.env` mają
      `COMPOSE_FILE=docker-compose.yml:deploy/compose.edge.yml`; dev ma `COMPOSE_PROFILES=mock` (bez `proxy`), ligi
      mocka `1001,1002,1003,1004` i `KNOCKOUT_LEAGUE_IDS=2,3,848,1004`. Stary `.env` deva: `.env.before-edge`.

- [ ] **Metryki na `metrics.fiply.app`** (Prometheus + Grafana, `docs/agent/infra.md`). Jednorazowo, przed wdrożeniem prod z tą zmianą:
  1. DNS: rekord `A` `metrics.fiply.app` → `62.238.4.89` (certyfikat Caddy weźmie sam).
  2. Login i hasło Grafany wygeneruj i zapisz **najpierw w menedżerze haseł** (#43), potem w `/srv/fiply-prod/.env`:
     ```
     COMPOSE_FILE=docker-compose.yml:deploy/compose.edge.yml:deploy/compose.monitoring.yml
     METRICS_ADDRESS=metrics.fiply.app
     GRAFANA_ADMIN_USER=<login>
     GRAFANA_ADMIN_PASSWORD=<długie losowe hasło>
     ```
     `.env` deva się nie zmienia — jego eksportery wstaną same z `compose.edge.yml` przy najbliższym wdrożeniu dev.
  3. Wdróż **dev**, potem **prod** („Run workflow”). `deploy.sh` podniesie eksportery, Prometheusa, Grafanę, node-exporter i cAdvisora.
  4. Jednorazowo w `/srv/fiply-prod`: `docker compose up -d --force-recreate proxy` — Caddy dostaje nową zmienną
     `METRICS_ADDRESS`, a `caddy reload` zmiennych środowiska nie czyta (kilka sekund przerwy na wszystkich domenach).
  5. Sprawdzenie: `https://metrics.fiply.app` pokazuje logowanie Grafany; po zalogowaniu w Fiply → „Fiply — infrastruktura”
     tabela „Stan celów Prometheusa” ma wszędzie `1` (dev i prod). `curl https://api.fiply.app/actuator/prometheus` — 404.

- [x] [#38](https://github.com/fiply-organization/fiply-backend/issues/38) **`APPLE_TEAM_ID` i `ANDROID_CERT_SHA256`** w `.env` serwera (K32; wpisane, `https://fiply.app/.well-known/*` zwraca oba 2026-10-19). Czyta je Caddy, nie backend. Bez nich
      linki `https://<domena>/join/KOD` i `/friend/KOD` otworzą się w przeglądarce, a nie w aplikacji.
      `APP_BUNDLE_ID` ma domyślnie `com.fiply.app`. Sprawdzenie po wdrożeniu:
      `curl https://<domena>/.well-known/apple-app-site-association`.

- [ ] **`PUBLIC_URL=https://<API_ADDRESS>`** w `.env` serwera — host API z przedrostkiem `https://`
      (link eksportu prowadzi pod `/api`). Bez tego profil `prod` **nie wystartuje**
      (`ProductionConfigurationCheck`), bo mail z eksportem danych niósłby martwy link.
- [ ] Plik `.env` na serwer twórz ze wzoru **`.env.production.example`**, nie z `.env.example`.
      Pozostałe wymagane zmienne są we wzorze, a walidator przy starcie wypisze, czego brakuje.
- [ ] Przed deployem: sekcja **O** w `docs/prod-readiness.md`.
- [#35](https://github.com/fiply-organization/fiply-backend/issues/35) **Kopie zapasowe bazy (O-3)** — skrypty `deploy/backup-postgres.sh` i `deploy/restore-postgres.sh`.
      **Stan 2026-10-12:** na prod działa cron użytkownika `deploy` (`crontab -l`): kopia codziennie 03:30 UTC do
      `/var/backups/fiply-prod` (14 dni), próba odtworzenia w poniedziałki 06:00 UTC, log `/var/log/fiply-backup.log`.
      Pierwsza kopia i próba odtworzenia przeszły (do pierwszego konta próba kończy się „the restored database has no
      users”).
      **Stan 2026-10-19: kopie wychodzą poza Hetznera (krok 1 zrobiony).** Bucket S3 `fiply-db-backups-k7q2`
      w eu-north-1 (Sztokholm), wersjonowanie włączone, reguła `expire-old-versions` kasuje niebieżące wersje po
      30 dniach (bieżących nie wygasza celowo — gdyby kopie przestały powstawać, zostają ostatnie dobre). Piszą do
      niego klucze użytkownika IAM `fiply-backup` z polityką inline `fiply-backup-s3`: `ListBucket` na bucket oraz
      `PutObject`, `GetObject`, `GetObjectVersion`, `DeleteObject` na obiekty — **bez** `DeleteObjectVersion`, więc
      przejęty serwer nie skasuje historii. `GetObjectVersion` jest potrzebne, bo `rclone` po wysyłce weryfikuje
      konkretną wersję (bez niego każda wysyłka kończyła się 403 i przechodziła dopiero w drugiej próbie).
      Na serwerze `rclone` (apt) z remote'ami `fiply-s3` i `fiply-crypt` (`fiply-s3:<bucket>/prod`) w
      `~/.config/rclone/rclone.conf` (600); cron używa `BACKUP_RCLONE_REMOTE=fiply-crypt:`. Klucze IAM i oba hasła
      `crypt` są w menedżerze haseł usera. Próba odtworzenia **z S3** (pobranie przez `fiply-crypt:` +
      `BACKUP_DIR=<katalog> deploy/restore-postgres.sh`) przeszła 2026-10-19. Kopia robiona przez bramkę przed
      `deploy prod` zostaje tylko lokalnie. Krok 2 też zrobiony 2026-10-19: check `fiply prod db backup` na healthchecks.io
      (period 1 dzień, grace 2 h, alert mailem), adres pingu w cronie i w menedżerze haseł. Pełna instrukcja:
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
- [x] [#43](https://github.com/fiply-organization/fiply-backend/issues/43) **Sekrety w menedżerze haseł** (zrobione 2026-10-15; decyzja 2026-10-14, `docs/agent/bezpieczenstwo.md` §8). Źródłem prawdy
  jest menedżer haseł, `.env` na serwerze to kopia robocza. Jednorazowo:
  1. pobierz oba pliki na swój komputer (polecenie nic nie wypisuje):
     `scp deploy@62.238.4.89:/srv/fiply-prod/.env fiply-prod.env` i to samo dla `fiply-dev`;
  2. wklej treść do menedżera haseł jako dwa osobne wpisy (dev, prod), np. jako bezpieczną notatkę;
  3. **skasuj lokalne pliki** — nie zostawiaj sekretów prod na dysku ani w folderze projektu.

  Od teraz każda zmiana sekretu: najpierw menedżer, potem `.env` na serwerze, potem wdrożenie.
- [x] **Stare kopie `.env.before-edge` i `.env.before-social`** z sekretami skasowane 2026-10-14 (dev i prod).
- [x] **Po wdrożeniu usunięcia rankingu punktowego** skasuj osierocone klucze w Redisie prod i dev
  (zrobione 2026-10-14: `leaderboard:global`, `leaderboard:global:previous`, `leaderboard:calculated-at`).
  Został `leaderboard:global:previous:at` — to chwila migawki dla strzałek w rankingu grupy.
- [ ] **Po wdrożeniu wyłączenia ruchu w rankingach (2026-10-29)** skasuj osierocone klucze w Redisie prod i dev:
  `DEL leaderboard:global:previous:at` oraz wszystkie `ranks:previous:*` (`redis-cli --scan --pattern 'ranks:previous:*' | xargs -r redis-cli DEL`).
  Hashe `ranks:previous:*` wygasają same po 26 h, licznik `…:generation` nie.
- [x] **Bramka `~/ci-gate.sh`** kasuje pliki usunięte z repo i puste po nich katalogi — wgrana 2026-10-14.
- [x] **Przejście na obrazy z GHCR i blue/green** — zrobione 2026-10-14 (dev i prod na `…-backend-blue`,
  stary kod z `/srv/fiply-prod` skasowany ręcznie). Opis w `docs/agent/infra.md`.

## 3. Aplikacja mobilna — do przekazania autorowi aplikacji

Stan sprawdzony raportem `docs/raporty/zgodnosc-aplikacji-2026-10.md` (aplikacja `d78a00d`, 2026-10-14). Dawna lista
odpowiedzi na `BACKEND-NEEDS.md` z 2026-10-05 jest **przyjęta**: aplikacja kompiluje się z aktualnym kontraktem,
wysyła `zone` i `market`, ma nowe pola ustawień powiadomień, tabelę rangi z kursorami i `scope=FRIENDS` oraz
ranking grupy z sezonów. Trzy pozycje rozstrzygnęły się inaczej, niż tu stało:

- `GET /api/users/{userId}/predictions` zastąpił `GET /api/me/compare/{userId}/fixtures`;
- „Przerwij” na kroku nazwy **nie** woła `DELETE /api/me/account/sign-up` — porzucone rejestracje kasuje
  serwer po 30 dniach, a tekst okna mówi „dokończysz przy kolejnym logowaniu”;
- K79: aplikacja zostaje przy tekście ogólnym, bo bez wybranej nazwy nie wpuszcza do zakładek.

- [ ] **Wiadomość do Patryka z 2026-10-14** (poniżej streszczenie, pełna treść poszła czatem):
  - herb przeciwnika w „Ostatnich spotkaniach” (`opponent.logo`), logo rozgrywek w „F2F” (`competitionLogo`,
    po odświeżeniu `openapi.json`), zdjęcie trenera w składach (`coach.photo`);
  - „Jak działa ranga”: `RankView.windowSize` i `progress.target` zamiast literałów 50 i 15 (A1);
  - jedno automatyczne ponowienie zapisu typu po 409 `CONCURRENT_UPDATE` (A2);
  - rejestracja urządzenia i 15 kluczy tekstów pushy, kiedy przyjdzie kolej na pushe (A4);
  - nieaktualne zapisy w `BACKEND-NEEDS.md` i `DO-ZROBIENIA.md` (A5);
  - pytania o endpointy bez odbiorcy (B3): ranking punktowy globalny i znajomych, ranking meczu, historia rangi,
    wyciszanie powiadomień. **Odpowiedź przyszła 2026-10-14** — usunięte wszystkie poza historią rangi
    (`docs/raporty/zgodnosc-aplikacji-2026-10.md`, B3). Nowe pole `RankView.firstRankThreshold` zamiast literału 15.

## 4. Do sprawdzenia na prawdziwym API

Uzupełnienie listy „Dry-run” z `docs/prod-readiness.md`: **Sprawdzone na prod 2026-10-19 (#37):** Bundesliga, 16. miejsce = `Relegation Playoffs` (inny opis niż spadek, barażowicz nie dostaje punktów); rundy LM/LE/LKE `League Stage - N`, `Play-offs` / `Playoff round` (kwalifikacyjne przed fazą ligową `LeaguePhaseSchedule` pomija). „Round of 16” — do potwierdzenia w lutym.

- [x] [#37](https://github.com/fiply-organization/fiply-backend/issues/37) **Opisy baraży o utrzymanie w tabeli** (`standings.description`). Rynek spadkowicza zakłada,
      że baraż jest opisany inaczej niż bezpośredni spadek (spadkowcami są wiersze z tym samym
      opisem co ostatnie miejsce). Jeśli dostawca opisuje je tak samo, barażowicz dostanie
      punkty. Sprawdź przy pierwszym sezonie z barażem (np. Bundesliga, 16. miejsce).
- [x] [#37](https://github.com/fiply-organization/fiply-backend/issues/37) **Nazwy rund w Lidze Mistrzów** (`fixtures.round`): kod zakłada „League Stage - N”,
      „Knockout Round Play-offs” i „Round of 16”. Od nich zależy, kiedy zamykają się rynki fazy ligowej
      i kiedy otwierają się rynki finału. Sprawdź przy pierwszym sezonie europejskim na prawdziwym API.
      **2026-10-23:** baraż fazy pucharowej przychodzi jako „Round of 32” — obsłużone (`docs/agent/decyzje.md`).
- [ ] **Po losowaniu 1/8 LM, LE i LKE (luty) wpisz ścieżkę drabinki** (#98). Gdy mecze 1/8 są już
      zsynchronizowane: `PUT /api/admin/competitions/{id}/seasons/{rok}/bracket-path` z `round: ROUND_OF_16`
      i ośmioma parami (`firstTeamApiId`, `secondTeamApiId`) w kolejności z drabinki UEFA, od góry. Bez tego
      drabinka pokazuje dalsze rundy dopiero wtedy, gdy są ich mecze. Mundial i Euro można wpisać od pierwszej
      rundy pucharowej (`ROUND_OF_32` / `ROUND_OF_16`) zaraz po fazie grupowej.

## 5. Decyzje, na które czeka praca

Tego nie zbuduję bez odpowiedzi:

Rozstrzygnięte 2026-09-28: K8 (typy przełożonego meczu gracz ustawia od nowa), K65/K72 (ostatni wychodzi
i grupa znika), K74 (przełącznik razem ze swoim pushem), K66 (do znajomych można zaprosić każdego: linkiem,
z grupy albo z rankingu), push o odznace zostaje ze swoim przełącznikiem, push o otwarciu rynku wypada.
Rozstrzygnięte 2026-09-29: model rangi (K43, K44, K45, K46, K23, K77) zaprojektował agent-analityk na polecenie usera i jest wdrożony bez zmian. Liczby siedzą w `app.rank.*` w `application.yaml` (zmienne `RANK_*`), więc da się je stroić bez nowego kodu.
- [app#11](https://github.com/fiply-organization/fiply-app/issues/11), [#45](https://github.com/fiply-organization/fiply-backend/issues/45) **Otwarte po stronie aplikacji:** K15, K17, K18 (liczby przy kandydatach), K29, K30 (limity),
      K33, K34 (zgłoszenia).
- [ ] ~~**Brak źródła danych:** ranking FIFA i UEFA (K19, K52), liczby zawodników turnieju
      z sezonu klubowego (K20).~~ Zamknięte decyzją aplikacji 22: rankingi niepotrzebne, liczby z poprzedniej edycji.
- [x] ~~Czyste konta z poprzedniego sezonu~~, ~~K79~~, ~~K82~~ — rozstrzygnięte i zrobione 2026-10-05.
      Dociąganie składów kosztuje jednorazowo ~380 zapytań na ligę, po 300 dziennie (`FOOTBALL_SYNC_CLEAN_SHEET_BACKFILL_BATCH`);
      na planie darmowym (100/dobę) ustaw mniej albo `0`, żeby wyłączyć.
- [#48](https://github.com/fiply-organization/fiply-backend/issues/48) **Push o kartce** (K74) czeka na P2-1 z `docs/prod-readiness.md`. Push B (zaproszenie do grupy, #49) zrobiony 2026-11-12 (K162); aplikacja musi dodać teksty `push_group_invited_title` / `_body`. Push C (składy ogłoszone) zrobiony 2026-11-13; aplikacja musi dodać teksty `push_v2_lineups_title` / `_body` i przełącznik `matchLineups` (push idzie tylko na `pushTexts >= 2`, od 2026-11-14).
- **Rangi i sezony (2026-12-10):** aplikacja musi dodać przełącznik `ranks` („Rangi i sezony”), teksty `push_v2_rank_first/up/down_*`, `push_v2_act_started/ending/ended_*`, `push_v2_season_ended_*` (argumenty w `docs/agent/bezpieczenstwo.md`), modal z `GET /api/me/rank/events` + `POST …/seen` i schować sezon testowy `2026-AUTUMN` w historii. Backend na prod **przed 1.01.2027**.

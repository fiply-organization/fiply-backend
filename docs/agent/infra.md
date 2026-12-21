# Infra — docker-compose i produkcja (§9)

Wydzielone z `CLAUDE.md` 2026-10-11 bez zmian treści. Numery paragrafów (§) zostały, więc odwołania między plikami dalej działają — mapa w `CLAUDE.md`.

## 9. Infra (docker-compose)

Serwisy: `backend` (8080), `postgres` (5432), `redis` (6379), `mailpit` (SMTP 1025 / UI 8025),
`football-mock` (8090), `proxy` (Caddy, 80/443). Sekrety przez `.env` — NIE commituj.

**Nazwy: projekt compose na środowisko, bez `container_name`** (2026-10-11). `name:` w compose bierze
`COMPOSE_PROJECT_NAME` z `.env` (`fiply-dev`, `fiply-prod`, lokalnie domyślnie `fiply-local`), a Compose
nazywa kontenery `<projekt>-<usługa>-1`, wolumeny `<projekt>_pg-data`, sieć `<projekt>_default`. Dzięki temu
dwa środowiska na jednym hoście się nie zderzają; sztywne `container_name` by to uniemożliwiły. Skrypty kopii
liczą nazwy kontenerów z `BACKUP_COMPOSE_PROJECT`. Baza i użytkownik: `fiply`.

**Co wstaje, wybiera `COMPOSE_PROFILES` w `.env`** (2026-08-31). `postgres`, `redis` i `backend`
wstają zawsze; `dev` dokłada Mailpita i mocka, `proxy` dokłada Caddy'ego. Compose czyta tę zmienną
sam, więc lokalne `docker compose up -d --build` zostaje bez zmian — `.env.example` ma `dev`.

**Na produkcji ustaw `proxy` i NIE ustawiaj `dev`.** Wcześniej guard miał wyłącznie Caddy'ego,
a mock i Mailpit nie miały żadnego, więc udokumentowana komenda produkcyjna podnosiła je **razem
z aplikacją**: symulator dostawcy mielący świat w tle i skrzynka przechwytująca pocztę na maszynie,
która ma wysyłać kody logowania przez SES. Zajmowały grosze pamięci, ale to nie o pamięć chodzi —
narzędzia deweloperskie nie mają czego szukać obok produkcyjnej bazy. Sprawdzisz to bez wdrażania:
`docker compose config --services` wypisuje dokładnie to, co ruszy.

**Compose jest gotowy na serwer, i każda z czterech rzeczy ma powód** (2026-09-24):

- **`restart: unless-stopped`** na `postgres`, `redis`, `backend` i `proxy`. Po restarcie hosta albo
  OOM-kill aplikacja wstaje sama; `unless-stopped`, nie `always`, żeby ręczne `docker compose stop`
  zostało zatrzymaniem.
- **Limity pamięci.** `backend` ma `APP_MEM_LIMIT` (2 GB), a JVM bierze **65%** z limitu kontenera, nie
  z hosta — bez limitu `MaxRAMPercentage` liczył się od 8 GB CX33, czyli ~6 GB sterty obok Postgresa.
  65, nie 75, bo przy 2 GB reszta (metaspace, code cache, bufory) potrzebuje ~0,5 GB i przy 75%
  kontener dostawałby OOM-kill od jądra zamiast `OutOfMemoryError` od JVM. `redis` ma `REDIS_MEM_LIMIT`
  (768 MB) i `--maxmemory` 512 MB z **`noeviction`**: przy pełnej pamięci Redis ma **odmówić zapisu**,
  a nie po cichu wyrzucić klucz. Pierwotny powód (ranking punktowy jako sorted set bez kopii w bazie)
  zniknął 2026-10-14 razem z tym rankingiem; dziś Redis trzyma rate-limit i cache.
- **Rotacja logów** — kotwica `x-logging` (`json-file`, 5 × 20 MB) na każdej usłudze. Bez niej logi
  Dockera rosną do zapełnienia dysku.
- **Czas zamykania.** `stop_grace_period: 45s` dla `backend`, bo Docker domyślnie daje 10 s, a asynchroniczne
  listenery ginęły w pół kroku. W środku mieści się: łagodne zamknięcie HTTP
  (`spring.lifecycle.timeout-per-shutdown-phase`, 20 s) i dokończenie zadań executora
  (`spring.task.execution.shutdown.await-termination-period`, 20 s). **Zmieniając którąkolwiek z tych
  trzech liczb, sprawdź, czy suma dalej mieści się w `stop_grace_period`**; co nie zdąży, podniesie
  ponawianie publikacji (§2b), ale kosztem kilkunastu minut opóźnienia.

**Wszystkie porty są związane do `127.0.0.1`** — na maszynie z publicznym IP `5432:5432`
wystawiłoby Postgresa całemu internetowi. Dev działa bez zmian (`localhost:8080` itd.),
bo pętla zwrotna jest osiągalna z hosta; z zewnątrz nie ma nic.

**Produkcja: osobny host na każdą rolę** (decyzja 2026-10-11, zastąpiła „jeden origin”). `proxy` (Caddy) na 80/443
obsługuje trzy adresy: `SITE_ADDRESS` (`fiply.app`: landing, później web, pliki linków `/.well-known/*`,
`/api/*` → 404), `www.` (przekierowanie) i `API_ADDRESS` (wyłącznie `/api/*` → `backend:8080`, reszta 404, więc
`actuator`, `swagger-ui` i `v3/api-docs` nie są osiągalne z zewnątrz). Produkcja to `api.fiply.app`, etap
testowy `dev-api.fiply.app`. Powód: adres API siedzi w każdym wydanym buildzie, a osobny host pozwala
przenieść API, landing albo środowisko testowe zmianą jednego rekordu DNS. `PUBLIC_URL` i `AUTH_ISSUER`
to host API (link eksportu prowadzi pod `/api`); każde środowisko ma własny issuer i klucz RSA, więc token
z `dev-api` nie przejdzie na produkcji. Web na `fiply.app` gada z `api.fiply.app` przez CORS
(`CORS_ALLOWED_ORIGINS`), a ciastko refresha z `SameSite=Strict` dalej działa — to ta sama witryna
(ta sama domena rejestrowalna), inny tylko origin. Certyfikaty Caddy bierze sam z Let's Encrypt.
⚠️ Jeden compose = jeden `proxy` (Caddy) na 80/443. Gdy obok `dev-api` stanie produkcja, oba stacki muszą
stać za jednym Caddym — to praca na dzień startu.

```
COMPOSE_PROFILES=proxy SITE_ADDRESS=fiply.app API_ADDRESS=api.fiply.app WEB_DIST_PATH=/srv/fiply-web docker compose up -d
```

Flaga `--profile proxy` **nadpisuje** `COMPOSE_PROFILES` z `.env`, a nie sumuje się z nią
(sprawdzone: przy `dev` w `.env` i tak wstają tylko `backend`, `postgres`, `redis`, `proxy`), więc obie
drogi są poprawne. Groźne jest co innego: **gołe `docker compose up -d` na serwerze, na którym
w `.env` został `dev`** — wtedy mock i Mailpit wracają, i to bez żadnego ostrzeżenia. Dlatego na
produkcji do `.env` wpisuje się `COMPOSE_PROFILES=proxy`; wtedy nawet komenda bez flagi jest dobra.

**Wdrożenie bez przestoju: blue/green w `deploy/deploy.sh`** (decyzja usera 2026-10-12, kolory od 2026-10-14).
Na serwerze backend to **dwie stałe usługi**, `backend-blue` i `backend-green` (`deploy/compose.edge.yml`,
kontenery `fiply-<env>-backend-blue|green`, bez numerów), obie w profilu `release`, więc gołe `docker compose up`
ich nie rusza. Lokalna usługa `backend` (build z `Dockerfile`) ma na serwerze profil `local` i tam nie wstaje.
`deploy/deploy.sh deploy <sha>` pobiera z GHCR obraz `fiply-backend:<sha>`, oznacza go kolorem, który **nie**
obsługuje ruchu (`fiply-<env>-backend:green`), stawia ten kolor obok działającego, czeka na healthcheck
(`/actuator/health/readiness`) i dopiero wtedy łagodnie zatrzymuje stary (`stop_grace_period`,
`server.shutdown: graceful`). Gdy nowy nie wstanie w `DEPLOY_HEALTH_TIMEOUT` (240 s), skrypt go usuwa, a stary
obsługuje ruch dalej. Obraz starego koloru zostaje, więc `deploy/deploy.sh rollback` po prostu stawia z powrotem
drugi kolor, bez pobierania. Kolory są dwa celowo: trzeci dałby tylko rollback o dwie wersje wstecz, a do tego
służy ponowne wdrożenie starszego commita z rejestru. Kontenery w starym stylu (`backend-N` ze skalowania)
skrypt zatrzymuje przy pierwszym wdrożeniu kolorów. Trzy rzeczy, bez których to nie działa:
- **Caddy zna backend z DNS-u, nie z jednego adresu** (`dynamic a`, odświeżanie co 1 s) i przy odmowie połączenia
  ponawia na innej kopii (`lb_try_duration 15s`). Dlatego na serwerze backend **nie ma portu hosta**
  (`ports: !reset []` w `deploy/compose.edge.yml`) — dwie kopie biłyby się o ten sam port. Lokalnie port zostaje.
- ⚠️ **Na serwerze Caddy szuka backendu po nazwie stacka, nie po `backend`** (`API_BACKEND_NAME`, z `compose.edge.yml`
  = `${COMPOSE_PROJECT_NAME}-backend`; poprawione 2026-10-13). Docker daje alias z nazwą usługi w **każdej** sieci,
  do której usługa należy, więc we współdzielonej `fiply-edge` nazwa `backend` wskazywała na backend prod **i** dev.
  `round_robin` wysyłał co drugie zapytanie z `api.fiply.app` na dev: kod logowania zapisany w jednej bazie był
  sprawdzany w drugiej, a token z prod odrzucany przez dev. W sieci współdzielonej przez stacki — tylko nazwy unikalne.
- **Migracje muszą być zgodne wstecz.** Przez kilkadziesiąt sekund stara wersja działa na schemacie po migracji
  nowej. Najpierw tylko dodajemy (tabela, kolumna z wartością domyślną lub nullowalna), kasujemy i zmieniamy
  nazwy dopiero wdrożenie później, gdy żaden działający kod ich nie czyta.
- **Każde `@Scheduled` ma `@SchedulerLock`** (ShedLock, tabela `shedlock`, `V11`). Bez tego obie kopie odpaliłyby
  te same zadania, a sync na żywo wysłałby podwójny push o golu. Nowe zadanie cykliczne = nowa adnotacja
  z nazwą `moduł.zadanie`; `lockAtMostFor` to tylko bezpiecznik na wypadek śmierci procesu z blokadą.
Zmiana `Caddyfile` wchodzi przez `caddy reload` (skrypt robi to sam, gdy w stacku jest `proxy`), ale bind mount
pojedynczego pliku trzyma stary i-węzeł — gdy `tar` podmieni plik, przeładowanie przeczyta starą treść. Wtedy
jednorazowo `docker compose up -d --force-recreate proxy` (kilka sekund przerwy na wszystkich domenach).

**Strona `fiply.app` (repo `fiply-web`, od 2026-10-26) wdraża się sama**: push na `master` tamtego repo odpala
jego `deploy.yml`, który buduje Astro i wysyła `dist/` przez `rsync --delete` do `/srv/fiply-web` (montowane
w Caddym jako `/srv/web`, `WEB_DIST_PATH`). Klucz SSH tego workflow ma w `authorized_keys` wymuszone
`command="/usr/bin/rrsync -wo /srv/fiply-web",restrict` — może tylko pisać do tego katalogu, niezależnie od
`ci-gate.sh`. Skoro `--delete` czyści katalog, **backend nie może wskazywać plików spoza buildu strony**:
logo maili (`MAIL_LOGO_URL`) to `https://fiply.app/apple-touch-icon.png`, a stary `/static/icon-192.png`
zniknął z pierwszym wdrożeniem nowej strony. Caddy przekierowuje ścieżkę kończącą się na `/` (poza samym `/`)
na tę samą bez ukośnika (308, z query), bo strona ma pliki `en.html`, `privacy.html`, a nie katalogi.
**Nieistniejący adres to prawdziwe 404** (2026-10-26, SEO): `try_files {path} {path}.html` nie ma już powrotu do
`/index.html`, więc Google nie widzi tysięcy „miękkich 404” ze stroną główną pod kodem 200. Stronę główną dostają
tylko linki zaproszeń: `/join/*` i `/friend/*` → `/index.html`, `/en/join/*` i `/en/friend/*` → `/en.html` (to
oszczędza też przeskok z polskiej strony na angielską). Reszta idzie do `handle_errors 404`: `/404.html`, a pod
`/en` `/en/404.html`, z kodem 404; gdy takiego pliku nie ma, Caddy oddaje gołe 404. `disable_canonical_uris` jest
konieczne: katalog bez pliku `.html` obok (`/assets`) file_server przekierowałby na `/assets/`, a reguła ukośnika
z powrotem na `/assets` — pętla.
**Usunięte strony to 410, nie 301 na stronę główną** (2026-12-09, SEO): strony o Złotej Piłce (`@gone`) dostają
stronę 404 z kodem 410, bo masowe 301 na `/` Google traktuje jak miękkie 404 i długo trzyma te adresy w indeksie.
Kolejna usunięta strona bez tematycznego odpowiednika trafia do tego samego matchera.
`/lewandowski-zlota-pilka-2020` wyszła z `@gone` (2026-12-16): petycja wraca jako artykuł fiply-web pod tym samym
adresem. Zmianę Caddyfile wdrażaj dopiero, gdy strona jest już na fiply-web.

**Health z zewnątrz (2026-10-19): `GET|HEAD /api/health`.** `/actuator` nie wychodzi przez Caddy (proxy tylko
`/api/*`), więc monitory spoza serwera (UptimeRobot, darmowy plan wysyła wyłącznie HEAD) pytają
`PublicHealthController`. Ten czyta grupę health `public` (`db` + `redis`, `application.yaml`) i oddaje sam status:
200 `UP` albo 503 `DOWN`, bez komponentów i szczegółów. Reguła w `SecurityConfig` nie ma metody, bo musi przepuścić
HEAD — reguły `HttpMethod.GET` na odczytach katalogu HEAD-a **nie** obejmują (stąd 401 UptimeRobota na
`/api/competitions/*/standings`). Readiness dla `deploy.sh` zostaje na `/actuator/health/readiness`.
Wynik jest **zapamiętany na 10 s w samym kontrolerze** (`REUSE_FOR`, zegar z beanu `Clock`), bo endpoint jest publiczny,
a każde sprawdzenie dotyka bazy i Redisa. `management.endpoint.health.cache.time-to-live` by tu nie zadziałało:
actuator zapamiętuje tylko wywołania przez własny adres, a kontroler woła bean `HealthEndpoint` bezpośrednio.

**Logi (2026-10-25).** Trzy źródła, każde z inną retencją:
- **Access log Caddy'ego** — JSON per witryna w `/data/logs/<witryna>-access.log` (wolumen `caddy-data`, więc
  przeżywa `--force-recreate proxy`): `web`, `api`, `dev-api`, `metrics`. Rotacja 50 MiB × 10 i **30 dni**
  (`roll_keep_for`), bo adres IP to dana osobowa (§8). Caddy sam zamienia `Cookie`, `Set-Cookie` i `Authorization`
  na `REDACTED`; filtr dokłada parametr `token` z query (stary klient `DELETE /api/devices?token=`).
  `HEAD /api/health` UptimeRobota jest pomijany (`log_skip`). Czytanie:
  `docker compose exec proxy tail -f /data/logs/api-access.log` (na serwerze z `/srv/fiply-prod`).
- **Identyfikator żądania.** Caddy nadaje każdemu żądaniu UUID: wpisuje go do access logu (`request_id`)
  i wysyła backendowi w `X-Request-Id`. `config/RequestIdFilter` (pierwszy filtr) bierze go do MDC i odsyła
  w odpowiedzi (CORS go eksponuje), a `UserIdLogContextFilter` (po Spring Security) dokłada `sub` z JWT.
  Linia logu z żądania ma prefiks `[req=<id> user=<uuid>]` (`RequestContextConverter` jako
  `LOG_CORRELATION_PATTERN`), linie jobów go nie mają. Nagłówek od klienta przechodzi tylko jako
  `[A-Za-z0-9-]{8,64}` — inaczej nowy UUID, żeby nikt nie wstrzyknął sfałszowanej linii logu.
  Gracz zgłaszający błąd może podać ten identyfikator; z nim znajdziesz i linię Caddy'ego, i błąd backendu.
- **Logi backendu** — konsola kontenera (`docker logs`, json-file 20 MB × 5). Kontener starego koloru znika przy
  każdym wdrożeniu, więc `deploy.sh` **przed `docker rm` zrzuca jego log** do `logs/<kontener>-<czas>.log.gz`
  w katalogu stacku i kasuje archiwa starsze niż `DEPLOY_LOG_KEEP_DAYS` (30). To samo przy nieudanym starcie.

**Loki + Alloy (2026-10-25)** — wszystkie logi serwera w Grafanie, dashboard **„Fiply — logi”** (generowany jak reszta)
i Explore → Loki. Jak Prometheus: jedna instancja w stacku **prod** (`compose.monitoring.yml`), dev i prod rozdziela
etykieta `env`. **Alloy** (następca Promtaila, który ma EOL) czyta:
- logi kontenerów z Docker API (`/var/run/docker.sock`, tylko projekty `fiply-*`) z etykietami `env` (z projektu),
  `service` (usługa compose bez `-blue|-green`, więc oba kolory to `backend`) i `container`. Dla backendu skleja
  stacktrace z linią błędu (`stage.multiline`, linia zaczyna się od daty) i wyciąga `level`. Log starego koloru zostaje
  w Loki po wdrożeniu.
- access logi Caddy'ego z wolumenu `caddy-data` (ro): `service="caddy-access"`, `site`, `env` (`dev-api` → `dev`),
  czas z pola `ts`. Status, IP, URI wyciąga się w zapytaniu (`| json`), nie są etykietami — to by mnożyło strumienie.
⚠️ Socket Dockera to w praktyce root na hoście, nawet z `:ro` — Alloy nie ma portu ani domeny (cAdvisor i tak
ma podobny dostęp). Regexy w `config.alloy` pisz w backtickach: w `"..."` Alloy odrzuca `\d`, `\S` jako nieznane escape'y.
**Loki**: system plików na wolumenie `loki-data`, schemat `v13`/tsdb, **retencja 30 dni** (compactor) — tyle co access log,
bo jest w nim IP. Nie jest wystawiony na zewnątrz; Grafana pyta go po sieci compose.
W Grafanie link `req=…` w linii backendu (pole pochodne) otwiera wszystkie linie tego żądania.

**Alerty Grafany (2026-10-25, #36)** — `provisioning/alerting/fiply.yml`, mail przez SES (`GF_SMTP_*` z tych samych
`MAIL_*` co backend, nadawca `AUTH_MAIL_FROM`) na `ALERT_EMAIL` (domyślnie `contact@fiply.app`):
**ERROR w logu backendu prod** (każda linia w oknie 5 min), **backend prod nie odpowiada** Prometheusowi przez 2 min,
**limit API-Football** poniżej 1 000 na dziś (backfille stają już przy 5 000). Powtórka co 4 h, gdy stan trwa.
W szablonach alertów **nie używaj `$`**: provisioning podstawia zmienne środowiskowe, a `$$values` nie wraca do `$values` (Grafana 12 — „bad character U+0024”, treść maila się nie składa). Pisz `{{ .Values.B.Value }}`.

**Metryki: Prometheus + Grafana na `metrics.fiply.app`** (2026-10-21). Jeden Prometheus i jedna Grafana na serwer,
w stacku **prod** (`deploy/compose.monitoring.yml`, dopisany tylko do `COMPOSE_FILE` prod), bo prod i tak trzyma
jedynego Caddy'ego, a bramka zna wyłącznie `dev|prod`. Dev i prod rozdziela **etykieta `env`**, nie osobne instancje:
każdy dashboard ma przełącznik „Środowisko”, domyślnie `prod`. Co jest zbierane:
- **backend** — `/actuator/prometheus` (Micrometer): ruch HTTP z histogramami per endpoint, JVM, pula Hikari,
  pule wątków (`applicationTaskExecutor`, `pushExecutor`, `mailExecutor`), `@Scheduled`, repozytoria Spring Data,
  cache, `logback_events_total` (liczba WARN/ERROR), klient API-Football per ścieżka (`uri` to stała ścieżka,
  stąd `.uri(path, …)` w `ApiFootballClient`), limit API-Football z nagłówków (`api_football_quota_*`)
  i zaległe publikacje zdarzeń (`events_publications_incomplete|failed`, zapytanie po indeksie częściowym na każdy scrape).
  Prometheus znajduje kopie po DNS-ie sieci `fiply-edge` (`fiply-prod-backend`, `fiply-dev-backend`, oba kolory),
  `env` bierze z nazwy. **Każde środowisko ma osobny wpis `dns_sd_configs`**: nierozwiązana nazwa (dev wyłączony)
wstrzymuje odświeżanie całego wpisu, więc przy wspólnym wpisie prod po zmianie koloru zostałby na starym adresie. Podczas blue/green są przez chwilę dwie kopie — dashboardy sumują ruch, a gauge'e z bazy biorą `max`.
- **eksportery Postgresa i Redisa** — w `compose.edge.yml`, więc stają w **obu** stackach; w `fiply-edge` mają aliasy
  `<projekt>-postgres-exporter` / `<projekt>-redis-exporter` (unikalne, z tego samego powodu co alias backendu).
- **serwer i kontenery** — `node-exporter` i cAdvisor (tylko w prod, widzą cały host); `env` kontenera z etykiety projektu compose.
- **Caddy** — globalne `metrics { per_host }` w `Caddyfile` i wewnętrzna witryna `http://:2020` w `Caddyfile.edge`
  (port nie jest publikowany, więc osiągalna tylko z sieci dockerowej).

**`/actuator/prometheus` jest w `SecurityConfig` publiczne** jak health: nie wychodzi przez Caddy (proxy przepuszcza
tylko `/api/*`), a port backendu na hoście jest związany do `127.0.0.1`. Prometheus też nie ma portu ani domeny;
jedyne wejście z zewnątrz to **formularz logowania Grafany** (`GRAFANA_ADMIN_USER`/`GRAFANA_ADMIN_PASSWORD`,
bez rejestracji, bez dostępu anonimowego, bez Basic Auth w API; Grafana sama blokuje login po serii błędnych prób).
Osobnego `basic_auth` w Caddym nie ma celowo — byłoby to drugie logowanie przed tym samym ekranem.
⚠️ Grafana czyta hasło z env **tylko przy tworzeniu swojej bazy** (wolumen `grafana-data`). Zmiana hasła później:
`docker compose exec grafana grafana cli admin reset-admin-password '<nowe>'`.

Dashboardy są **generowane**: `python deploy/monitoring/grafana/build_dashboards.py` pisze
`deploy/monitoring/grafana/dashboards/*.json` (nie edytuj JSON-a ręcznie, w UI są tylko do odczytu). Grafana
podchwytuje zmianę pliku sama (co 30 s), a `deploy.sh` po wdrożeniu przeładowuje konfigurację Prometheusa (SIGHUP).
Konfiguracje są katalogami, nie pojedynczymi plikami, bo bind mount pliku trzyma stary i-węzeł (jak przy `Caddyfile`).
Retencja 30 dni / 8 GB (`PROMETHEUS_RETENTION_*`). Pamięć: limity sumują się do ~2 GB, realnie ~0,5 GB.
Alerty: alerting Grafany z mailem, opisany wyżej („Alerty Grafany”).

**Testy lokalnie, GitHub tylko wdraża** (decyzja usera 2026-10-14, żeby nie przepalać 2000 minut Actions
organizacji, które dzieli też aplikacja mobilna). Testy chodziły w Actions ~4 min na push, a GitHub liczy każdy
job w górę do pełnej minuty, więc push kosztował ~7 min. Teraz hook `.githooks/pre-push` testuje **dokładnie
wypychany commit** w czystym `git worktree` (`./gradlew test --no-daemon` + `npm test` mocka). Testowanie
katalogu roboczego przepuściłoby niezacommitowany plik. Po zielonych testach hook wysyła commit na
`refs/ci/tested`, bo GitHub nie przyjmie statusu dla commita, którego nie zna. Ten ref nie odpala żadnego
workflowu. Potem hook ustawia na commicie status `tests` = `success` z liczbą testów i dopiero wtedy git
puszcza właściwy push. Wyłączony Docker **blokuje** push, bo CI już nie łapie tego za hook. Push samej
dokumentacji na commit z zielonym statusem dziedziczy go bez testów (te same wzorce co `paths-ignore`).
`deploy.yml` niczego nie testuje, tylko odmawia wdrożenia commita bez statusu `tests` = `success`. To łapie
`--no-verify`, merge w UI GitHuba i agentów w chmurze, którzy hooka nie mają. Wtedy trzeba ręcznie odpalić
`ci.yml` („Run workflow” na `master`): jeden job, testy backendu i mocka, który na zielono sam ustawia ten sam
status. Potem wdrożenie odpala się jeszcze raz. **Merge PR w UI** zawsze tworzy nowy SHA bez statusu (merge
commit, squash i rebase). Bramka szuka wtedy PR-a, z którego commit powstał, i przepuszcza go, gdy ostatni commit
PR-a ma zielony status **i to samo drzewo** (`tree`), czyli przetestowany był dokładnie ten kod. Gałąź za
`master` daje inne drzewo i odmowę, i słusznie, bo połączenia nikt nie testował. Branch protection z wymaganym
statusem byłoby czystsze, ale darmowy plan organizacji nie ma go dla prywatnych repo. Status ustawia lokalny `gh`, więc osoba z prawem zapisu
mogłaby go podrobić. Przy jednym backendowcu to akceptowalne.

**Wdrożenie z GitHuba** (2026-10-13, obrazy z rejestru od 2026-10-14). `.github/workflows/deploy.yml`:
1. sprawdzenie statusu `tests` (wyżej);
2. **obraz budowany raz na commit**: `ghcr.io/fiply-organization/fiply-backend:<sha>` (i `fiply-football-mock:<sha>`
   dla dev), z cache warstw w Actions. Gdy obraz dla tego commita już jest, krok budowania się pomija, więc
   **prod dostaje dokładnie obraz, który chodził na dev**, a nie nowy build;
3. `git archive HEAD docker-compose.yml deploy | ssh … "receive <env>"` — na serwer idą tylko pliki stacku,
   **bez kodu źródłowego**;
4. `ssh … "deploy <env> <sha>"` z tokenem `GITHUB_TOKEN` na stdin. `deploy.sh` loguje się nim do GHCR
   w tymczasowym `DOCKER_CONFIG`, pobiera obraz i kasuje dane logowania. Token wygasa z końcem joba, więc
   **na serwerze nie leży żaden stały token GitHuba**;
5. smoke test `/api/sports` i `/api/scoring-rules`, a po nim sprzątanie rejestru (zostaje 20 najnowszych wersji).

Obrazy są budowane bez attestation (`provenance: false`), bo inaczej rejestr dostaje wersje bez tagu, które
sprzątanie mogłoby skasować spod indeksu. Serwer trzyma lokalnie tylko obrazy obu kolorów, resztę `deploy.sh` usuwa.
Rejestr kontenerów GHCR jest dziś darmowy (limity 500 MB / 1 GB dotyczą innych paczek); GitHub uprzedza o zmianie
miesiąc wcześniej. Zwykły deploy przesyła ~1,3 MB (warstwa aplikacji), zmiana zależności ~141 MB.
Push na `master` wdraża **dev**, **prod** wyłącznie ręcznie (`workflow_dispatch`).
Klucz Actions ma w `authorized_keys` `command="/home/deploy/ci-gate.sh",restrict`
— bramka (kopia w `deploy/ci-gate.sh`, na serwer kopiowana ręcznie, bo `receive` nie może jej sam podmienić)
przepuszcza wyłącznie `receive dev|prod`, `deploy dev|prod <pełny sha>` i `rollback dev|prod`. **`receive` rozpakowuje archiwum na istniejący katalog**
`/srv/fiply-<env>` (tam leżą `.env` i kopie), więc sam `tar -x` nie kasuje plików usuniętych z repo. 2026-10-14
build padł na takich resztkach (klasy wołające usunięty kod). Dlatego bramka trzyma listę wdrożonych plików
w `.deployed-files` i przed rozpakowaniem kasuje te, których nowe archiwum już nie ma, razem z katalogami,
które przez to opustoszały (tylko nadrzędne katalogi skasowanych plików, nic innego). Pierwsze `receive`
po wgraniu bramki tylko zapisuje listę. Zmieniając bramkę, wgraj ją ręcznie:
`ssh.exe deploy@62.238.4.89 "install -m 755 /dev/stdin ~/ci-gate.sh" < deploy/ci-gate.sh`.
Blok `dev-api` w Caddym żyje w `/srv/fiply-prod/deploy/Caddyfile.edge`, więc jego zmiana wchodzi dopiero z wdrożeniem **prod**.
**`dev-api` za kluczem** (2026-12-21, audyt): gdy w `/srv/fiply-prod/.env` jest `DEV_API_KEY`, Caddy przepuszcza na
`dev-api.fiply.app` tylko żądania z nagłówkiem `X-Fiply-Dev-Key: <klucz>` (poza `/api/health`), resztę zbywa 404.
Pusty klucz = brama otwarta, jak dotąd. Basic auth odpadł, bo aplikacja wysyła w `Authorization` swój JWT. Klucz
tylko z `[A-Za-z0-9]` (trafia do wyrażenia CEL w cudzysłowie), np. `openssl rand -hex 24`. Zmienna środowiska Caddy
wymaga **odtworzenia** kontenera (`docker compose up -d proxy`), `caddy reload` jej nie widzi. Kolejność: najpierw
dev/preview buildy aplikacji i środowisko Postmana `fiply-dev` wysyłają nagłówek, dopiero potem klucz na serwerze.
`dev-api` ma też `X-Robots-Tag: noindex`. Strona `fiply.app` dostaje z `(site_headers)` HSTS (bez `includeSubDomains`),
`nosniff`, `X-Frame-Options: SAMEORIGIN`, `Referrer-Policy` i `Permissions-Policy`, także na 404; CSP celowo nie ma
(Astro wstawia skrypty inline, a Turnstile ładuje się z Cloudflare).

**Bezpieczniki wdrożenia** (2026-10-13). Trzy, każdy na inną awarię:
- **Kopia bazy przed każdym `deploy prod`** — robi ją bramka (`deploy/backup-postgres.sh`, ten sam co nocny z crona,
  do `/var/backups/fiply-prod`), zanim nowy backend puści migracje. Kopia nieudana = wdrożenie nie startuje.
  Na dev kopii nie ma — tam baza jest do wyrzucenia.
  Ten sam skrypt archiwizuje wolumen `media-data` (kopie herbów i logo serwowane pod `/media`,
  `docs/agent/api-football.md`) do `fiply-media-<czas>.tar.gz` obok zrzutu. Ten krok jest **niekrytyczny** —
  jego błąd tylko loguje, bo blokowałby wdrożenie prod. Bez pliku na dysku backend wraca do adresu API-Football.
- **Automatyczny rollback po nieudanym smoke teście** — krok w `deploy.yml` odpala `rollback <env>` przez bramkę
  tylko wtedy, gdy `deploy.sh` przeszedł, a API potem nie odpowiada. Gdy padnie sam `deploy.sh` (nowy kontener nie
  wstał), cofać nie ma czego: stary obsługuje ruch dalej. Rollback wraca do obrazu, schematu **nie** cofa — dlatego
  migracje muszą być zgodne wstecz (wyżej). Job i tak kończy się na czerwono, a podsumowanie mówi, czy API wróciło.
- **Zepsuty obraz nigdy nie zostaje „żywym” kolorem** — gdy nowy kolor nie wstanie, `deploy.sh` usuwa jego kontener,
  a ruch dalej obsługuje stary kolor. Rollback zawsze stawia ten kolor, który akurat nie działa, więc wraca do
  ostatniej wersji, która przeszła healthcheck i obsługiwała ruch.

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

**Kontener backendu dostaje każdą zmienną, którą czyta `application.yaml`** (2026-10-15). Compose przekazuje
do kontenera wyłącznie zmienne wypisane w `environment:` usługi `backend` — zmienna z `.env`, której tam
nie ma, nie dociera nigdzie, choć `${ZMIENNA:domyślna}` w YAML-u sugeruje co innego (tak było z rezerwami
backfilli). Nowe wpisy są **gołe** (`NAZWA:` bez wartości): ustawiona w `.env` przechodzi, nieustawiona nie
trafia do kontenera wcale, więc obowiązuje domyślna z `application.yaml` i nie trzeba jej dublować w compose.
Pilnuje tego `ComposeEnvironmentTest` (`docker-compose.yml` jest wejściem zadania `test`, inaczej Gradle
uznałby test za aktualny po samej zmianie compose). Zmiana w `.env` wymaga restartu kontenera — jednorazowy
przebieg z innymi limitami daje `POST /api/admin/sync/jobs/{job}/runs` (`api-football.md`).

**Etap testowy: produkcja z mockiem API-Football** (2026-10-11). Zanim aplikacja zacznie gadać z API
i opłaci się plan Pro, serwer chodzi z profilem `prod` i prawdziwym SES-em, ale dane piłkarskie bierze
z mocka. Walidator przepuszcza mocka **tylko** przy jawnym `FOOTBALL_ALLOW_MOCK=true` i wtedy pomija
wyłącznie dwie kontrole źródła danych (URL i ligi `1001`/`1002`); reszta zostaje, a start loguje WARN.
Mock ma osobny profil compose `mock` (obok `dev`), więc `COMPOSE_PROFILES=proxy,mock` podnosi mocka
**bez** Mailpita. Przejście na prawdziwe API = `docker compose down -v` (świat mocka nie miesza się
z prawdziwymi danymi) i dopiero potem zamrożenie migracji (O-5). Kroki: `docs/DO-USTAWIENIA.md` §2.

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
`API_FOOTBALL_BASE_URL=http://football-mock:8080` + dowolny niepusty `API_FOOTBALL_KEY`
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


# Test obciążeniowy backendu — październik 2026

Stan: `master` `5368581`, czyli z naprawami z audytu (tabela „Stan napraw” w `docs/raporty/audyt-2026-10.md`). Kodu
produkcyjnego nie zmieniałem. Skrypty i wyniki są w `audit/load/`.

**FAKT** = zmierzone. **PRZYPUSZCZENIE** = wniosek albo ekstrapolacja, z opisem, co by go potwierdziło.

## W skrócie

| scenariusz | pierwszy punkt, w którym się psuje | powód |
|---|---|---|
| 1. Sobota 15:00, ruch jak w aplikacji | **~1100 VU ≈ 210–220 RPS**: p50 skacze z 15 ms do ~1 s, p95 do 2,8 s; sufit przepustowości ~250 RPS | **CPU całej maszyny**: Postgres ~1,7 rdzenia + backend ~1,2 rdzenia z 3. Kolejka tworzy się na puli Hikari (20/20, do 1091 czekających). Główny zjadacz to drabinka rang: `previousPositions` na **planie generycznym** robi Seq Scan i sort na dysku, mimo indeksu z V16 |
| 1b. To samo + `plan_cache_mode = force_custom_plan` (jedna linia konfiguracji) | ~1300 VU; sufit ~280 RPS | czas bazy −34%, p95 przy 2000 VU 9,7 s → 5,7 s, 0 błędów; nadal CPU, teraz na czele lista meczów dnia na encjach |
| 2. Gol i rozliczenie 2000 typujących przy 800 VU | gol: **nie psuje się** (2000 pushy w 0,17–0,24 s). Rozliczenie: **push „wynik meczu” po 38 s** | 7948 zadań po rozliczeniu (4 listenery × ~2000 graczy) w jednej puli async z 8 wątkami. Push czeka za przeliczaniem rang (ustalenie 2.2 audytu) |
| 3. Fala logowań + burza refreshy | **~35 maili z kodem/s**: `email/start` p95 0,6 s, przy ~40/s 5,2 s i 503 | **synchroniczny SMTP** w żądaniu (timeout 5 s). Backend i baza są wtedy prawie bezczynne. Limit 20/min/IP działa bez zarzutu. Refresh trzyma się do ~450/s, psuje przy ~760/s przez CPU (podpis RS256) |

Redis, blokady w Postgresie i pamięć **nie są** wąskim gardłem w żadnym scenariuszu:

- Redis: najwyżej ~500 operacji/s i 9% jednego rdzenia;
- `pg_stat_activity.wait_event_type = 'Lock'`: 0 w każdej próbce;
- RSS backendu najwyżej 1,35 GB z limitu 2 GB;
- Postgres najwyżej 200 MB.

---

## Środowisko i metoda

**Maszyna.** 4 rdzenie, 15 GB RAM — tyle vCPU, co CX33 (4 vCPU, 8 GB według cennika Hetzner). Żeby generator
obciążenia nie podbierał CPU serwerowi:

- `backend`, `postgres` i `redis` są przypięte do rdzeni 1–3 (`cpuset`);
- k6, mock API-Football i Mailpit siedzą na rdzeniu 0.

Serwer miał więc **3 rdzenie, nie 4**, i bez Caddy'ego. Wyniki są ostrożnym dolnym oszacowaniem dla CX33.
PRZYPUSZCZENIE: na CX33 punkt załamania będzie ~25–30% wyżej, minus koszt TLS w Caddym i ryzyko „sąsiadów” na
współdzielonych vCPU.

Rdzeń generatora nie przekroczył 34% w scenariuszach 1 i 2 (kolumna „CPU k6”). W scenariuszu 3 doszedł do 100% —
patrz niżej.

**Stos.**

- `docker-compose.yml` z override'em `audit/load/docker-compose.load.yml`:
  - backend z jara z `master`, domyślne limity z compose (`mem_limit` 2 GB, `MaxRAMPercentage` 65, Hikari 20,
    pula async 8);
  - Postgres 16 z domyślną konfiguracją z compose (`shared_buffers` 128 MB, `work_mem` 4 MB) plus
    `pg_stat_statements`;
  - Redis jak na produkcji.
- Profil `prod` różni się od domyślnego tylko wyłączoną dokumentacją API, więc użyłem domyślnego.
- Mock API-Football z compose (`FOOTBALL_SYNC_LEAGUES=1001,1002`, cykl meczu 20 min, żeby mecz z golami i końcem
  zmieścił się w scenariuszu 2).
- Mailpit jako SMTP.

**Dane.**

- `audit/measure/volume-seed.sql`: 10 lig, 3800 meczów, 10 000 graczy, 800 tys. typów, 2000 grup,
  140 tys. `rank_days`.
- Do tego tokeny urządzeń dla wszystkich graczy (`load-seed.sql`), żeby push faktycznie dochodził do
  `PushSender`, i mecze mocka z synchronizacji.

**Tokeny.**

- `up.sh` generuje lokalny klucz RSA do ignorowanego `audit/load/.work/` i przekazuje go jako
  `AUTH_RSA_PRIVATE_KEY`.
- `tokens.py` podpisuje nim JWT dla 10 000 graczy z tymi samymi claimami co `TokenIssuer`.
- Klucz nie trafia do repo.

**Pomiar.** `monitor.py` co sekundę zapisuje:

- CPU i RSS kontenerów (cgroup);
- Hikari aktywne / czekające / wolne oraz pulę async (aktywne, kolejka) — przez `/actuator/metrics`,
  włączone samą zmienną `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE`;
- stan połączeń i czekanie na locki w `pg_stat_activity`;
- kolejkę `event_publication`;
- operacje Redisa;
- zajętość rdzenia generatora.

k6 zapisuje każde żądanie do CSV. `summarize.py` i `plateaus.py` liczą percentyle. `pg_stat_statements` jest
zerowane przed każdym scenariuszem.

**Zastrzeżenie co do gęstości meczów.** Cykl mocka 20 min daje **72 mecze dziennie w lidze mocka** (realnie
~8–10). Na dziś wychodzi 154 mecze, a na miesiąc 1756 (realnie ~90 i ~500). To zawyża koszt list meczów
(`/api/competitions/counts`, `/api/me/fixtures/days`) mniej więcej 1,7× dla dnia i 3,5× dla miesiąca. Nie zmienia
to kolejności wąskich gardeł w scenariuszu 1 — drabinka była pierwsza — ale w 1b udział list jest zawyżony.

**Sesja VU** (`saturday.js`) odtwarza wywołania aplikacji z raportu zgodności (`docs/raporty/zgodnosc-aplikacji-2026-10.md`):

- **Start:** konto, sporty, katalog rozgrywek, grupy.
- **50% — Typy:** liczniki dnia, kropki miesiąca, dwie rozwinięte rozgrywki; potem 1–2 odświeżenia co 30 s,
  jak `LIVE_REFRESH_MS` w aplikacji.
- **30% — ekran meczu:** detal, mój typ, rozkład, zdarzenia, statystyki, składy, forma, wynik; w 30% przypadków
  zapis typu i odczyt po zapisie.
- **20% — rankingi:** tabela rangi (30% widok „Znajomi”), moja ranga, w połowie przypadków grupa i jej ranking.
- **Przerwy** 3–10 s.

Jeden VU to ~0,2 żądania/s. To intensywny, ciągle klikający gracz. PRZYPUSZCZENIE: przeciętny użytkownik
z aplikacją w tle generuje mniej, więc 1000 VU to więcej niż 1000 „otwartych aplikacji”. Twardą liczbą jest RPS.

---

## Scenariusz 1 — sobota 15:00 (500 → 2000 VU)

Rampa po 500 VU: 2 min wzrostu, 3 min stałego obciążenia. Percentyle z faz stałych (`plateaus.py`, bez
pierwszych 30 s fazy):

| VU | RPS | p50 ms | p95 ms | p99 ms | błędy |
|---:|---:|---:|---:|---:|---:|
| 500 | 104 | 8 | 73 | 266 | 0 |
| 1000 | 204 | 15 | 172 | 670 | 0 |
| 1500 | 251 | 973 | 2 804 | 4 219 | 0 |
| 2000 | 229 | 3 666 | 9 666 | 14 288 | 3 × 500 (0,01%) |

Pełny przebieg minuta po minucie: `audit/load/results/s1-saturday/summary.md`.

**Pierwszy punkt załamania: ~1100 VU (~215 RPS)** — FAKT.

- Minuta 9: p95 343 ms. Minuta 10 (1341 VU): p50 771 ms, p95 2,4 s.
- Przepustowość przestaje rosnąć przy ~250 RPS, a przy 2000 VU **spada** do ~230.
- Już przy ~600 VU pula Hikari jest pełna (20/20) i pojawiają się pierwsze czekające wątki. Przy 2000 VU czeka
  ich do **1091**.
- 3 błędy 500 to `Connection is not available, request timed out after 30000ms (total=20, active=20, idle=0,
  waiting=950–1029)` (`results/s1-saturday/backend-warnings.txt`).

**Powód — dowód krok po kroku:**

1. **CPU jest wyczerpane.** Przy 2000 VU Postgres zużywa średnio 1,75 rdzenia, a backend 1,17 — razem ~2,9 z 3.
2. **Kolejka stoi przed bazą, nie w aplikacji.** Endpointy obsługiwane z cache Redisa (`/lineups`, `/form`,
   `/stats`) mają w szczycie p50 **7–14 ms**, a każdy endpoint z zapytaniem do bazy — p50 **3,5–7,8 s**.
3. **Blokady i Redis są poza podejrzeniem.** Zero czekania na locki, Redis ~100 operacji/s.
4. **Najdroższe zapytanie** (`results/s1-saturday/pg-top.tsv`) to `previousPositions` z tabeli rangi:
   - 5049 wywołań, **średnio 937 ms**, łącznie 4733 s — **53% czasu zapytań z top 30 `pg_stat_statements`**;
   - **4,8 mln bloków tymczasowych**, czyli ~38 GB sortowania na dysku.
   Pozostałe trzy zapytania drabinki dokładają kolejne 1306 s.
5. **Dlaczego indeks z V16 nie pomaga.** Zapytanie idzie jako prepared statement. Po 5 wykonaniach na połączeniu
   Postgres przechodzi na **plan generyczny**. Warunek `(:everyone = true or r.user_id in (:players))` psuje
   szacunek (23 tys. zamiast 130 tys. wierszy), więc plan generyczny wybiera `Seq Scan on rank_days` +
   `Sort Method: external merge Disk: 7904kB`. Odtworzone przez `PREPARE` i 7 × `EXECUTE`:
   - plan niestandardowy: `Index Only Scan using idx_rank_days_latest`, 60–71 ms;
   - plan generyczny: Seq Scan i sort na dysku, 143 ms bez obciążenia, 937 ms przy obciążeniu.
   Pomiar w audycie (1.1) robił EXPLAIN z wartościami wpisanymi wprost, dlatego tego nie złapał.
6. **Druga pozycja** to zapytanie listy meczów po zakresie dat `findByKickoffRange` (pełne encje z drużynami,
   sezonem i ligą):
   - wołane przez `/api/competitions/counts` (cały dzień, wszystkie ligi) i `/api/me/fixtures/days` (cały
     miesiąc);
   - 61 tys. wywołań, średnio 38,5 ms, ~620 wierszy na wywołanie — 26% czasu bazy (zawyżone przez gęstość
     mocka, patrz zastrzeżenie);
   - to ustalenie 1.5 z audytu, „odłożone”.
7. **Pula jest zajęta także przez Javę, nie tylko przez SQL.** Przy 2000 VU z 20 trzymanych połączeń średnio 13
   wykonuje SQL, a ~6 jest `idle in transaction` — backend trzyma transakcję i mapuje encje.

## Scenariusz 1b — ta sama rampa z `plan_cache_mode = force_custom_plan`

Jedna zmiana: `ALTER DATABASE fiply SET plan_cache_mode = force_custom_plan` plus restart backendu. Baza była po
scenariuszach 2 i 3 nieco większa (7 tys. kont z fali logowań, typy z meczu).

| VU | RPS przed → po | p50 ms przed → po | p95 ms przed → po | p99 ms przed → po | błędy przed → po |
|---:|---|---|---|---|---|
| 500 | 104 → 104 | 8 → 10 | 73 → 57 | 266 → 113 | 0 → 0 |
| 1000 | 204 → 199 | 15 → 15 | 172 → 251 | 670 → 588 | 0 → 0 |
| 1500 | 251 → 273 | 973 → 486 | 2 804 → 1 672 | 4 219 → 2 716 | 0 → 0 |
| 2000 | 229 → 270 | 3 666 → 2 420 | 9 666 → 5 663 | 14 288 → 8 688 | 3 → 0 |

**Co się zmieniło** — FAKT (`results/s1b-saturday-custom-plan/`):

- `previousPositions` średnio **241 ms zamiast 937 ms** i **0 bloków tymczasowych**;
- łączny czas zapytań z top 30 **−34%** (8944 s → 5902 s);
- sufit przepustowości **+12%** (~250 → ~280 RPS);
- p95 przy 2000 VU **−41%**.

**Czego nie zmieniło.** Punkt załamania przesunął się tylko do ~1300 VU, bo maszyna nadal jest CPU-bound.

- Na czele jest teraz `findByKickoffRange`: 46% czasu bazy, średnio 39,8 ms.
- Drabinka jako całość to nadal ~41%: cztery zapytania po ~10 tys. wierszy, razem ~450 ms czasu bazy na jedno
  wejście na tabelę rangi.
- 1000 VU bez poprawy (p95 251 vs 172 ms, w granicach rozrzutu jednej minuty ze skokiem do 428 ms).

---

## Scenariusz 2 — gol i rozliczenie meczu z 2000 typującymi przy 800 VU ruchu tła

**Przebieg:**

- Mecz mocka `14933221` (liga 1001), 2000 graczy × 2 zakłady (`EXACT_SCORE`, `CARDS`), każdy gracz z tokenem
  urządzenia.
- Cały pipeline jak na produkcji: live poll co 60 s → zapis wyniku → `FixtureScoreChangedEvent` → typujący →
  `FixtureGoalDetected` → `@Async AFTER_COMMIT` → `NotificationsApi.send`. Koniec meczu → `FixtureFinishedEvent`
  → rozliczenie → zdarzenia per gracz → push wyniku.
- **Moment zdarzenia** to `fixtures.updated_at` (ta sama transakcja publikuje zdarzenie), próbkowany co 0,5 s.
- **Moment wysyłki** to log `LoggingPushSender` (bez FCM wypisuje każdą wysyłkę).
- Wyniki: `results/s2-goal/latency.md`.

| zdarzenie | pushy | pierwszy po | ostatni po |
|---|---:|---:|---:|
| gol 1:0 | 2000 | 0,04 s | 0,17 s |
| gol 1:1 | 2000 | 0,09 s | 0,24 s |
| gol 1:2 | 2000 | 0,05 s | 0,22 s |
| koniec meczu (wynik) | 2000 | **38,19 s** | **38,30 s** |

**Gol jest szybki** — FAKT. Naprawy 2.1 (`@Async`) i 5.3 (`findBettorsOfFixture`) działają.

- Od zapisu wyniku do ostatniego z 2000 pushy mija mniej niż ćwierć sekundy.
- Opóźnienie widziane przez gracza to głównie interwał live polla (do 60 s) plus opóźnienie samego API-Football.
  Ten test go nie mierzy.

**Wynik meczu przychodzi po 38 s** — FAKT, przebieg z monitora sekunda po sekundzie:

| od gwizdka | co się dzieje |
|---|---|
| +1,5 s | `settled_at` typów i punkty graczy (`users.points_calculated_at` +1,7 s) — wartości liczone na początku transakcji |
| +1…+10 s | transakcja rozliczenia pod globalną blokadą `points-settlement` trwa; w rejestrze 1 zdarzenie w wieku do 6,9 s |
| +12 s | commit: naraz **7948 zadań** w puli async (kolejka 7948, 8 aktywnych wątków); Hikari 20/20, 26 czekających |
| +12…+39 s | kolejka schodzi w tempie ~290 zadań/s; rangi graczy przeliczone między +10,3 a +38,2 s |
| +38,2 s | dopiero teraz `FixtureSettled` → push wyniku do 2000 graczy |

**Powód.**

- `@Async` z naprawy 2.1 idzie na **tę samą** pulę `applicationTaskExecutor` (8 wątków, FIFO) co wszystkie
  `@ApplicationModuleListener`.
- Push wyniku staje za ~8000 zadaniami (ranga, ranking, użytkownik, odznaki dla każdego gracza).
- Gol w innym meczu, który padłby w tym oknie, czekałby tak samo — do ~27 s.
- To jest ustalenie 2.2 audytu („osobny executor dopiero, gdyby pomiar pokazał opóźnione GOL!”). Pomiar to
  pokazuje.

**Wpływ na ruch tła** — FAKT.

- W minucie rozliczenia p95 wzrosło z 60–90 ms do **218 ms**, p99 do **649 ms**, a na połączenie czekało do 29
  wątków.
- Krótko, ale przy 800 VU (pod punktem załamania).

PRZYPUSZCZENIE: w sobotę o ~16:50 kończy się kilka meczów naraz.

- Transakcje rozliczeń są serializowane globalną blokadą (~10 s każda przy 2000 typujących), a zadania sumują się
  w jednej kolejce.
- Przy 8 meczach to ~80 s samych rozliczeń i ~64 tys. zadań (~220 s), czyli push wyniku po 3–4 minutach.
- Potwierdzić testem z kilkoma meczami mocka kończącymi się w tej samej minucie.

---

## Scenariusz 3 — fala logowań i refreshy

### 3a. Fala nowych logowań

Przebieg:

- rosnąca częstotliwość: 10 → 20 → 40 logowań/s (`logins.js`);
- każde logowanie z innego IP przez `X-Forwarded-For` — backend ufa temu nagłówkowi od sieci Dockera, jak od
  Caddy'ego;
- kroki: `email/start` → kod z Mailpita → `email/verify` → `GET /api/me/account` → 2 × `refresh`;
- równolegle 5 VU „napastnika” z jednego IP woła `email/start` co 0,2 s.

| minuta (tempo `email/start`) | `email/start` p50 / p95 / p99 ms | 503 | `email/verify` p95 | `refresh` p95 |
|---|---|---:|---:|---:|
| 1 (~22/s) | 18 / 30 / 53 | 0 | 22 | 13 |
| 2 (~36/s) | 163 / 582 / 989 | 0 | 26 | 16 |
| 3 (~32/s, kolejka) | 1 328 / 5 173 / 5 217 | 213 (11%) | 29 | 18 |
| 4 (~26/s, kolejka) | 3 483 / 5 201 / 5 242 | 570 (36%) | 29 | 17 |

**Limit działa i nie wywraca** — FAKT.

- Napastnik dostaje w każdej minucie **dokładnie 20** przepuszczonych żądań, resztę jako 429 z `Retry-After`
  w ~2 ms (1384–1455 odmów na minutę).
- Wszyscy pozostali, z innych IP, nie są dotknięci.
- `verify` i `refresh` przez cały test p95 < 30 ms.
- Zero błędów bazy i zero zajętej puli: Hikari najwyżej 6 aktywnych.

**Psuje się wysyłka maila, nie backend** — FAKT.

- Przy ~35 maili/s `email/start` czeka na SMTP. 503 to `Email code could not be sent: MailSendException …
  Exception reading response`, czyli read timeout 5 s (`results/s3-logins/backend-warnings.txt`).
- Backend zużywa wtedy ~0,9 rdzenia, Postgres ~0,2.
- **Uczciwie:** serwerem SMTP był Mailpit na rdzeniu 0 razem z k6, a ten rdzeń doszedł do 100%. Jego wyszukiwarka
  (z niej k6 brał kody) odpowiadała w p50 23 s, stąd `code_delivery_ms` p95 28 s. Konkretna liczba ~35/s to
  granica Mailpita na tej maszynie, nie SES.
- Sam mechanizm jest prawdziwy: `email/start` czeka synchronicznie na SMTP z timeoutem 5 s i przy wolnym
  dostawcy oddaje 503.
- PRZYPUSZCZENIE: SES ma limit szybkości wysyłki konta (nowe konta produkcyjne zwykle ~14 maili/s). Fala
  logowań, np. po kampanii albo push „zaloguj się”, dojdzie do niego wcześniej niż do czegokolwiek w backendzie.
  Sprawdzić w konsoli SES.

### 3b. Burza refreshy (`refresh.js`)

Przebieg: 10 000 tokenów odświeżania wstawionych SQL-em (`refresh-seed.sql`, hash jak w `Tokens.sha256Hex`).
Każdy VU prowadzi własny łańcuch rotacji; tempo 100 → 200 → 400 → 800/s.

| minuta | RPS | p50 / p95 / p99 ms | CPU backend | Hikari czekające (max) |
|---|---:|---|---:|---:|
| 1 | 229 | 6 / 10 / 16 | 0,9 rdzenia | 0 |
| 2 | 456 | 7 / 20 / 79 | 1,4 | 80 |
| 3 | 760 | 145 / 796 / 1 340 | 2,0 | 493 |
| 4 | 306 (kolejka) | 772 / 3 092 / 4 761 | 2,1 | 1 088 |

**Wynik:** zero błędów i zero fałszywych wykryć ponownego użycia tokenu.

- Psuje się przy ~760/s.
- Powód: CPU backendu (2 z 3 rdzeni). Każdy refresh to podpis RS256 i transakcja z `PESSIMISTIC_WRITE` + dwa
  zapisy. Pula jest pełna z tego samego powodu.
- Dla skali: 10 000 graczy odświeża się w tempie ~11/s (access token 15 min). Zimny start wszystkich w ciągu
  minuty to ~170/s. Zapas jest 4–5-krotny.

---

## Wąskie gardła — podsumowanie z dowodem

| # | wąskie gardło | dowód | skutek |
|---|---|---|---|
| W1 | Drabinka rang: plan generyczny `previousPositions` (Seq Scan + sort na dysku) i cztery pełne przejścia po tabeli na każde wejście | `pg-top.tsv` S1: 53% czasu bazy, 937 ms średnio, 4,8 mln bloków tymczasowych; `PREPARE`/`EXECUTE` odtwarza plan | główna przyczyna załamania przy ~1100 VU |
| W2 | Lista meczów dnia i kalendarz miesiąca na pełnych encjach, wspólne dla wszystkich graczy, odświeżane co 30 s | S1b: 46% czasu bazy, 67 tys. wywołań, ~620 wierszy na wywołanie | po W1 to następny sufit (zawyżony 1,7–3,5× przez gęstość mocka) |
| W3 | CPU maszyny: Postgres + backend na tych samych rdzeniach | ~2,9 z 3 rdzeni przy załamaniu w S1 i S1b | pula Hikari to tylko miejsce, gdzie widać kolejkę — większa pula nie pomoże |
| W4 | Jedna pula async dla pushy i przeliczeń po rozliczeniu | S2: push wyniku 38 s, kolejka 7948 zadań | opóźnione „wynik meczu” i potencjalnie „GOL!” w innych meczach |
| W5 | Rozliczenie meczu w jednej ~10-sekundowej transakcji pod globalną blokadą | S2: commit ~+10–12 s po gwizdku przy 2000 typujących | serializacja rozliczeń przy wielu końcach meczów naraz (PRZYPUSZCZENIE co do skali) |
| W6 | Synchroniczna wysyłka maila w `email/start` | S3a: p95 = timeout 5 s, 503 przy przeciążonym SMTP | fala logowań zależy od przepustowości dostawcy maili |
| W7 | Połączenie trzymane podczas pracy w Javie | `idle in transaction` 6–8 z 20 połączeń przy 2000 VU | ~30–40% czasu puli to nie SQL |

---

## Rekomendacje

Kolejność według zysku do nakładu. Najpierw konfiguracja serwera CX33 (bez wdrażania kodu), potem zmiany w kodzie.

### Konfiguracja serwera (CX33)

| # | zmiana | zysk | nakład | dowód / uwaga |
|---|---|---|---|---|
| K1 | `plan_cache_mode = force_custom_plan` dla bazy `fiply` (`ALTER DATABASE fiply SET …` albo `-c plan_cache_mode=…` w `command` Postgresa w compose); alternatywnie `prepareThreshold=0` w `SPRING_DATASOURCE_URL` | −34% czasu bazy, +12% przepustowości, p95 przy 2000 VU −41%, 0 błędów | S (jedna linia + restart) | zmierzone w S1b. Koszt: planowanie przy każdym zapytaniu; w pomiarze p50 przy 500 VU wzrosło z 8 do 10 ms. Po naprawie C1 można wrócić do domyślnego |
| K2 | `spring.datasource.hikari.connection-timeout` z 30 s na **10 s** (`SPRING_DATASOURCE_HIKARI_CONNECTION_TIMEOUT=10000`) | szybka odmowa zamiast pracy dla klienta, który już się poddał | S | aplikacja przerywa żądanie po **20 s** (`REQUEST_TIMEOUT_MS`, `fiply-app/lib/api/client.ts:16`), a backend czekał na połączenie 30 s (500 w S1). PRZYPUSZCZENIE co do wielkości zysku |
| K3 | **Nie** zwiększać `DB_POOL_SIZE` (20) | — | — | przy załamaniu CPU jest wyczerpane (~2,9/3 rdzenia); więcej połączeń to więcej przełączania na tym samym CPU. Rozsądny sufit dla 4 vCPU to 10–20 |
| K4 | **Nie** zwiększać `ASYNC_POOL_SIZE` (8) przed naprawą C3 | — | — | zadania async biorą połączenia z tej samej puli 20; w S2 przy 8 wątkach Hikari już było 20/20 z 26 czekającymi |
| K5 | Sprawdzić i podnieść limit szybkości wysyłki SES (maile/s) przed kampanią | fala logowań nie skończy się 503 | S (formularz AWS) | S3a: `email/start` zależy synchronicznie od SMTP. PRZYPUSZCZENIE co do domyślnego limitu ~14/s |
| K6 | Postgres: `shared_buffers` 1–2 GB, `effective_cache_size` ~4 GB (8 GB RAM) | na dziś ~0; na przyszły wolumen | S | dziś baza ma 432 MB i hit ratio 99,6% — nie jest wąskim gardłem. Zapas pamięci na CX33 jest: backend ≤ 1,35 GB, Postgres ≤ 0,2 GB, Redis grosze |
| K7 | Monitoring produkcyjny: Hikari `pending`, kolejka puli async, `pg_stat_statements` | wczesne ostrzeżenie | S | wszystkie trzy były kluczowe w tym teście. `/actuator/metrics` jest dziś wyłączone i niech zostanie; metryki do Prometheusa/logów, nie do publicznego endpointu |

### Zmiany w kodzie

| # | zmiana | zysk | nakład | dowód |
|---|---|---|---|---|
| C1 | Drabinka rang: rozdzielić `(:everyone = true or r.user_id in (:players))` na dwa zapytania (globalne / krąg) w `PlayerRankSeasonRepository` (`previousPositions`, `ladder`, `positionOf`, `ladderSize`) | plan generyczny trafia w indeks bez K1 | S | W1: z wartościami 60 ms, generycznie 143 ms + sort na dysku |
| C2 | „Wczorajsze pozycje” liczone raz na dobę (krok 2 ustalenia 1.1 audytu) i trzymane w Redisie per `(sport, sezon, dzień, zakres)` | znika ~240 ms czasu bazy na każde wejście na tabelę rangi (największe pojedyncze zapytanie po K1) | M | S1b: 1290 s z 5902 s czasu bazy |
| C3 | Osobny executor dla listenerów pushy (`@Async("pushExecutor")`), żeby nie stały w kolejce za przeliczaniem rang | push wyniku 38 s → ~0,2 s; „GOL!” odporny na rozliczenia w innych meczach | S | W4, S2 |
| C4 | Lista meczów dnia i miesiąca: cache w Redisie na 15–30 s per `(dzień lub miesiąc, strefa)` w `FootballApiImpl.fixtures(LocalDate, ZoneId)` / `fixtures(YearMonth, ZoneId)` oraz projekcja zamiast encji (ustalenie 1.5) | wynik jest identyczny dla wszystkich graczy, a aplikacja odpytuje go co 30 s. PRZYPUSZCZENIE: >90% trafień w cache w sobotę | S–M | W2: 46% czasu bazy w S1b |
| C5 | Rozliczenie: krótsza transakcja pod `points-settlement` (zbiorczy `UPDATE` wyników, zdarzenia per gracz poza blokadą albo w paczkach) | rozliczenia wielu meczów naraz przestają się kolejkować | M | W5. Uwaga na regułę z `CLAUDE.md`: suma pod advisory lock zostaje. **Zrobione 2026-11 (audyt, paczka 2):** zbiorczy `UPDATE` wyników grupami po wyniku; zdarzenia per gracz dalej pod blokadą |
| C6 | Węższe transakcje odczytu: mapowanie na DTO i wywołania innych modułów poza `@Transactional(readOnly = true)`, gdzie to możliwe | mniej połączeń „idle in transaction” | M | W7. Wymaga przejścia po endpointach z listy szczytu. **Zrobione 2026-11-11 (#42):** `competitionFixtures`, `competitionCounts`, `fixtureDays` i rozkład typów nie mają zewnętrznej transakcji, każdy port bierze połączenie tylko na swój odczyt (`NarrowReadTransactionsIntegrationTest`) |
| C7 | `email/start` z wysyłką poza żądaniem (kolejka/outbox) albo krótszym timeoutem SMTP | odporność fali logowań na wolnego dostawcę | M | W6. **Zrobione 2026-10-19:** `MailQueue` (pula 4 wątków, kolejka 1000, ponawianie w tle; 503 tylko przy pełnej kolejce) — `docs/agent/bezpieczenstwo.md` §7a |

PRZYPUSZCZENIE, oparte na udziałach w czasie bazy z S1b: K1+C1+C2+C4 zdejmują z bazy większość dzisiejszego
obciążenia, więc sufit przesunie się wyraźnie powyżej dzisiejszych ~280 RPS. Zmierzyć tym samym
`run-scenario.sh` po wdrożeniu.

---

## Po poprawkach — pomiar 2026-10-14 (C1, C3, C4)

Po wdrożeniu C1 (rozdzielone zapytania drabinki) i C3 (pula pushy) powtórzyłem scenariusz 1 na
**innej maszynie**: 6 rdzeni, serwer przypięty do 3, k6 w kontenerze na 2 osobnych rdzeniach,
rampa 500 → 1000 → 1500 VU (`RAMP=1m`, `HOLD=2m`), ta sama baza (`volume-seed.sql` + `load-seed.sql`),
przed drugim przebiegiem przywrócona z kopii. Bez `monitor.py`, bo czyta cgroup Linuksa.
Liczby bezwzględne nie są porównywalne z tabelami wyżej. Porównywalne są dwa przebiegi poniżej.

| | `master` `dbee6de` (C1 + C3) | gałąź `perf/fixture-day-cache` (+ C4 + plan) |
|---|---:|---:|
| żądań (RPS) | 120 639 (204/s) | 120 466 (204/s) |
| błędy | 0 | 0 |
| p50 / p95 / p99 | 6,1 / 70 / 179 ms | 3,4 / 25 / 62 ms |
| **łączny czas zapytań** | **804 s** | **201 s (−75%)** |
| lista meczów dnia/miesiąca (`findByKickoffRange`) | 29 794 wywołań, 247 s | **91 wywołań, 0,7 s** |
| „wczorajsze pozycje” (`previousPositions`, wszyscy) | 160 ms średnio, 2,2 mln bloków tymczasowych | **32 ms, 0 bloków tymczasowych** |

FAKT — wnioski:

- **C1 nie wystarczył.** Po rozdzieleniu zapytań plan ogólny wariantu „wszyscy” nadal robił Seq Scan
  i sort na dysku. Odtworzone przez `PREPARE` i 7 × `EXECUTE`: plan z wartościami czyta indeks
  `idx_rank_days_latest` (48 ms), plan ogólny sortuje 130 tys. wierszy (`external merge Disk: 7904kB`,
  104 ms). Przyczyną jest szacunek warunku `r.day < :today` bez znanej daty, nie tylko `:everyone`.
  Poprawka: transakcja drabinki ustawia `plan_cache_mode = force_custom_plan` lokalnie
  (`set_config(…, true)`). Reszta bazy zostaje na planach z cache'u.
- **C4 zdejmuje listę meczów prawie do zera.** Cache `catalog-fixture-day` i `catalog-fixture-month`
  (15 s, klucz `dzień:strefa`) zamienia ~30 tys. zapytań na kilkadziesiąt.
- Przepustowość jest ta sama, bo ograniczała ją liczba VU, a nie serwer: maszyna z 1500 VU się nie
  nasyciła. PRZYPUSZCZENIE: przy −75% czasu bazy punkt załamania z scenariusza 1 przesuwa się wyraźnie
  wyżej. Potwierdzić rampą do nasycenia na maszynie z 3–4 rdzeniami.
- Po zmianie na czele są trzy zapytania drabinki (razem ~130 s z 201 s). Następny krok to C2,
  czyli „wczorajsze pozycje” liczone raz na dobę.

## C2 — pomiar 2026-10-14 wieczorem

Ta sama maszyna i ten sam scenariusz, ale komputer był tego wieczoru wyraźnie bardziej zajęty
(`master` dał 362 s czasu bazy zamiast porannych 201 s). Dlatego oba warianty zmierzyłem jeden po
drugim, każdy na świeżo zaseedowanej bazie; porównywać należy tylko kolumny tej tabeli.

| | `master` `a37eeb2` (C1, C3, C4) | gałąź `perf/previous-positions-cache` (+ C2) |
|---|---:|---:|
| żądań (RPS) | 120 161 (203/s) | 120 041 (203/s) |
| błędy | 46 × 409 na `PUT …/prediction` | 66 × 409 na `PUT …/prediction` |
| średnio / p95 / p99 | 26,7 / 112 / 266 ms | 19,4 / 65 / 260 ms |
| **łączny czas zapytań** | **362 s** | **175 s (−52%)** |
| „wczorajsze pozycje” (wszyscy) | 2 468 wywołań, 144 s (58 ms) | **1 przeliczenie na dobę** |

FAKT — wnioski:

- „Wczorajsze pozycje” znikają z bazy: w Redisie po przebiegu jest jeden hash
  (`ranks:previous:FOOTBALL:2026-AUTUMN:2026-10-14:-1:2147483647:0`), a zapytanie nie ma go w czołówce.
- Teraz na czele są dwa pozostałe zapytania drabinki: strona (`ladderOfEveryone`, 18 ms) i pozycja
  oglądającego (`positionAmongEveryone`, 12 ms), razem ~74 s ze 175 s. Obie numerują cały sezon
  `row_number()`; kolejny krok to pozycja z indeksu albo z sorted setu, osobna decyzja.
- Błędy 409 są w obu wariantach i nie mają związku z C2. „Nadchodzące” mecze z `load-seed.sql`
  (`…190`–`…199`) mają dziś start co kwadrans od 18:00 UTC, a te przebiegi szły około 18:30–18:55 UTC,
  więc część typów trafiała już po gwizdku. Rano wszystkie te mecze były jeszcze przed startem.

## Tabela rangi z indeksu — pomiar 2026-10-19 (#42)

Dwa zapytania, które zostały po C2 (strona i pozycja oglądającego), numerowały cały sezon `row_number()`
przy każdym wejściu. Teraz czytają indeks `V22` ułożony w kolejności tabeli (`docs/agent/model-i-dane.md`, `V22`).
Pomiar `audit/measure/run.sh` (10 000 graczy w sezonie, `auto_explain`), czas bazy na jedno żądanie,
średnia z 3 ciepłych przebiegów:

| | `master` `41d2f74` | gałąź `ranks/ladder-from-index` |
|---|---:|---:|
| `GET /api/leaderboard/ladder` — strona | 14,6 ms (Sort + WindowAgg) | **0,07 ms** (Index Only Scan + Limit) |
| — pozycja oglądającego | 9,9 ms | **3,9 ms** (`count(*)` po indeksie) |
| — liczności | 1,9 ms | 2,6 ms (po dywizjach, potrzebne do `placeInTier`) |
| **razem** | **26,3 ms** | **6,6 ms (−75%)** |
| `GET /api/leaderboard/ladder?around=ME` razem | 23,5 ms | **11,8 ms (−50%)** |

FAKT — wnioski:

- Strona od góry jest praktycznie darmowa; strona wokół gracza z połowy tabeli i jego pozycja kosztują tyle,
  ile wierszy jest nad nim (przejście po indeksie, bez sortowania). W pomiarze `Heap Fetches` = liczba wierszy,
  bo seed nie był odkurzony; po `VACUUM` (autovacuum na prod) to czysty odczyt indeksu.
- Dalsza poprawa (pozycja w O(log n)) wymagałaby sorted setu w Redisie utrzymywanego przy każdym przeliczeniu
  rangi. Przy tych liczbach nie jest potrzebna.

## Jak powtórzyć

Wymagania: Docker, k6, Python 3 z `cryptography` i `psycopg2-binary`.

```bash
audit/load/up.sh                                  # build jara, compose z override'em, seed, klucz testowy, tokeny
audit/load/run-scenario.sh s1-saturday audit/load/saturday.js
docker exec fiply-load-postgres-1 psql -U fiply -d fiply -c "ALTER DATABASE fiply SET plan_cache_mode = force_custom_plan"
docker restart fiply-load-backend-1
audit/load/run-scenario.sh s1b-saturday-custom-plan audit/load/saturday.js
BACKGROUND_VUS=800 audit/load/goal-scenario.sh    # czeka na najbliższy mecz mocka ligi 1001
audit/load/run-scenario.sh s3-logins -e PEAK_RATE=40 audit/load/logins.js
docker exec -i fiply-load-postgres-1 psql -q -U fiply -d fiply -v run=2 < audit/load/refresh-seed.sql
audit/load/run-scenario.sh s3b-refresh -e RUN_ID=2 -e PEAK_RATE=800 audit/load/refresh.js
python3 audit/load/plateaus.py audit/load/results/raw/s1-saturday/k6.csv.gz
```

Wyniki każdego scenariusza są w `audit/load/results/<scenariusz>/`:

- `summary.md` — minuta po minucie oraz endpointy w szczycie;
- `k6-summary.json`, `monitor.csv`;
- `pg-top.tsv` — top 30 z `pg_stat_statements`;
- `backend-warnings.txt`;
- dla scenariusza 2 dodatkowo `latency.md`, `settlement.tsv` i `fixture.csv`.

Surowe CSV k6 i logi (`results/raw/`, ~60 MB) są w `.gitignore`.

Zmienne:

- `LOAD_SERVER_CPUS` (domyślnie `1-3`) i `LOAD_CLIENT_CPUS` (`0`) zmieniają podział rdzeni;
- `STEP_VUS`, `PEAK_VUS`, `RAMP`, `HOLD` zmieniają rampę scenariusza 1.

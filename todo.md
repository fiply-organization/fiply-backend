# TODO — pozostały zakres backendu „Typer/Hunch"

> **Nowy w projekcie? Przeczytaj tę sekcję i §8, resztę czytaj na żądanie.**

## START TUTAJ

**Czym jest ten plik.** Jedyne źródło prawdy o **pozostałym zakresie** backendu.
`CLAUDE.md` mówi, **jak** budujemy (architektura, konwencje, decyzje); ten plik mówi,
**co** zostało do zbudowania i w jakiej kolejności. Po każdej domkniętej pozycji odhacz
ją **tutaj**. `CLAUDE.md` **nie prowadzi już statusów** (§10/§10b usunięte 2026-08-01) —
dopisuj tam wyłącznie nowe decyzje, konwencje i pułapki.

### Stan na 2026-08-01 (zweryfikowany z kodem)

| Etap | Zakres | Status |
|---|---|:--:|
| 0 | Decyzje produktowe i techniczne | ✅ wszystkie 8 rozstrzygnięte, patrz §7 |
| 1 | Szlif kontraktu (kod drużyny, sezon, VOID, nazwy graczy, `/events`, niezależne zakłady) | ✅ |
| 2 | Fundament danych (paginacja, `standings`, `player_statistics`, picker) | ✅ |
| 3 | Pionowe ekranu meczu (Składy, Statystyki, Forma) | ✅ |
| 4 | Warstwa społeczna + leaderboardy | ✅ (trend i materializacja punktów grupowych świadomie odłożone) |
| 5 | Rynki długoterminowe (6 rynków) | ✅ |
| 6 | Powiadomienia, CRUD grup, kalendarz, reszta długu | ✅ (zostaje maskowanie PII w logach, §4.2) |
| 7 | **Profil i ustawienia** (`api-widoki-profil.pdf`) | 🟡 **tu jesteśmy** — konto + wyciszenie zrobione, reszta czeka na decyzje |

**Cały ekran meczu i cała nawigacja z makiet są pokryte.** Zostały dwie funkcje:
społeczność (rozkład %, ranking meczu, porównanie typów) i rynki sezonowe.

Kontrakty **ekran po ekranie** (co front oczekuje, z czego to policzyć, czego brakuje) —
**`api-widoki.md`**, wyprowadzone z `widoki.pdf`. Ten plik prowadzi statusy, tamten kształty.

> **Przegląd architektoniczny 2026-08-02: `architektura-przeglad.md`.** Znalezione tam pozycje
> **nie są** w §6 — to inna klasa problemów (struktura, nie poprawność). Jedna jest pilna:
> **kontrakt błędów jest niespójny** (`ApiError` vs `ProblemDetail`), a po starcie integracji
> z frontem jego ujednolicenie staje się zmianą łamiącą.

### Co robić dalej

> **Profil dostał makiety** (`api-widoki-profil.pdf`, „FLOW WIĘCEJ", 2026-08-22) — kontrakt
> ekran po ekranie jest w **`api-widoki-profil.md`**, plan w §8 ETAP 7 tutaj.
> Flow „Typy" z `widoki.pdf` jest pokryty w całości, a dług przed produkcją zamknięty.

**Zrobione w ETAP-ie 7 (2026-08-22):** `GET /api/me/account`, zmiana nicku, zmiana adresu e-mail
kodem 6-cyfrowym (osobny `purpose` kodu + przepięcie `user_identities`), wyciszanie powiadomień
(`PUT/DELETE /api/me/notification-settings/mute`), statystyki profilu
(`GET /api/me/stats`, `GET /api/me/stats/competitions`), historia typów
(`GET /api/me/predictions`) i usunięcie konta (`DELETE /api/me/account`).

**Nie ruszaj bez decyzji usera** (pełna lista w `api-widoki-profil.md` §7): model rang (`O-1`),
lista odznak i osiągnięć (`O-3`), awatar (`O-4`), eksport danych (`O-5`).
**Rozstrzygnięte przez usera 2026-08-22:** skuteczność (`O-2`) = per zakład, VOID poza mianownikiem;
historia typów (`O-10`) = sortowana po dacie meczu; usunięcie konta (`O-6`) = front blokuje,
`UserDeletedEvent` sprząta.

Zakładki **Grupy i Ranking nadal nie mają makiet** — ich backend stoi, bo zakres dało się
wyprowadzić z reszty.

⚠️ **Po tej sesji zmienił się schemat `user_predictions`** — `docker compose down -v` przed
kolejnym startem, inaczej Flyway wywali się na checksumie.

Dwie rzeczy zostawione świadomie, **żadna nic nie blokuje**:
- **strzałki trendu** w rankingu meczu są `null` — wymagają snapshotu pozycji sprzed rozliczenia,
  a to osobna decyzja (§4.1);
- **materializacja punktów grupowych** — dziś liczone na odczyt, zgodnie z `CLAUDE.md` §5.

### Pięć rzeczy, które ugryzą Cię pierwszego dnia

1. **Migracje edytujemy W MIEJSCU.** Projekt nie jest na produkcji, więc zamiast dokładać
   `V6`, `V7`… **dopisujemy do istniejących plików**. Konsekwencja: po każdej zmianie
   schematu **`docker compose down -v`**, inaczej Flyway wywali się na checksumie.
2. **`./gradlew test` wymaga Dockera** (Testcontainers). Bez Docker Desktop padnie
   6 testów integracyjnych, reszta przejdzie. To nie jest błąd w kodzie.
3. **Zero komentarzy w kodzie** — `//`, `/* */`, Javadoc. Kod ma być samoopisowy.
   Tekst w kodzie (logi, wyjątki, nazwy testów) po angielsku, proza i te dokumenty po polsku.
   Dokumentacja API = **adnotacje springdoc**, nie Javadoc. (`CLAUDE.md` §12)
4. **Zasób listowy z API-Football → zawsze `client.getAllPages(...)`, nigdy `get(...)`.**
   `/players` paginuje co 20 — `get` zwróciłby 1/25 ligi i wyglądałoby to na komplet danych,
   nie na błąd. (`CLAUDE.md` §10)
5. **Część danych budujemy sami i mamy je dopiero od teraz:** czyste konta liczymy
   ze składów, forma z naszych `fixtures` (okno syncu −1/+7 dni). Pierwsze tygodnie będą
   niepełne i to jest oczekiwane, nie bug. Nie „naprawiaj" tego wołaniem API na odczycie.

### Czego API-Football nie da (nie szukaj, nie ma)

| Czego brakuje | Skutek |
|---|---|
| czyste konta per zawodnik | liczymy sami ze składów (§3.10) |
| reguły tie-breaku tabeli | zostają tekstem we froncie (§3.9) |
| statystyka „big chances" | wiersz „Sytuacje bramkowe" **wypada z projektu** (§7.15) |
| podział statystyk na połowy | jeden zestaw na mecz (§3.4) |
| skład „przewidywany" vs „oficjalny" | jest tylko potwierdzony (§3.3) |

### Źródła prawdy

- **`CLAUDE.md`** — architektura, konwencje, decyzje. Czytaj przed pisaniem kodu.
- **ten plik** — pozostały zakres i plan (§8).
- `widoki.pdf` — makiety Figmy, **jedna plansza** 9882×20331 pt, wyłącznie flow „Typy"
  (typowanie meczu + długoterminowe). Zakładki **Grupy i Ranking nadal nie mają widoków**.
- `api-widoki-profil.pdf` + **`api-widoki-profil.md`** — makieta „FLOW WIĘCEJ" (jedna plansza
  5307×7753 pt) i wyprowadzony z niej kontrakt zakładki **Profil** wraz z listą decyzji otwartych.
- `typowanie_opis_techniczny.md` — spec frontu; **starszy niż makiety**, przy rozbieżności
  wygrywa makieta, ale dopytaj.
- `review.md` — audyt techniczny (dług, bugi); pozycje przeniesione do §6.
- `http/auth.http`, `http/typing.http` — komplet requestów do ręcznego przeklikania.

**Legenda statusu:** ✅ zrobione · 🟡 częściowe · ❌ brak
**Legenda źródła:** `[S]` = spec tekstowy · `[W]` = makiety `widoki.pdf`
**Nakład (zgrubnie):** S = kilka godzin · M = 1–3 dni · L = >3 dni

---

## 0. Stan faktyczny (cross-reference ze spec §10)

| Ekran (spec) | Endpoint | Status | Gdzie |
|---|---|:--:|---|
| Wybór sportu | `GET /api/sports` | ✅ | `SportController` |
| Akordeon rozgrywek | `GET /api/sports/{id}/competitions` | ✅ | `SportController` |
| Liczniki | `GET /api/competitions/counts?date=&status=&groupId=` | ✅ | w `predictions`, `authenticated`; `marketCount` dochodzi w ETAP-ie 5 (§3.6) |
| Lista spotkań ligi | `GET /api/competitions/{id}/fixtures?date=&status=&groupId=` | ✅ | `CompetitionFixturesController` |
| Szczegół meczu | `GET /api/fixtures/{id}` | ✅ | `FixtureController` |
| Mój typ | `GET /api/fixtures/{id}/my-prediction` | ✅ | `PredictionController` |
| Kandydaci (strzelec/asysta) | `GET /api/fixtures/{id}/players` | ✅ | `FixtureController` |
| Zapis typu | `PUT /api/fixtures/{id}/prediction` | ✅ | `PredictionController` |
| Rozstrzygnięcie meczu | `GET /api/fixtures/{id}/prediction/result` | ✅ | `PredictionController` |
| Grupy usera | `GET /api/me/groups` | ✅ | `MeGroupsController` |
| **Forma** | `GET /api/fixtures/{id}/form` | ✅ | `FixtureFormAssembler`; H2H w tej samej odpowiedzi, bez osobnego `/h2h` |
| **Składy** | `GET /api/fixtures/{id}/lineups` | ✅ | `FixtureController`, `LineupSyncService` |
| **Statystyki** | `GET /api/fixtures/{id}/stats` + `/events` | ✅ | `FixtureController`, `FixtureStatisticsSyncService` |
| **Rynki długoterminowe** | `GET /api/competitions/{id}/season-markets` | ❌ | ETAP 5; **6 rynków** (§7.13) |
| **Zapis typu długoterminowego** | `PUT /api/season-markets/{id}/prediction` | ❌ | ETAP 5 |
| **Rozstrzygnięcie długoterminowego** | (`.../result`) | ❌ | ETAP 5, rozliczanie **auto** (§7.2) |
| **Player/team picker (search)** | `GET .../players?search=` / `teams` | ✅ | `FixtureController`, `CompetitionController` |
| Kalendarz (podświetlanie dni) | `GET .../fixtures/days?month=` | ❌ | opcjonalne |
| **[W] Rozkład popularności typów (%)** | `GET /api/fixtures/{id}/predictions/distribution` | ❌ | ETAP 4 krok 4.1 |
| **[W] Ranking meczu (znajomi + trend)** | `GET /api/fixtures/{id}/ranking` | ❌ | ETAP 4 kroki 4.3–4.4; `leaderboard` = puste `package-info` |
| **[W] Typy innego usera („Widok wszystkich typów")** | `GET /api/fixtures/{id}/predictions/{userId}` | ❌ | ETAP 4 krok 4.5 — **wrażliwy** |
| **[W] Tabela rozgrywek (standings + strefy)** | `GET /api/competitions/{id}/standings` | ✅ | `CompetitionController`, `StandingSyncService` |
| **[W] Statystyki rozgrywek (top 5 ×4)** | `GET /api/competitions/{id}/leaders` | ✅ | `CompetitionController`; czyste konta liczone z naszych składów (§3.10) |
| **[W] Podział „grupowe / reszta turniejów"** | `GET /api/me/groups` → `leagueApiIds` | ✅ | `GroupsApiImpl.userGroups` |
| **[W] Kod drużyny (FCB/REA) na karcie** | `code` w `TeamInfo`/`TeamCard` | ✅ | `FootballApiImpl`, `PredictionQueryService` |
| **[W] Sezon („Sezon 26/27") na karcie rozgrywek** | `seasonYear`/`seasonLabel` | ✅ | `FootballApiImpl.competitions` |

**Wniosek (2026-07-28):** rdzeń meczowy, **cały ekran meczu** (Typowanie / Statystyki /
Forma / Składy), **tabela i statystyki rozgrywek** oraz **picker** są gotowe. Makiety
niczego z reguł scoringu (`CLAUDE.md` §5) nie podważyły. Zostały dokładnie **dwie funkcje**:
**warstwa społeczna** (§3.8 — rozkład %, ranking meczu, typy znajomego) i **rynki
długoterminowe** (§3.1). Poza „Typowaniem" czekają: powiadomienia (§4.2), CRUD grup (§4.3)
i dług z §6.

---

## 1. Blokery — ✅ BRAK, wszystkie zdjęte (zostawione jako historia)

- [x] **B1. ~~Realm Keycloak~~ — NIEAKTUALNE.** Keycloak usunięty (2026-07-18), auth passwordless
  (Apple/Google + **kod e-mail 6-cyfrowy**, NIE magic link; self-issued tokeny) — patrz
  `auth-plan.md` + `CLAUDE.md` §7a. Dawny bloker
  „Account is not fully set up" zniknął wraz z Keycloakiem.
- [x] **B2. Minimalne bezpieczeństwo przed ekspozycją publiczną — ZROBIONE** (commity
  `b10ac64` CORS, `72aed6c` rate-limit). `AuthRateLimitFilter` (Redis, fixed window per IP,
  `app.auth.rate-limit.requests/window`) + `SecurityConfig.corsConfigurationSource`
  (whitelist z `CORS_ALLOWED_ORIGINS`). **Nie jest już blokerem.**
  Zostaje z tego wątku: ujednolicenie komunikatu konfliktu (anty-enumeracja, K1 w §6).

---

## 2. Domknięcie rdzenia meczowego — Faza 7 · ✅ ZAMKNIĘTA (historia)

- [x] **F7.1. ~~`http/typing.http`~~ ZROBIONE** — komplet requestów E2E (auth: `/api/auth/social` lub
  `/email/start`+`/email/verify` → list → save prediction → my-prediction → (rozliczenie) →
  prediction/result). Osobno `http/auth.http` dla auth. (S)
- [x] **F7.2. ~~Aktualizacja `CLAUDE.md`~~ ZROBIONE dla fazy 7** (§7, §7a, §10, §10b faza 7). Zasada zostaje: aktualizować po każdej domkniętej pozycji. (S)
- [x] **F7.3. ~~`GET /api/fixtures/{id}/events`~~ ZROBIONE** — **quick win**: eventy meczu są **już
  synchronizowane** do `fixture_events`, wystarczy je wystawić (gole/kartki/zmiany z
  minutą). Zasila timeline w „Statystyki" i częściowo „Formę". (S)

---

## 3. Pozostały zakres funkcjonalny strony „Typowanie"

### 3.1. Rynki długoterminowe (typowanie sezonowe) — ❌ cała pionowa · **L**
Spec §7, model §9 (`SeasonMarket`/`SeasonPrediction`/`SeasonMarketResult`), punktacja **5 pkt**.

**Co już sprzyja (forward-compat — NIE budować od zera):**
- `user_predictions` ma `scope='SEASON'`, `season_api_id`, partial-unique
  `uq_user_predictions_season (user_id, season_api_id, type)` i CHECK-i scope/typ (`V4`).
- `PredictionScope.SEASON` istnieje; `point_rulesets.season_market_points = 5` (seed).

**Do zrobienia:**
- [ ] Encja + tabela `season_markets` (`season_api_id`, `type`, `deadline`,
  `status open|closed|resolved`). **Bez `resolution_method`** — DECYZJA §7.2: wszystkie 6
  rozstrzygamy `auto`, wariantu ręcznego nie ma. Kandydaci **nie potrzebują własnej tabeli**:
  drużyny bierzemy z `GET /api/competitions/{id}/teams`, graczy z `/players` (§3.5, gotowe).
  Schemat **dopisujemy do `V4__game.sql` w miejscu**, nie nową wersją. (M)
- [ ] **Nowy enum `SeasonMarketType` + osobna kolumna** (DECYZJA §7.1, 2026-07-28) —
  `BetType` zostaje meczowy. **6 wartości** (DECYZJA §7.13): `COMPETITION_WINNER`,
  `WORST_RELEGATED`, `TOP_SCORER`, `TOP_ASSISTS`, `MOST_CLEAN_SHEETS_GK`,
  `MOST_CLEAN_SHEETS_DEF`. CHECK: scope=MATCH ⇒ `bet_type` NOT NULL i `market_type` NULL,
  scope=SEASON odwrotnie. (M)
- [ ] Fabryka `UserPrediction.seasonPick(...)` (scope=SEASON) + walidacja kandydata. (S)
- [ ] `GET /api/competitions/{id}/season-markets?status=&type=` — lista rynków z kandydatami,
  deadline, statusem. (M)
- [ ] `PUT /api/season-markets/{id}/prediction` — zapis/edycja do deadline'u. (M)
- [ ] `GET /api/season-markets/{id}/prediction/result` — rozstrzygnięcie (userPick,
  actualWinner, hit, points, pointsPerGroup). (M)
- [ ] **Rozliczanie auto** (DECYZJA §7.2) — po zamknięciu sezonu: zwycięzca i spadkowicz
  ze `standings`, król strzelców/asyst i czyste konta z `player_statistics`. Reguły
  idempotencji jak w meczach (`CLAUDE.md` §5). **Uwaga:** czyste konta liczymy z naszych
  składów, więc pierwszy sezon będzie niepełny (§3.10) — do zakomunikowania w UI albo
  do pominięcia tych dwóch rynków w pierwszym sezonie. (M)
- [ ] **Reguła wygaszania typów rynku** (spec §8.2): „Spadkowicz" **nie istnieje w pucharach** —
  API musi zwracać dostępność typu per rozgrywka. Sygnał mamy: puchar nie ma `standings`,
  więc rynki oparte o tabelę są dla niego niedostępne. (S)
- [ ] `CompetitionCount.marketCount` — dorobić licznik rynków (patrz 3.6). (S)

### 3.2. Zakładka „Forma" — ✅ ZAMKNIĘTA · **L**
Spec §4. Endpoint `GET /api/fixtures/{id}/form` — **osobnego `/h2h` nie ma**, makieta
pokazuje formę i H2H na jednej zakładce.

- [x] ~~Encje + tabele `standings` + sync~~ **ZROBIONE** w ETAP 2.2 (patrz §3.9).
- [x] **`team_statistics` NIE POWSTAŁO i nie jest potrzebne** — formę liczymy z **naszych**
  `fixtures`, nie z sezonowych agregatów dostawcy. Tabeli nie ma w `V3`; `TeamStatisticsDto`
  zostaje nieużywanym DTO. Powrót do niej = osobna decyzja, nie dług.
- [x] ~~`TeamForm`~~ **ZROBIONE**: forma z ostatnich 5 (`WWDLW`, **najstarszy pierwszy**),
  gole za/przeciw, seria zwycięstw, seria bez straconego gola, lista meczów z wynikiem
  **z perspektywy danej drużyny** (`playedAtHome`, `goalsFor`/`goalsAgainst`, `outcome`).
  Filtr `?competition=` zawęża do jednej rozgrywki (zakładki z makiety).
- [x] ~~`HeadToHead`~~ **ZROBIONE**: bezpośrednie starcia + bilans `homeWins`/`draws`/`awayWins`
  liczony **z perspektywy gospodarza bieżącego meczu**.
- [x] **`/predictions` — WCHODZI** (decyzja usera 2026-07-28, wcześniej post-MVP w `CLAUDE.md` §4).
  Tabela `fixture_predictions`, `FixturePredictionSyncService` co 30 min dla meczów w oknie 24h,
  raz na mecz. 7 wierszy `comparison` z API mapuje się **1:1** na 7 wierszy „Potencjał obu
  zespołów" z makiety: `form`→Siła, `att`→Potencjał ofensywny, `def`→Potencjał defensywny,
  `poisson_distribution`→Prognoza wyniku, `h2h`→Siła w bezpośrednich starciach,
  `goals`→Bramki w bezpośrednich starciach, `total`→Faworyt meczu.
- [x] Stany: brak predykcji → `potential = null`; brak zsynchronizowanych meczów → puste listy.
  **⚠️ OGRANICZENIE: forma liczona z NASZYCH `fixtures`**, a okno syncu to −1/+7 dni, więc
  na starcie listy będą krótsze niż 5 i wypełnią się z czasem. Świadomie **nie** wołamy
  API-Football na odczycie.

### 3.3. Zakładka „Składy" — ✅ ZAMKNIĘTA · **M/L**
Spec §5. Endpoint `GET /api/fixtures/{id}/lineups`.

- [x] ~~Encja + tabela `lineups`~~ **ZROBIONE**: `fixture_lineups` (formacja + trener,
  `UNIQUE(fixture_id, team_id)`) i `fixture_lineup_players` (`starter` odróżnia XI od rezerw,
  `grid` = pozycja na boisku pod rysunek formacji), schemat w `V3` w miejscu.
  **`confirmed` NIE dorobiony** — API-Football nie odróżnia składu przewidywanego od
  oficjalnego; publikuje dopiero potwierdzony. `available_from` też nie jest kolumną,
  bo to funkcja `kickoff - 1h`, nie fakt do przechowywania.
- [x] ~~Sync z `/fixtures/lineups`~~ **ZROBIONE**: `LineupSyncService` co 5 min
  (`football.sync.lineups-interval`), okno `kickoff ± 1h`, **pomija mecze, które już mają
  skład** — bez tego każdy przebieg pytałby API o to samo.
- [ ] **Uwaga: `Lineup` ≠ `Squad`.** Istniejący `/api/fixtures/{id}/players` zwraca **kadrę**
  (squad) do pickera bonusów; „Składy" to **wyjściowa jedenastka konkretnego meczu**. To
  osobny zasób. (—)
- [x] Stany: **`available=false` + puste składy** przed czasem i gdy dostawca nic nie podał
  (reguła `Z8` — 200, nie 404). Rozróżnienia „oficjalny / przewidywany" **nie ma i nie będzie**
  bez innego dostawcy danych.

### 3.4. Zakładka „Statystyki" — ✅ ZAMKNIĘTA · **M/L**
Spec §6. Endpointy `GET /api/fixtures/{id}/stats` + `/events` (events = quick win 3.F7.3).

- [x] ~~Encja + tabela `fixture_statistics`~~ **ZROBIONE** (`UNIQUE(fixture_id, team_id)`,
  schemat w `V3` w miejscu). **Wszystkie kolumny statystyk NULLOWALNE** — brak danej to `null`,
  nie `0`, żeby front ukrył wiersz zamiast pokazać fałszywe zero.
- [x] ~~Sync statystyk~~ **ZROBIONE**: `FixtureStatisticsSyncService` co 5 min
  (`football.sync.statistics-interval`) dla meczów LIVE **i zakończonych w ostatnich 2h**
  (sweep po wyniku końcowym). Mapowanie `value` w `StatisticValues` — liczba, `"62%"`,
  `"1.87"` i `null`; wartość nieparsowalna leci do `null` zamiast wywalać sync.
- [x] `MatchStats` **ZROBIONE**: posiadanie, xG, strzały, celne, zablokowane, interwencje, rożne, faule,
  spalone, kartki, podania (home/away) — `GET /api/fixtures/{id}/stats`, publiczny,
  `available=false` przed pierwszym gwizdkiem zamiast 404.
  **Podziału na połowy (all/first/second) NIE MA** — API-Football zwraca statystyki meczu
  jako jeden zestaw, bez rozbicia na połowy. Do potwierdzenia z makietą, bo tam też widać
  tylko jeden zestaw („Podsumowanie meczu").
  **⚠️ xG:** API-Football podaje `expected_goals` **tylko dla części rozgrywek**, a mock go
  w ogóle nie emituje → w dev pole będzie zawsze `null`. Front musi umieć ukryć ten wiersz.
- [x] ~~`MatchEvents` — timeline~~ **ZROBIONE** w fazie 7 (`GET /api/fixtures/{id}/events`).
- [ ] **Zakaz zakładki „Kursy"** (spec §6 „reguła") — Hunch jest free-to-play; kursy tylko
  jako forward-compat schemy (`odd_snapshot`/`odd_multiplier` NULL), nie jako UI. (—)

### 3.5. Player-picker / team-picker (wyszukiwarka) — ✅ ZAMKNIĘTY · **M**
Spec §3.2, §7.3, §11.1 (blokuje strzelca/asystę **i** wszystkie rynki zawodnicze/drużynowe).
Blokował strzelca/asystę i wszystkie rynki zawodnicze/drużynowe.

- [x] ~~`GET /api/fixtures/{id}/players?search=`~~ **ZROBIONE** — filtr po nazwie
  (case-insensitive) w obrębie obu kadr, w warstwie web (kadra jest ograniczona z definicji).
- [x] ~~`GET /api/competitions/{id}/players?search=` i `/teams?search=`~~ **ZROBIONE** —
  gracze z `player_statistics` (sort `gole+asysty` malejąco, **limit 50**; bez `search`
  ta sama lista służy za „Proponowane" z makiety). **Uwaga modelowa:** `teams` NIE ma FK
  do ligi (drużyna gra w wielu rozgrywkach), więc skład rozgrywek wyprowadzamy z `fixtures`
  bieżącego sezonu — działa też dla pucharów, które nie mają tabeli.
- [x] Single-select, dane: foto, nazwa, pozycja, statystyka sezonowa — `PlayerCandidate`
  wspólny dla pickera meczowego i ligowego (front ma jeden komponent wiersza).

### 3.6. `CompetitionCount.marketCount` — 🟡 · **S** · czeka na ETAP 5
Spec §2.2/§9: licznik przy lidze jest **kontekstowy** — „spotkania" (Mecze) vs „rynki"
(Długoterminowe). Dziś `CompetitionDayCount` ma `matchCount` + filtry (§3.12 zamknięte).
- [ ] Dodać `marketCount` (liczba aktywnych rynków sezonowych rozgrywki). Zależy od §3.1 —
  dziś byłoby to pole na stałe `0`, więc świadomie **nie** weszło razem z filtrami.
- [ ] Etykieta jednostki **per sport** w konfiguracji (piłka=„spotkania"), nie hardkodować
  (spec §2.2 „nazewnictwo"). (S)

### 3.7. Kalendarz — podświetlanie dni ze spotkaniami — ✅ ZAMKNIĘTY 2026-08-02 · **S**
Spec §2.4. Makiety: bottom sheet „Kalendarz" z siatką miesiąca, dni bez zdarzeń wyszarzone.
**DECYZJA 2026-08-01 (`api-widoki.md` D4): zakres globalny**, nie per rozgrywka —
`GET /api/fixtures/days?month=YYYY-MM&status=&groupId=`, bo sheet otwiera się nad listą
wszystkich rozgrywek. Filtry te same co w `counts`, więc idzie z tego samego kodu
w `PredictionQueryService` (pętla „mecze → typy usera → `matches(filter, …)`", tylko po
miesiącu zamiast po dniu) → **user-scoped, `authenticated`**.

**Zrobione jako `GET /api/me/fixtures/days`** — świadomie NIE `/api/fixtures/days`, bo tamta
ścieżka to jeden segment i wpadłaby w `permitAll` na `/api/fixtures/*`, stając się publiczna
po cichu. Prefiks `/api/me` jest bezpieczny z konstrukcji, nie z pamiętania o kolejności
matcherów. Dzień liczony w `app.display-zone` (nowe `FixtureInfo.matchDay`), więc kalendarz
i lista zgadzają się co do meczów o 23:30 UTC.

### 3.8. [W] Warstwa społeczna ekranu meczu — ✅ ZAMKNIĘTA (W1–W4) · **L**
**Nie ma jej w spec tekstowym** — widać ją dopiero na makietach. Trzy niezależne
funkcje na ekranie meczu, wszystkie po zablokowaniu typów:

- [x] **W1. Rozkład popularności typów (%) — ZROBIONE 2026-08-01, szczegóły w §8 ETAP 4.** Po locku każda karta rynku pokazuje
  **3 najpopularniejsze opcje** z paskiem i procentem („3:1 — 42%"). Dowód, że to
  agregat, a nie typy usera: te same 3 opcje widać na ekranie, gdzie user **nic nie
  obstawił** („Nie obstawiono, czas minął"). → `GET /api/fixtures/{id}/predictions/distribution`
  `?groupId=` (top-N per `BetType` + `%` + `count`). **DECYZJA §7.9: liczymy globalnie**,
  ale `groupId` jest w kontrakcie od początku (dziś ignorowany), żeby późniejsze wejście
  zakresu grupowego nie łamało frontu. (M)
- [x] **W2. Marker „to się właśnie dzieje" (live) — ZROBIONE 2026-08-01 jako pole `live` w W1.** Na meczu live zielony ptaszek stoi przy
  opcji, która **aktualnie jest prawdą** (przy `1:0`, przy zawodniku z asystą, przy „Brak
  kartek"), **niezależnie od typu usera**. Backend ma już `FootballApi.resultSnapshot(...)`,
  ale `ScoringService` używa go tylko dla `FINISHED` i **nigdzie go nie wystawia**. →
  wystawić **prowizoryczny stan rynków w trakcie meczu** (osobne pole w odpowiedzi W1
  albo `GET /api/fixtures/{id}/live-outcome`). Nie wolno tego mieszać z rozliczeniem —
  scoring dalej tylko na `FINISHED` (`CLAUDE.md` §5). (S/M)
- [x] **W3. „Ranking meczu" — ZROBIONE 2026-08-01, szczegóły w §8 ETAP 4.** Lista znajomych pod kartami rynków: pozycja, **strzałka
  trendu (^1 / v2 / –3)**, avatar, nick, `4/4 Typy`, punkty + „Pokaż więcej znajomych"
  (paginacja). → `GET /api/fixtures/{id}/ranking?limit=&cursor=`. Uwaga: **trend wymaga
  poprzedniej pozycji**, więc sam Redis sorted-set nie wystarczy — potrzebny snapshot
  pozycji (np. sprzed rozliczenia meczu). To de facto pierwszy realny konsument modułu
  `leaderboard` (§4.1) — robić razem. (M/L)
- [x] **W4. „Widok wszystkich typów" — ZROBIONE 2026-08-01, szczegóły w §8 ETAP 4.** Tap na znajomym otwiera sheet z **jego 4 typami
  i punktami per zakład** („3:1 — 3 pt", „R. Lewandowski — 1 pt"). Dziś każdy odczyt
  predykcji jest twardo `currentUserPort.currentUserId()`. →
  `GET /api/fixtures/{id}/predictions/{userId}` + **twarda reguła widoczności**:
  tylko po locku (§7.12) i tylko dla współczłonka grupy (§7.10). Bez tego to wyciek typów
  przed meczem. **Test bezpieczeństwa obowiązkowy.** (M)

> **DECYZJA §7.10 (2026-07-28):** „znajomi" = **członkowie moich grup**, encji `friendship`
> nie budujemy. Przy kilku grupach ranking idzie z **sumy wszystkich moich grup, bez duplikatów**.
> **DECYZJA §7.12:** cudze typy widoczne **po locku** (od gwizdka), nie dopiero po rozliczeniu.

### 3.9. [W] Zakładka „Tabela" rozgrywek — ✅ ZAMKNIĘTA · **M**
Makieta: pełna tabela ligowa (`M / Z / R / P / Pkt`), **kolorowe strefy** (Liga Mistrzów /
Liga Europy / Liga Konferencji / spadek) i legenda tie-breaków (H2H → różnica goli → gole
strzelone). W spec tekstowym standings pojawiały się tylko jako **dane pod „Formę"** — tu
są osobnym ekranem z własnym kontraktem.

- [x] ~~Encja + tabela `standings` + sync~~ **ZROBIONE**: `standings` w `V3` w miejscu
  (`UNIQUE(season_id, team_id)` — `CLAUDE.md` §6), `StandingApiClient` przez `getAllPages`,
  `StandingSyncWriter`, `StandingSyncService` (`football.sync.standings-interval`, default `PT30M`).
- [x] ~~`GET /api/competitions/{id}/standings`~~ **ZROBIONE** (publiczny, bieżący sezon,
  sort po grupie i pozycji; brak tabeli = **200 z pustą listą**, nie 404). Bez parametru
  `season` — front pyta o bieżący sezon, historyczne dopiszemy, gdy będzie potrzebne.
  **Tie-breaki NIE wchodzą jako dane: API-Football ich nie zwraca.** Zostają tekstem
  we froncie albo wymagają własnej tabelki reguł per rozgrywka — do decyzji, gdy ktoś
  tego zażąda.

### 3.10. [W] Zakładka „Statystyki" rozgrywek — ✅ ZAMKNIĘTA · **M**
Makieta: cztery listy **top 5** — najlepsi strzelcy, najlepsi asystenci, **czyste konta
w bramce**, **czyste konta w obronie**. Te same dane są potrzebne jako kandydaci do rynków
sezonowych (§3.1) i do pickera (§3.5) — **robić raz**.

- [x] ~~Encja + tabela `player_statistics`~~ **ZROBIONE** (`UNIQUE(season_id, team_id, player_id)`,
  dopisane do `V3` w miejscu) + `PlayerStatisticsApiClient` (`/players`, przez `getAllPages` —
  20 pozycji na stronę, więc bez D8 zaciągałoby 1/25 ligi) + `PlayerStatisticsSyncWriter`
  (upsert po `(season, team, player)`; zawodnik nieznany squad-syncowi jest **dociągany**,
  żeby król strzelców po transferze nie zniknął) + `PlayerStatisticsSyncService`
  (**cron dzienny** `football.sync.player-statistics-cron` default `0 30 4 * * *`, tuż po
  `ReferenceSyncService`). **Cron, nie fixed-delay, z powodu limitu API**: ~25 requestów
  na ligę na przebieg (2 ligi = 50), a darmowy plan API-Football to 100/dzień.
- [x] **`GET /api/competitions/{id}/leaders`** — **ZROBIONE, wszystkie 4 listy** po 5 pozycji:
  strzelcy, asystenci, czyste konta bramkarzy, czyste konta obrońców.

**Czyste konta — liczymy je SAMI, bo API-Football ich nie ma.** Statystyki zawodnika zwracają
`goals: {total, conceded, assists, saves}` i `cards`, bez pola clean sheets (w mocku `clean_sheet`
jest wyłącznie na `/teams/statistics`, czyli per drużyna). Z `fixture_events` też się nie da —
eventy nie mówią, kto był na boisku.
- [x] **ZROBIONE**: kolumna `player_statistics.clean_sheets` + agregat
  `FixtureLineupRepository.countCleanSheets` (skład **wyjściowy** × mecz `FINISHED`, w którym
  drużyna zawodnika nie straciła gola), przeliczany w `PlayerStatisticsSyncWriter
  .recalculateCleanSheets` po każdym syncu statystyk. Listy filtrowane po
  `position = Goalkeeper|Defender`.
- **Przyjęta definicja: liczy się START w wyjściowej jedenastce.** Rezerwowy, który wszedł
  z ławki, nie dostaje czystego konta — API-Football nie mówi w składach, kto realnie wszedł.
- **⚠️ OGRANICZENIE: składy zbieramy dopiero od 2026-07-28.** Czyste konta obejmują tylko
  mecze zsynchronizowane od tego momentu; historii nie odtworzymy (jeden request na mecz).
- [x] **Odblokowane 2 z 6 rynków długoterminowych** (§3.1: „Najwięcej czystych kont w bramce"
  i „…w defensywie") — dane są, zostaje sam rynek.

### 3.11. [W] Kontekst grup w katalogu rozgrywek — ✅ ZAMKNIĘTY · **S**
Lista rozgrywek jest **podzielona na dwie sekcje**: „Turnieje przypisane do grup" i „Reszta
turniejów". Front nie ma dziś z czego tego zbudować: `/api/sports/{id}/competitions` jest
**publiczny i bezosobowy** (`SecurityConfig:37`), a `GroupInfo` to tylko `(id, name)` —
**nie zwraca lig grupy**.

- [x] ~~Rozszerzyć `GroupInfo` o `leagueApiIds`~~ **ZROBIONE** (dane są w `group_leagues`, `GroupsApi` już
  je czyta w `groupsForUserAndLeague`) **albo** dodać `GET /api/me/competitions`
  z flagą `inMyGroups`. **Rekomendacja: to pierwsze** — jeden request więcej niż dziś,
  zero nowej ścieżki, katalog zostaje publiczny i cache'owalny. (S)

### 3.12. [W] Filtry a liczniki akordeonu — ✅ ZAMKNIĘTA · **S**
Filtr (status + grupa) jest na makiecie **globalny dla całej listy**, więc licznik
„4 mecze" przy rozgrywce musi go respektować.

- [x] **ZROBIONE 2026-08-01.** `counts` przyjmuje `status` i `groupId` i jest `authenticated`.
  Endpoint **przeniósł się z `football` do `predictions`** (`CompetitionCountsController`
  + `PredictionQueryService.competitionCounts`) — `football` zależy tylko od `shared`, więc
  z definicji nie odfiltruje niczego po typach usera ani grupach. `CompetitionDayCount`
  przeniesiony do `com.typer.predictions.internal`, `FootballApi.fixtureCounts` zastąpiony
  przez `fixtures(LocalDate)`. `SecurityRulesTest` asertuje 401, doszedł
  `CompetitionCountsQueryTest` (6 przypadków). Rozgrywka bez pasującego meczu **wypada
  z odpowiedzi** — pytanie „wyszarzyć czy ukryć" (§11.8) zostaje otwarte po stronie frontu.

---

## 4. Moduły wspierające (spoza „Typowania"; moduły opisane w `CLAUDE.md` §2)

### 4.1. Leaderboardy na Redis — 🟡 rdzeń zamknięty · **L**
- [x] **Listener + magazyn — ZROBIONE 2026-08-01.** `PointsListener` konsumuje
  `UserPointsRecalculatedEvent`, `LeaderboardStore` trzyma **jeden** sorted set
  `leaderboard:global`. Zapis idzie **skryptem Lua**, który porównuje znacznik czasu i pisze
  atomowo — listener znosi duplikaty i zmianę kolejności (§2a.4).
- [x] **Endpoint — ZROBIONE.** `GET /api/leaderboard?scope=&groupId=&limit=&cursor=`, jeden endpoint
  na trzy warianty (globalny, „znajomi" = suma moich grup wg §7.10, jedna grupa). **Bez osobnych setów per grupa**: ranking grupy powstaje z listy członków
  (`GroupsApi.groupMembers`) + `ZSCORE` po globalnym secie. Dzięki temu **zmiana składu grupy
  nie wymaga żadnej inwalidacji** — członkostwo czytamy na bieżąco.
- [ ] **Strzałki trendu w `4.4`** — wciąż `null`. Wymagają snapshotu pozycji sprzed rozliczenia
  meczu; sam sorted set tego nie da, bo trzyma tylko stan bieżący. Osobna decyzja: gdzie
  zapisywać snapshot i czy trend liczyć wobec pozycji globalnej, czy grupowej. (M)
- [ ] Materializacja punktów grupowych (dziś liczone na odczyt — `CLAUDE.md` §5). (M)

### 4.2. Powiadomienia — 🟡 tor gotowy, brakuje klucza FCM · **L**
- [x] **Rejestr device-tokenów** — `device_tokens` (`V6`), `PUT/DELETE /api/me/devices`.
  Rejestracja idempotentna; wyrejestrowanie **cudzego** tokenu jest ignorowane, żeby jeden
  gracz nie wyciszył telefonu drugiemu.
- [x] **Dwa powiadomienia** (zakres ustalony przez usera 2026-08-02): **gol w meczu, który
  obstawiłeś** i **rozliczenie Twojego typu**. Gol = zmiana wyniku (`FixtureScoreChangedEvent`),
  bo w trakcie meczu nie mamy nazwisk strzelców bez dodatkowych zapytań z limitu 100/dzień.
- [x] **Treść to klucze lokalizacyjne**, nie proza — `titleKey`/`bodyKey`/`bodyArgs`
  (FCM `*_loc_key`). Backend nie wysyła polskiego tekstu (§12), aplikacja renderuje ze swoich
  stringów.
- [x] **Tor sprawdzony na żywej aplikacji 2026-08-02**: zdarzenie → odbiorcy → urządzenie →
  sender, z kluczami lokalizacyjnymi. Zaobserwowano powiadomienie o rozliczeniu; gałąź „gol"
  pokrywają testy jednostkowe (mock strzela nieregularnie, nie dało się jej wywołać w oknie).
- [x] **Implementacja FCM — ZROBIONA 2026-08-02.** `FcmPushSender` + `FcmConfig`
  (`firebase-admin`), wybór sendera po konfiguracji, nie po kolejności beanów.
  **Zweryfikowane na żywej aplikacji**: Firebase inicjalizuje się kluczem projektu
  `typer-app-1e2a6`, a wysyłka na celowo błędny token wraca z **400**, nie 401/403 — czyli
  uwierzytelnienie przechodzi, a odrzucany jest sam token.
  ⚠️ **Czego NIE zweryfikowano**: faktycznego dostarczenia na urządzenie i kasowania tokenów
  po `UNREGISTERED` — jedno i drugie wymaga prawdziwego telefonu (FCM nie ma trybu testowego).
- [x] **Maskowanie PII/tokenów w logach — ZROBIONE 2026-08-22.** `shared/LogMasking` maskuje
  e-maile, JWT-y, nagłówki `Bearer` i długie sekrety, a **zostawia UUID-y i `apiId`**, bez których
  logi przestają się nadawać do debugowania. Wpięte w `GlobalExceptionHandler`
  i `AuthExceptionHandler`, bo to jedyne dwa miejsca logujące wyjątki — i jednocześnie te, przez
  które wyciekał adres e-mail w komunikacie unique violation z Postgresa. Do tego
  `com.typer` schodzi z `DEBUG` na `${LOG_LEVEL_APP:INFO}`.
- [x] **Preferencje per user — ZROBIONE 2026-08-02** (decyzja usera). `GET/PUT
  /api/me/notification-settings` z dwoma przełącznikami: gole i wyniki. Filtrowanie siedzi
  w `notifications` (to on zna preferencje), a `predictions` tylko deklaruje `PushCategory`.
  Domyślnie wszystko włączone; wyłączenie obu wycisza push, ale **nie kasuje urządzenia**.

### 4.3. Grupy — tworzenie / dołączanie — ✅ ZAMKNIĘTE 2026-08-02 · **M**
- [x] Pełny cykl życia: `POST /api/groups`, `GET /api/groups/{id}`, `PUT /api/groups/{id}`
  (nazwa + ligi), `POST /api/groups/{id}/members` (dołączenie), `DELETE .../members/me`
  (wyjście), `PUT /api/groups/{id}/owner` (przekazanie), `DELETE /api/groups/{id}`.
  **Właściciel = `MemberRole.OWNER`** + partial unique `uq_group_members_owner`; właściciel
  **nie może wyjść**, musi przekazać albo rozwiązać (decyzje w `CLAUDE.md` §11).
  **Id grupy jest zaproszeniem** — nieodgadywalny UUID, a szczegóły widzą wyłącznie członkowie,
  więc samo id nic nie zdradza. Jeśli kiedyś ma być krótki kod do wpisania, to osobna decyzja
  produktowa i osobna kolumna.
  `groups` zależy odtąd od `users` — **wyłącznie prezentacyjnie** (nick i avatar członka),
  ten sam wąski `UsersApi` co w `predictions`.
- [ ] Wybór rulesetu grupy — **świadomie pominięty**: `point_rulesets` ma dziś jeden wiersz
  (`Default`) i nie ma CRUD-u rulesetów, więc endpoint nie miałby z czego wybierać. (S)

---

## 5. Bugi/uwagi frontowe dotykające backendu (spec §11)

- [ ] **§11.4 — „nie wytypowano + rozstrzygnięty" na liście.** Zweryfikować, że filtr
  `RESOLVED` w `PredictionQueryService.competitionFixtures` zwraca mecze zakończone,
  których user **nigdy nie otworzył** (dziś `matches(RESOLVED)` = `over`, `summary=null` →
  wygląda OK, ale **brak testu** tego przypadku). (S)
- [ ] **§11.6 — filtr „Grupa".** Backend dostarcza `GET /api/me/groups` ✅; to bug frontu
  (pokazuje statusy zamiast grup). Potwierdzić kontrakt i zamknąć. (S)
- [ ] **§11.7 — nazewnictwo licznika** per sport (patrz 3.6). (S)
- [ ] **§11.8 (decyzja) — liga z 0 zdarzeń w danym dniu: wyszarzyć czy ukryć?**
  Backend zwraca dziś **brak wiersza** (nie `matchCount: 0`), więc front może zrobić jedno
  i drugie: pominięcie = ukrycie, wyszarzenie = zestawienie `counts` z pełną listą z `K1`.
  Nic nie blokuje; gdy padnie na „wyszarzyć", rozważyć zwracanie zer wprost, żeby front nie
  robił różnicy zbiorów. (decyzja)
- [ ] **§11.5 — bug etykiet nagłówków** (asysta/kartki dublują „Kto strzeli gola") — front,
  ale potwierdzić, że API zwraca poprawne `type` per bet. (S)

---

## 5b. [W] Zmiany w **istniejących** kontraktach (rozjazd z makietami)

To nie są braki, tylko rozjazdy — kod jest, ale nie wystarcza pod widok. Wszystkie tanie,
warto zrobić **zanim front zacznie kodować przeciw temu API**.

- [x] **Z1. ~~Wynik meczu jest obowiązkowy przy każdym zapisie~~ ZROBIONE** (decyzja: zakłady niezależne). Oryginalnie:
  `SavePredictionRequest` ma `@NotNull @PositiveOrZero Integer homeGoals/awayGoals`,
  a `PredictionCommandService.savePrediction` robi **full-replace** (zawsze upsertuje
  EXACT_SCORE). Makiety traktują 4 zakłady jako **niezależne**: licznik idzie `0/4 → 4/4`,
  a w rankingu meczu widać innych graczy z `3/4 Typy` i `2/4 Typy`. **Nie da się dziś
  zapisać samego strzelca.** → poluzować `homeGoals/awayGoals` do opcjonalnych
  (oba naraz albo żadne) + pozwolić skasować sam wynik. Uwaga: `PredictionSummary.of`
  liczy `betsPlaced` od `1 +` (zakłada, że wynik zawsze jest) — do przepisania.
  **Blokuje kontrakt zapisu, im później tym drożej.** (S/M — patrz decyzja §7.11)
- [x] **Z2. ~~`BetResult.hit`~~ ZROBIONE.** `hit` zastąpiony przez `outcome` + `result`. Oryginalnie: to `boolean`** — nie odróżnia `LOST` od `VOID`. Makiety mają
  osobny, pełnoprawny ekran meczu odwołanego („R. Lewandowski – **Odwołany**”, nagłówek
  „4/4 – Nietrafione”, wynik `-:-`). → wystawić `outcome` (`PredictionOutcome`) i/lub
  `result` (`PredictionResult`) zamiast/obok `hit`.
  Pliki: `PredictionResultView.BetResult`, `PredictionQueryService.toBetResult`. (S)
- [x] **Z3. ~~`predicted` dla SCORER/ASSIST~~ ZROBIONE.** Oryginalnie: zwraca `String.valueOf(playerApiId)`**
  (`PredictionQueryService.predictedLabel`), a makieta pokazuje „R. Lewandowski”. Po meczu
  front nie ma pewnego źródła nazwy (kadra się zmienia, `/players` to dane bieżące).
  → zwracać `{ id, name }`. Nazwy są w `players` **i** w `fixture_events.player_name`. (S)
- [x] **Z4. ~~`GET .../prediction/result` przy meczu odwołanym~~ ZROBIONE** (test `predictionResult_cancelledFixture_reportsVoidWithoutPoints`). Oryginalnie: Rzuca 404 dopóki
  `result == PENDING`; dla `VOID` przechodzi, ale `hit=false` czyta się jak „nie trafił”
  zamiast „mecz odwołany”. Domknąć razem z Z2 + **dodać test** ścieżki CANCELLED. (S)
- [ ] **Z5. `MATCH_BET_TOTAL = 4` zahardkodowane w dwóch miejscach**
  (`PredictionSummary`, `PredictionQueryService`). Przy rynkach sezonowych makieta
  pokazuje **6 rynków**, więc „total” przestanie być stałą. → sparametryzować przy §3.1. (S)
- [x] **Z6. ~~Kod drużyny~~ ZROBIONE.** Oryginalnie: (`FCB`, `REA`) nie jest wystawiony.** Jest na **każdej** karcie meczu
  w makiecie; `teams.code` **jest już w bazie** (`Team.java:29`, mapowany w `TeamMapper`),
  ale `TeamInfo` i `CompetitionFixture.TeamCard` go nie zwracają. Jednolinijkowiec. (S)
- [x] **Z7. ~~Brak sezonu w `CompetitionInfo`~~ ZROBIONE.** Oryginalnie: Karta rozgrywek pokazuje „Hiszpania ·
  **Sezon 26/27**”. `FootballApiImpl.competitions()` mapuje samą `League`; sezony są
  w `seasons` (`current = true`). → dołożyć `seasonYear`/`seasonLabel`. (S)
- [x] **Z9. ~~Pola podtytułów i chipsów wymagane przez makiety~~ ZROBIONE 2026-08-01**
  (luki `G1`–`G3`, `G7`, `G8` z `api-widoki.md` §9): `seasonCleanSheets` w
  `FixtureLineups.LineupPlayer` i `PlayerCandidate` (wiersz „12 cz. konta"), nowy DTO
  `TeamCandidate` z `seasonRank` (`TeamInfo` **celowo** zostaje chudy — siedzi w składach,
  tabeli i na każdej karcie meczu, gdzie pozycja byłaby stale `null`), `seasonLabel`
  w pickerach (zamyka pytanie „25/26 czy 26/27"), `availableCompetitions` w `FixtureForm`
  — chipsy liczone **zawsze bez filtra**, inaczej kliknięcie chipsa zwijało listę do jednego
  i nie dało się wrócić. (S)
- [ ] **Z8. Empty-state jako kontrakt, nie 404.** Makiety mają wprost: „Statystyki pojawią
  się, gdy mecz zostanie rozpoczęty" i „Składy będą dostępne na godzinę przed rozpoczęciem
  meczu". → endpointy §3.3/§3.4 mają zwracać **200 z pustą treścią + `availableFrom`**,
  nie 404. Ustalić to **przed** implementacją tych pionowych. (—)

---

## 6. Dług techniczny i bezpieczeństwo (z `review.md` — PRZED produkcją)

Pełny opis i lokalizacje w `review.md`. Priorytet do domknięcia niezależnie od funkcji:

- [x] **K1** — rate-limit `/api/auth/**` **ZROBIONY** (`AuthRateLimitFilter`, Redis, commit
  `72aed6c`). **Komunikat konfliktu ujednolicony 2026-08-02**: „Email is already associated with
  an account" potwierdzało istnienie konta dla podanego adresu — teraz neutralne „Sign in with
  the method you used to create this account", które nie mówi, czy konto istnieje.
- [x] **K3** — ~~konfiguracja CORS~~ **ZROBIONA** (`SecurityConfig.corsConfigurationSource`,
  whitelist z `CORS_ALLOWED_ORIGINS`, commit `b10ac64`).
- [x] **K2** — ~~wyścig lost-update na `User.points`~~ **ZROBIONE 2026-08-01.** Listener czytał
  encję, sprawdzał znacznik w Javie i zapisywał — dwa równoległe zdarzenia mogły się nadpisać
  mimo wartownika. Teraz to **jedna instrukcja**: `applyPointsIfNewer` robi
  `UPDATE ... WHERE points_calculated_at IS NULL OR points_calculated_at < :calculatedAt`.
  `leaderboard` ma odpowiednik na Redisie (skrypt Lua). Test odpala 5 równoległych zapisów
  i sprawdza, że najświeższy total przeżywa.
- [x] **D1** — ~~timeouty na `keycloakRestClient`~~ NIEAKTUALNE (Keycloak usunięty). Następca
  **ZROBIONY**: `JwksIdentityVerifier` buduje `NimbusJwtDecoder` na `RestTemplate`
  z `JdkClientHttpRequestFactory` (connect 3s / read 5s) — wcześniej pobranie JWKS Google/Apple
  szło na domyślnych ustawieniach i mogło zawiesić request logowania. **ZOSTAJE: timeout SMTP.**
- [x] **D8** — ~~paginacja API-Football~~ **ZROBIONE**: `ApiFootballClient.getAllPages(path, query, type)`
  chodzi po stronach do `paging.total`, z limitem `apifootball.max-pages` (default 20,
  `API_FOOTBALL_MAX_PAGES`) i WARN-em, gdy limit uciął dane. Przepięte: `/fixtures`
  (okno + `ids`) i `/teams`. Poza pętlą zostają zapytania z natury jednowynikowe
  (`/leagues?id=`, `/players/squads?team=`, `/fixtures/events?fixture=`, `/status`).
  Testy: `ApiFootballClientTest` (3 strony, 1 strona, ucięcie na `max-pages`, brak bloku
  `paging`, 429, 5xx, `errors` w ciele).
- [x] **D4** — ~~refresh token w body vs `HttpOnly` cookie~~ **ZROBIONE 2026-08-02: oba, wybór
  po stronie klienta.** Nagłówek `X-Auth-Transport: cookie` → ciastko `HttpOnly`/`Secure`/
  `SameSite=Strict` na `/api/auth` i **`refreshToken` znika z body**; brak nagłówka → body,
  jak dotąd. Mobile zostaje przy body, bo Keychain/Keystore jest tam bezpieczny i cookies
  w RN to udręka. Kontrakt **wstecznie zgodny** — istniejący klient nic nie zauważy.
- [x] **D2** — ~~nieznany kod statusu cicho → `UPCOMING` + regresja statusu~~ **ZROBIONE 2026-08-02.**
  `FixtureStatus.parse` zwraca `Optional` i nie udaje już, że zna każdy kod; `fromShort`
  z fallbackiem został dla miejsc, które tylko routują. Guard siedzi w `FixtureMapper.update`,
  bo to jedyne miejsce znające **i nowy status, i dotychczasowy**. Odrzuca **całą porcję**,
  nie sam status: przy samym guardzie na statusie mecz FINISHED dostałby wyzerowane gole
  z pustego payloadu, co zmieniłoby `result_signature` i **wystrzeliło fałszywy
  `FixtureResultCorrectedEvent`** — czyli przeliczenie punktów bez powodu.
  Przepuszczamy `FINISHED → CANCELLED` (walkower/anulowanie) i korektę wyniku (VAR),
  blokujemy powrót do `UPCOMING`/`LIVE`/`POSTPONED` po ogłoszeniu. Przed ogłoszeniem
  przekładanie meczu działa normalnie.
- [x] **T9** — ~~`@Version` na `Fixture`~~ **ZROBIONE**: kolumna `version BIGINT NOT NULL
  DEFAULT 0` w `V3__football.sql` (`fixtures`, linia 55) + `@Version` w encji. *Powstała
  pierwotnie jako `V6__fixtures_optimistic_lock.sql`, scalona do `V3` przy przejściu na
  migracje edytowane w miejscu — pliku `V6` NIE MA, nie szukaj go.* `LiveFixtureSyncService`
  i `FixtureWindowSyncService` łapią `OptimisticLockingFailureException` **per mecz**
  (WARN + skip, następny przebieg naprawia) — bez tego jeden konflikt zabijał całą partię.
  Test: `LiveFixtureSyncServiceTest`.
- [x] **T15** — ~~bezpieczny catch-all~~ **ZROBIONE 2026-08-02.** `config/GlobalExceptionHandler`
  (rozszerza `ResponseEntityExceptionHandler`) łapie wszystko, czego nie obsłużył żaden moduł:
  loguje z metodą i ścieżką, a na zewnątrz oddaje 500 z „Something went wrong".
  Do tego `server.error.include-{message,stacktrace,exception,binding-errors}` na `never`.
  ⚠️ **Wymagało jawnej kolejności advice'ów**: `@ControllerAdvice` bez `@Order` dostaje
  `LOWEST_PRECEDENCE`, czyli tyle samo co catch-all — remis rozstrzygał się przypadkiem
  i globalny handler przechwytywał modułowe 404. Handlery modułowe mają teraz
  `@Order(HIGHEST_PRECEDENCE)`.
- [x] **T3/T5** — ~~utwardzić actuator/swagger~~ **ZROBIONE 2026-08-02, dwie warstwy.**
  Proxy zwraca 404 na `/actuator/*`, `/swagger-ui/*` i `/v3/api-docs*`, a `app` nie jest
  osiągalny inaczej niż przez proxy (porty na `127.0.0.1`). Druga warstwa:
  `SPRINGDOC_API_DOCS_ENABLED`/`SPRINGDOC_SWAGGER_UI_ENABLED` (domyślnie `true` dla dev,
  na prodzie ustaw `false` — jest w `.env.example`).
- 🟡 **Testy** — luki z `review.md`. **Domknięte:** `ApiFootballClient` (429/5xx/`errors`
  w ciele/paginacja) → `ApiFootballClientTest`; `LiveFixtureSyncService` → `LiveFixtureSyncServiceTest`.
  **Domknięte 2026-08-02:** wyścig scoringu (K2 → `PointsWatermarkIntegrationTest`), regresja
  statusu (`FixtureStatusGuardTest`), web-auth (`RefreshTransportTest` + `AuthControllerTest`),
  **łańcuch zdarzeń punktowych** (`PointsEventChainIntegrationTest` — jedna publikacja karmi
  `users` i `leaderboard`, a powtórne rozliczenie zbiega się zamiast dubl.
  **Domknięte 2026-08-02:** `FixtureWindowSyncService` (okno, limit zapytań, ogłaszanie wyniku
  raz, przemiatanie korekt) i `ReferenceSyncService` (wybór sezonu, składy, odporność na błędy).
  **Luk testowych z `review.md` nie ma już żadnych.**

---

## 7. Otwarte decyzje (dopytać przed implementacją)

Z `CLAUDE.md` §11 + spec §11 + wynikające z tej analizy:

1. ~~**Typy rynków sezonowych**~~ — **ROZSTRZYGNIĘTE 2026-07-28: nowy enum `SeasonMarketType`**
   w osobnej kolumnie. `BetType` zostaje mały i meczowy, `RulesetPoints.pointsFor(BetType, …)`
   nie musi obsługiwać wartości niemożliwych w meczu. Wymaga CHECK-a: scope=MATCH ⇒ `bet_type`
   NOT NULL i `market_type` NULL, scope=SEASON odwrotnie.
2. ~~**`resolutionMethod` rynków**~~ — **ROZSTRZYGNIĘTE 2026-07-28: `auto` dla wszystkich 6.**
   `standings` daje zwycięzcę i spadkowicza, `player_statistics` gole/asysty/czyste konta.
   Rozliczenie po zamknięciu sezonu. Kolumna `resolution_method` **niepotrzebna** — nie ma
   wariantu `manual`, a endpointów admina i tak nie mamy (chronione = tylko *authenticated*).
3. **Rynki rozstrzygnięte** — pokazywać zdobyte punkty + faktycznego zwycięzcę jak w meczach?
   (spec §7.2 „do potwierdzenia").
4. **`Achievement.rewardPoints`** → `points` (ranking) czy `currency`? (`CLAUDE.md` §11).
5. **Właściciel grupy** — `Group.ownerId` czy `MemberRole.OWNER`? Ustalić jedno źródło prawdy
   (dziś oba). (`CLAUDE.md` §11).
6. **Shared-prediction** — typ wspólny dla wszystkich grup (przyjęte) czy niezależny per grupa?
   (wraca `groupId` na `UserPrediction` + temat farmingu). (`CLAUDE.md` §11).
7. 🟡 **Liga z 0 zdarzeń** — wyszarzyć czy ukryć (spec §11.8). Nadal otwarte, ale po decyzji
   §7.14 licznik i tak jest user-scoped, więc front dostanie prawdziwe zero i sam zdecyduje.
8. **Zakres „Grupy"** — czy CRUD grup wchodzi teraz, czy to osobny dokument/etap (§4.3).

**Nowe, z makiet (`widoki.pdf`):**

9. ~~**Zakres rozkładu popularności (W1)**~~ — **ROZSTRZYGNIĘTE 2026-07-28: globalnie teraz,
   grupowo później.** Liczymy po całej bazie, ale **kontrakt od razu przyjmuje opcjonalny
   `groupId`** (dziś ignorowany), żeby późniejsze dołożenie zakresu grupowego nie łamało frontu.
10. ~~**Kto to „znajomi" (W3/W4)**~~ — **ROZSTRZYGNIĘTE 2026-07-28: członkowie moich grup.**
    Encji `friendship` NIE budujemy. Przy kilku grupach: ranking z **sumy wszystkich moich
    grup, bez duplikatów**.
11. ~~**Czy 4 zakłady meczowe są niezależne (Z1)**~~ — **ROZSTRZYGNIĘTE 2026-07-28: TAK.**
    „Tylko strzelec, bez wyniku" jest dozwolony. Reguły kontraktu: `homeGoals`/`awayGoals`
    opcjonalne, ale **oba naraz albo żadne** (400); **co najmniej jeden z 4 zakładów
    wymagany** (400) — pusty `{}` NIE kasuje typu, żeby zgubione ciało requestu nie
    wyczyściło 4/4. Świadome kasowanie wszystkiego = przyszły `DELETE`, nie pusty `PUT`.
12. ~~**Widoczność cudzych typów (W4)**~~ — **ROZSTRZYGNIĘTE 2026-07-28: po zablokowaniu typów**
    (od gwizdka), nie dopiero po rozliczeniu. Zgodne z makietą, gdzie sheet działa na meczu LIVE.
    Po locku nikt już nie skopiuje cudzego typu, więc to bezpieczne.
13. ~~**Ile rynków długoterminowych**~~ — **ROZSTRZYGNIĘTE 2026-07-28: wszystkie 6.**
    Zwycięzca / Spadkowicz / Najwięcej goli / Najwięcej asyst / Czyste konta w bramce /
    Czyste konta w defensywie. Licznik „0/4" z makiety = nieaktualny artefakt, ma być
    **0/6** (patrz `Z5` — `MATCH_BET_TOTAL` do sparametryzowania).

**Kolejne, z rundy decyzyjnej 2026-07-28:**

14. ~~**Licznik meczów a filtr**~~ — **ROZSTRZYGNIĘTE: `counts` dostaje `status` i `groupId`**
    i tym samym **wypada z publicznych endpointów** (`SecurityConfig`) oraz przestaje być
    cache'owalny bezosobowo. Powód: filtr jest globalny dla listy, więc „4 mecze" przy
    odfiltrowanym jednym to po prostu błąd. Patrz §3.12.
15. ~~**„Sytuacje bramkowe" w statystykach meczu**~~ — **ROZSTRZYGNIĘTE: wiersz wypada z projektu.**
    API-Football nie ma statystyki „big chances" i nie ma czym jej zastąpić bez zmiany nazwy
    na ekranie. Pozostałe 10 wierszy z makiety mamy w komplecie. **Do naniesienia w Figmie.**

---

## 8. Plan krok po kroku

**Zasady wspólne (DoD każdego kroku):**

- `./gradlew test` zielony — w tym `ModularityTests` (granice modułów) i `contextLoads`
  na Testcontainers, który waliduje schemat na realnym Postgresie. **Wymaga Dockera.**
- **Schemat dopisujemy do istniejących migracji w miejscu** (decyzja usera 2026-07-28:
  projekt nie jest na produkcji). Nie dokładaj `V6`, `V7`… Po zmianie: `docker compose down -v`.
- **Zero komentarzy w kodzie**; teksty w kodzie po angielsku (`CLAUDE.md` §12).
- Nowy endpoint = adnotacje springdoc + reguła w `SecurityConfig` + wpis w `SecurityRulesTest`
  + request w `http/typing.http`.
- Zasób listowy z API-Football = `getAllPages`, nigdy `get` (`CLAUDE.md` §10).
- Po kroku: odhaczenie **tutaj**. Do `CLAUDE.md` dopisuj tylko nową **decyzję, konwencję
  lub pułapkę** (§13) — nie stan „zrobione".

---

### ETAP 0 — Decyzje · ✅ ZAMKNIĘTY 2026-07-28

- [x] **0.1 + 0.2.** Wszystkie 8 decyzji rozstrzygniętych — pełna lista z uzasadnieniami
  w **§7**, skrót w `CLAUDE.md` §11. Etapy 4 i 5 są odblokowane, nie ma na co czekać.

> Zostały 4 pytania, które **niczego nie blokują**: §7.3 (jak pokazać rozstrzygnięty rynek),
> §7.4 (`Achievement.rewardPoints`), §7.5 (właściciel grupy — blokuje dopiero CRUD grup),
> §7.8 (czy CRUD grup wchodzi w tym etapie).

---

### ETAP 1 — Szlif kontraktu · ✅ ZAMKNIĘTY

Cel: doprowadzić **istniejące** API do stanu, w którym front może przeciw niemu kodować
ekran listy i ekran meczu bez obejść. Najlepszy stosunek wartości do nakładu w całym pliku.

- [x] **1.1. `Z6` — kod drużyny.** Dodać `code` do `TeamInfo` (`football/TeamInfo.java`)
  i do `CompetitionFixture.TeamCard`; przepiąć mapowania w `FootballApiImpl.toFixtureInfo`
  / `toTeamInfo`, `FootballFixtureAdapter`, `PredictionQueryService.toCard`.
  Dane **już są** w `teams.code`. *DoD:* `FixtureControllerTest` i
  `CompetitionFixturesControllerTest` asertują `code`.
- [x] **1.2. `Z7` — sezon w katalogu.** `CompetitionInfo` + `seasonYear` i `seasonLabel`
  („26/27”). Źródło: `seasons` z `current = true` (`SeasonRepository`). Uwaga na ligę bez
  bieżącego sezonu → `null`, nie wyjątek. *DoD:* test na lidze bez sezonu.
- [x] **1.3. `Z2` + `Z4` — VOID vs LOST.** W `PredictionResultView.BetResult` dodać
  `outcome` (`PredictionOutcome`) i `result` (`PredictionResult`); `hit` zostawić dla
  kompatybilności lub usunąć **teraz**, póki nie ma konsumenta. Poprawić
  `PredictionQueryService.toBetResult`. *DoD:* nowy test „mecz odwołany → wszystkie bety
  `VOID`, `totalGlobalPoints = 0`, endpoint zwraca 200” (dziś **nie ma** takiego testu).
- [x] **1.4. `Z3` — nazwa zawodnika zamiast id.** `predictedLabel` → rekord
  `{ id, name }`. Nazwę brać z `players` (przez `FixturePort`, nowa metoda
  `playerNames(Set<Long>)`), fallback na `fixture_events.player_name`.
  **Nie wołać `/players` API-Football na odczycie.** *DoD:* test na zawodniku, którego nie
  ma już w kadrze.
- [x] **1.5. `F7.3` — `GET /api/fixtures/{id}/events`.** Quick win: eventy **już są**
  w `fixture_events`. Wystawić timeline (minuta + `extraMinute`, typ, detail, zawodnik,
  asysta, drużyna) posortowany rosnąco. Nowa metoda w `FootballApi` + endpoint
  w `FixtureController` (publiczny — to katalog bezosobowy, `CLAUDE.md` §7).
  Zasila „Przebieg meczu” w zakładce Statystyki. *DoD:* test kontrolera + wpis w `http/`.
- [x] **1.6. `§3.11` — konteksty grup w katalogu.** `GroupInfo` + `leagueApiIds`
  (`groups/GroupInfo.java`, `GroupsApiImpl.userGroups` — dane w `group_leagues`).
  Front sam dzieli listę na „Turnieje przypisane do grup” / „Reszta turniejów”.
  *DoD:* `GroupsApiImplTest` + `MeGroupsControllerTest` na userze w 2 grupach.
- [x] **1.7. `Z1` — niezależne zakłady — ZROBIONE** (decyzja usera 2026-07-28: **TAK**).
  `SavePredictionRequest`: `homeGoals/awayGoals` opcjonalne, ale **oba naraz albo żadne**
  (walidacja klasowa, nie `@NotNull`). `PredictionCommandService.upsertExactScore` →
  `upsertOrRemoveExactScore` (symetrycznie do bonusów). `PredictionSummary.of` przestaje
  zakładać `1 +`. **Uwaga:** zapis, w którym wszystkie 4 pola są puste, ma kasować typ
  całkowicie — zdecydować, czy to 200 czy 400. *DoD:* testy „tylko strzelec”, „usunięcie
  wyniku”, „pusty zapis”.
- [x] **1.8. `F7.1` — `http/typing.http`.** Pełny przebieg E2E: login → katalog →
  lista meczów → zapis typu → `my-prediction` → (rozliczenie) → `prediction/result`.
  `http/auth.http` **już jest**.
- [x] **1.9.** Aktualizacja `CLAUDE.md` §10/§10b (faza 7 domknięta) + odhaczenie §2 tutaj.

---

### ETAP 2 — Fundament danych · ✅ ZAMKNIĘTY

Cel: jeden wspólny fundament syncu, z którego żyją **Tabela, Statystyki rozgrywek, Forma,
picker i rynki sezonowe**. Kolejność jest tu istotna — `D8` musi być pierwsze.

- [x] **2.1. `D8` — paginacja API-Football — ZROBIONE.** Dziś `Paging.hasMorePages()` jest **martwy**,
  a dotychczasowe zapytania były na tyle wąskie, że mieściły się na jednej stronie.
  `/standings`, `/players`, `/fixtures` po sezonie **paginują**. Zaimplementować pętlę po
  stronach w `ApiFootballClient` (albo helper w gatewayach) + WARN przy `total > 1`.
  **Bez tego kroki 2.2–2.5 zaciągną niekompletne dane i nikt tego nie zauważy.**
  *DoD:* test na odpowiedzi 3-stronicowej (mock).
- [x] **2.2. Tabela `standings` + sync — ZROBIONE.** Schemat **dopisany do `V3__football.sql`
  w miejscu** (decyzja usera 2026-07-28: przed produkcją migracje przepisujemy, nie dokładamy
  wersji) — `UNIQUE(season_id, team_id)` wg `CLAUDE.md` §6. Encja `Standing` + `StandingRepository`,
  `StandingApiClient` (`/standings`, przez `getAllPages`), `StandingSyncWriter` (upsert po
  `(season, team)`, brak drużyny w bazie = WARN + skip), `StandingSyncService`
  (`@Scheduled`, `football.sync.standings-interval` default `PT30M`, sezon z **naszej** tabeli
  `seasons.current`, nie z ponownego `/leagues`). Strefy: enum **`QualificationZone`**
  (`fromDescription`, CL/EL/ECL/PROMOTION/RELEGATION/NONE) + surowy `description` zachowany.
- [x] **2.3. `GET /api/competitions/{id}/standings` — ZROBIONE** (§3.9). Tie-breaki NIE jako
  dane — API-Football ich nie zwraca (patrz §3.9).
- [x] **2.4. `player_statistics` + sync — ZROBIONE** (schemat w `V3`, w miejscu). Gole,
  asysty, minuty, występy, kartki, stracone gole, obrony. **Czystych kont NIE MA w API** —
  patrz §3.10, wymagają `lineups` z §3.3.
- [x] **2.5. `GET /api/competitions/{id}/leaders` — ZROBIONE, 4 z 4 list** (§3.10).
  Czyste konta doliczone po wejściu składów (§3.3).
- [x] **2.6. `§3.5` — picker z wyszukiwarką — ZROBIONE.** `?search=` na kandydatach meczowych
  + `GET /api/competitions/{id}/players?search=` i `/teams?search=` pod rynki sezonowe.
  **ETAP 2 ZAMKNIĘTY** poza czystymi kontami, które blokuje brak danych w API (§3.10).

---

### ETAP 3 — Pionowe ekranu meczu · ✅ ZAMKNIĘTY

Kolejność wg wartości dla makiety. Wszystkie trzy: **200 z pustą treścią + `availableFrom`,
nigdy 404** (`Z8`).

- [x] **3.1. Statystyki meczu — ZROBIONE** (§3.4). `fixture_statistics` w `V3`,
  `FixtureStatisticsSyncService` co 5 min (live + 2h po meczu), `GET /api/fixtures/{id}/stats`.
  Kolumny nullowalne, xG tylko tam, gdzie dostawca je podaje. **„Sytuacje bramkowe"**
  **z makiety nie istnieją w API-Football** — nie ma typu „big chances"; do decyzji, czym
  zastąpić ten wiersz (np. strzały w polu karnym) albo czy go usunąć z projektu.
- [x] **3.2. Składy — ZROBIONE** (§3.3). `fixture_lineups` + `fixture_lineup_players` w `V3`,
  `LineupSyncService` co 5 min w oknie `kickoff ± 1h`, `GET /api/fixtures/{id}/lineups`
  (publiczny, `availableFrom` = `kickoff - 1h`, przed czasem `available=false` + puste składy).
  Wiersze zawodników niosą `seasonGoals`/`seasonAssists` z kadry — **czystych kont tam nie ma**,
  patrz §3.10. **`Lineup` ≠ `Squad`**: `/api/fixtures/{id}/players` dalej obsługuje picker.
- [x] **3.3. Forma — ZROBIONA** (§3.2). `GET /api/fixtures/{id}/form?competition=` — forma obu
  drużyn, H2H i „Potencjał obu zespołów" w jednej odpowiedzi (**osobnego `/h2h` nie ma**,
  bo makieta pokazuje to na jednej zakładce). `/predictions` wchodzi — decyzja usera.
  **ETAP 3 ZAMKNIĘTY.**

---

### ETAP 4 — Warstwa społeczna (§3.8) + leaderboardy (§4.1) · ✅ ZAMKNIĘTY 2026-08-01

Wszystkie decyzje podjęte (§7.9, §7.10, §7.12). Kolejność jest wiążąca: `4.4` konsumuje
`4.3`, a `4.5` rób świeżą głową — to jedyny endpoint ujawniający cudze dane.
Kontrakty ekran po ekranie: **`api-widoki.md` §6** (`S1`–`S4`).

- [x] **4.0. ~~ODBLOKUJ `users`~~ ZROBIONE 2026-08-01 — decyzja usera: gospodarzem jest
  `predictions`.** Powstał wąski `UsersApi.findByIds(...) → List<UserRef>{id, login, avatarUrl}`;
  `predictions` sięga po niego przez `UserDirectoryPort` z lokalnym `PlayerProfile` (§2a.3)
  i ma odtąd `allowedDependencies = {shared, football, groups, users}`.
  **Dlaczego nie `leaderboard`:** ranking musiałby wtedy ciągnąć **cudze predykcje** przez
  publiczne API `predictions`, czyli moduł-właściciel reguły „po locku i tylko dla współczłonka"
  oddawałby wrażliwe dane przez granicę, a egzekwowanie reguły wywędrowałoby gdzie indziej.
  Tak dane i reguła zostają razem, a zależność od `users` jest **wyłącznie prezentacyjna**.
  Pełne uzasadnienie w `api-widoki.md` §6.

<details><summary>Oryginalny opis blokera</summary>

  **ODBLOKUJ `users` — zrób to PRZED 4.4.** Ranking meczu i porównanie typów wypisują
  **`login` i `avatar` cudzych graczy**, a moduł `users` wystawia dziś wyłącznie `internal/` —
  **`UsersApi` nie istnieje** (zniknął z JIT provisioningiem, `CLAUDE.md` §7a).
  `predictions` ma `allowedDependencies = {shared, football, groups}`, więc nie ma czym tych
  danych pobrać, a pójście na skróty wywala `ModularityTests`. Kolumna `users.avatar_url`
  **jest** (`V2`) — to brak drogi, nie brak danych. Do rozstrzygnięcia: nowy `UsersApi`
  (np. `List<UserRef> displayNames(Collection<UUID>)`) + `users` w zależnościach modułu,
  który go woła. Naturalny kandydat: `leaderboard` (4.3), bo i tak będzie musiał znać
  `users`, `groups` i punkty. **To decyzja architektoniczna, nie linijka — wyceń osobno.** (S/M)

- [x] **4.1. W1 — rozkład popularności typów — ZROBIONE 2026-08-01.**
  `GET /api/fixtures/{id}/predictions/distribution?groupId=`. Agregat liczony **w SQL**
  (`PickCounts` + trzy zapytania grupujące), nie przez wciąganie wszystkich predykcji meczu.
  Top-3 per `BetType`, `percent` od `totalCount` **całego** rynku, nie od wyświetlonej trójki.
  Zakres GLOBALNY (§7.9), `groupId` przyjmowany i **świadomie ignorowany**. Przed lockiem
  `locked=false` + puste `markets` (nie 403). Rynek, na który nikt nie postawił, wypada z listy.
  **Bez pola `label`** — backend nie zwraca polskiego tekstu UI (§12), tylko surowe wartości.
  **Cache w Redis NIE wszedł** — patrz uwaga niżej. (M)
- [x] **4.2. W2 — marker „to się właśnie dzieje" — ZROBIONE 2026-08-01.** Pole `live`
  per opcja w odpowiedzi 4.1, nie osobny endpoint. `predictions` sięga po prawdę meczu przez
  **`FixturePort.matchTruth(...)`** (lokalny rekord `MatchTruth`, §2a.3) opakowujący
  `FootballApi.resultSnapshot`. `ScoringService` **nietknięty**. Marker dotyczy wyłącznie
  opcji **wyświetlonych** — strzelec spoza top-3 nie zapala nic, i to jest pokryte testem. (S/M)

> **Zostało z 4.1: cache.** Zaimplementowane bez cache'u — najpierw dlatego, że agregat
> to trzy zapytania `GROUP BY` na jednym indeksie, a potem dlatego, że **„invalidacja przy locku"
> jest niewykonalna jak zapisano**: lock to stan pochodny (`now ≥ kickoff`), nie ma żadnego
> zdarzenia w momencie gwizdka (`shared.events` zna tylko `FixtureFinished/ResultCorrected/
> Cancelled`). Jeśli cache wejdzie, to na **TTL** — krótki przed rozliczeniem, dłuższy po nim
> — albo z kluczem zawierającym wyliczone `locked`. Do zrobienia dopiero, gdy pomiar pokaże,
> że warto.
- [x] **4.3. Leaderboardy (§4.1) — ZROBIONE 2026-08-01.** Moduł `leaderboard` ożył:
  `PointsListener` konsumuje wreszcie `UserPointsRecalculatedEvent`, `LeaderboardStore` trzyma
  **jeden** sorted set punktów całkowitych, a zapis idzie **skryptem Lua** porównującym znacznik
  czasu — bo bez atomowego porównania at-least-once i zmiana kolejności cofnęłyby komuś punkty.
  `GET /api/leaderboard?groupId=&limit=&cursor=` obsługuje oba warianty jednym endpointem.
  **Świadomie BEZ osobnych setów per grupa**: ranking grupy = lista członków + `ZSCORE`
  po globalnym secie, więc zmiana składu grupy **nie wymaga inwalidacji niczego**.
  Członek bez punktów pokazuje się z zerem (globalnie takich nie ma po czym enumerować).
  **K2 zdjęte przy okazji** — patrz §6. (M)
- [x] **4.4. W3 — ranking meczu — ZROBIONE 2026-08-01.**
  `GET /api/fixtures/{id}/ranking?limit=&cursor=`. „Znajomi" = **członkowie moich grup, suma
  bez duplikatów** (§7.10) — `GroupsApi.groupPeers(userId)`, jedno zapytanie.
  Dwie reguły zawężają listę: nic przed lockiem oraz **ranking jest dla uczestników**, więc kto
  nie obstawił tego meczu, dostaje puste `rows`, a nie cudze wyniki (§7 D3). Punkty w wierszu
  są **z tego meczu**, nie totalne — to zwykłe zapytanie po `user_predictions`, bez Redisa.
  Paginacja kursorem, `rank` liczy się ciągle przez strony, nieznany kursor → 400.
  **`trend` jest zawsze `null`** — decyzja usera: ranking wchodzi bez strzałek i **nie czeka
  na 4.3**; wartości dojdą razem ze snapshotami pozycji. Pole jest w kontrakcie od początku,
  więc front musi umieć go nie rysować. (M/L)
- [x] **4.5. W4 — porównanie typów head-to-head — ZROBIONE 2026-08-01.**
  `GET /api/fixtures/{id}/predictions/compare/{userId}`. **Obie reguły widoczności egzekwowane
  w serwisie, nie w kontrolerze**: przed lockiem **403 nawet dla współczłonka grupy**, spoza
  moich grup **404** (nie potwierdzamy, że taki user istnieje). Oba sprawdzenia lecą **zanim**
  cokolwiek przeczytamy z bazy — testy weryfikują to przez `never()` na repozytorium.
  Wiersz powstaje, gdy postawiła choć jedna strona; `Pick` ma ten sam kształt co opcje w `S1`,
  więc front renderuje jedno i drugie tym samym kodem. Na meczu live `points` i `outcome`
  są `null` po obu stronach — scoring leci wyłącznie na `FINISHED`.
  Osobny `PredictionComparisonSecurityIntegrationTest` na realnym Postgresie sprawdza cztery
  ścieżki: współczłonek po locku ✅, współczłonek przed lockiem ❌, obcy po locku ❌, obcy
  sięgający do mojej grupy ❌.

<details><summary>Oryginalny opis</summary>

  **W4 — porównanie typów head-to-head.** ⚠️ **Kształt zmieniony 2026-08-01**
  (`api-widoki.md` D1): **`GET /api/fixtures/{id}/predictions/compare/{userId}`**, backend
  zwraca **obie strony** gotowe do wyrenderowania (`left` = klikniety gracz, `right` = ja,
  4 wiersze po `BetType`). Wariant „`predictions/{userId}` + sklejanie na froncie" odrzucony:
  front musiałby dopasowywać zakłady po `BetType` i sam liczyć punkty, a na meczu LIVE
  punktów nie ma po żadnej ze stron (wtedy `points = null` obustronnie, `outcome` puste —
  scoring leci wyłącznie na `FINISHED`).
  **Reguła widoczności: po locku (§7.12) I tylko dla współczłonka grupy (§7.10).**
  Przed lockiem = 403/404 nawet dla współczłonka. **Test bezpieczeństwa obowiązkowy**,
  bo pomyłka tutaj to wyciek typów przed meczem, czyli zepsuta gra. (M)

</details>

---

### ETAP 5 — Rynki długoterminowe (§3.1) · ✅ ZAMKNIĘTY 2026-08-01

Decyzje podjęte (§7.1, §7.2, §7.13). Dane pod wszystkie 6 rynków **już są** z etapu 2:
`standings` → zwycięzca i spadkowicz, `player_statistics` → gole, asysty, czyste konta.

- [x] **5.1. ZROBIONE 2026-08-01** — enum `SeasonMarketType` (6 wartości, każda zna swój
  `Candidate` TEAM/PLAYER) + schemat dopisany do `V4` w miejscu.
  ⚠️ **Dwie korekty względem pierwotnego planu, obie wymuszone przez dane:**
  1. **`season_api_id` NIE ISTNIEJE w API-Football.** Sezon to `(liga, rok)`, więc kolumna
     rozpadła się na `league_api_id` + `season_year`; jedna wartość na ligę kolidowałaby
     między latami w partial unique. `type` → `bet_type` + `market_type`, doszło
     `predicted_team_api_id`, CHECK-i rozdzielone per scope.
  2. **Tabeli `season_markets` NIE MA i nie powinno być.** Rynek nie ma własnego stanu:
     które rynki istnieją mówi enum, dostępność wynika z obecności `standings`, deadline to
     pierwszy gwizdek sezonu, status liczy się z deadline'u. Persystujemy tylko
     rozstrzygnięcie → `season_market_results`. Szerzej: `CLAUDE.md` §4.
- [x] **5.2. ZROBIONE 2026-08-01.** `GET /api/competitions/{id}/season-markets` zwraca komplet
  rynków bieżącego sezonu z `myPick`, `deadline`, `status` i (po rozstrzygnięciu) wynikiem.
  Puchar dostaje 4 rynki zamiast 6 — brak tabeli wyklucza zwycięzcę i spadkowicza.
  `PUT /api/competitions/{id}/season-predictions` zapisuje **batchem per rozgrywka**: rynek
  pominięty w liście jest usuwany, pusta lista to 400, a **jeden niepoprawny typ odrzuca cały
  request**, żeby nikt nie został z połową zapisanych typów. Kandydat musi grać w tym sezonie.
  <details><summary>Oryginalny opis</summary>

  ⚠️ **Zapis zmieniony 2026-08-01**
  (`api-widoki.md` D2): **batch per rozgrywka** —
  `PUT /api/competitions/{id}/season-predictions` z listą `picks`, symetrycznie do `M2`.
  Wariant per rynek (`PUT /api/season-markets/{id}/prediction`) **odrzucony**: robiłby
  z jednego „Zapisz typy" 6 requestów i dopuszczał zapis częściowy, gdy któryś padnie.
  Jeden zamknięty rynek w paczce odrzuca **cały** request (409). Rozstrzygnięcie rynku wraca
  w polu `result` listy z `GET`, bez osobnego `.../result`. Rynek adresujemy przez **`type`**,
  bez `marketId` (D7).

  </details>
- [x] **5.3. ZROBIONE 2026-08-01.** `SeasonMarketResolver` + cron
  (`predictions.season-markets.resolution.cron`, domyślnie 4:30). Sezony do rozliczenia bierze
  z **własnych predykcji** (`scope=SEASON`, `result=PENDING`), a nie z listy lig — nikt nie
  obstawił, nie ma czego liczyć. Sezon uchodzi za zamknięty, gdy `seasons.end_date` minął
  (**przez wstrzyknięty `Clock`**, nie `LocalDate.now()`).
  **Idempotencja:** wynik idzie upsertem po `(liga, rok, typ)`, punkty ustawiane są **absolutnie**
  (nie doliczane), a event niesie total, nie deltę — powtórny przebieg i korekta wyniku dają
  ten sam stan. Rynek bez danych (np. czyste konta ze starego sezonu, którego składów nie
  zbieraliśmy) **zostaje PENDING**, a reszta rozlicza się normalnie — to pokrywa uwagę
  o niepełnym pierwszym sezonie.
- [x] **5.4. ZROBIONE 2026-08-01.** `Z5` domknięty — „total" nigdzie nie jest stałą:
  mecz bierze `BetType.values().length` (4), sezon liczy rynki **faktycznie oferowane**
  dla rozgrywki (6 w lidze, 4 w pucharze bez tabeli).
  Licznik zakładki „Długoterminowe" (`R1`) to **osobny endpoint `GET /api/me/season-markets`**,
  nie `marketCount` w `counts` — tamten jest per **dzień** (`?date=`), a rynki sezonowe nie mają
  z dniem nic wspólnego. Wiersz niesie `betsPlaced`, `betsTotal` i `deadline`
  (jeden na rozgrywkę, bo wszystkie jej rynki zamykają się tym samym pierwszym gwizdkiem).

> **Uwaga przy 5.3:** czyste konta liczymy z **naszych** składów, zbieranych od 2026-07-28,
> więc pierwszy sezon będzie niepełny. Albo zakomunikować to w UI, albo pominąć te dwa
> rynki w pierwszym sezonie — do decyzji.

---

### ETAP 6 — Reszta · ✅ ZAMKNIĘTY 2026-08-02

Powiadomienia + FCM (§4.2), CRUD grup (§4.3), kalendarz (§3.7) i cały dług z §6
(`K1`, `K2`, `D1` łącznie z timeoutami SMTP, `D2`, `D4`, `D8`, `T3/T5`, `T9`, `T15`, luki
testowe). **Zostaje jedna pozycja: maskowanie PII i tokenów w logach** (§4.2, `CLAUDE.md` §8).

---

### ETAP 7 — Profil i ustawienia (`api-widoki-profil.md`) · 🟡 W TOKU

Kontrakty ekran po ekranie: **`api-widoki-profil.md`**. Kolejność stamtąd (§8), bo pierwszy krok
jako jedyny nie czeka na żadną decyzję produktową.

- [x] **7.1. Konto — rdzeń (`A1`, `A2`, `A3`) + wyciszenie push (`U1`) — ZROBIONE 2026-08-22.**
  `GET /api/me/account` (token nosi `preferred_username`/`email`, ale kłamie po zmianie aż do
  refreshu — stąd osobny endpoint), `PUT /api/me/account/login` (409 przy zajętym nicku, bo nick
  jest publiczny), `POST /api/me/account/email/{start,verify}`.
  **Trzy rzeczy, które musiały wejść razem ze zmianą maila:** `email_login_codes` dostało
  `purpose` + `user_id` (bez tego kod zmiany adresu **był kodem logowania** na ten adres),
  `user_identities` jest przepinane na nowy `subject` (inaczej stary adres dalej by logował),
  a zajęty adres nie dostaje maila i kończy się neutralnym 401 zamiast „zajęty" (anty-enumeracja).
  Wyciszenie: `muted` + `muted_until` w `notification_settings`, termin liczy serwer z `minutes`,
  wygasa samo bez joba; kategorie (`match_goals`/`match_results`) **zostają** obok.
  Rate-limit `AuthRateLimitFilter` objął `/api/me/account/email/**` i zwraca `ProblemDetail`
  zamiast własnego kształtu.
  ⚠️ **Zmieniony schemat `V2` i `V6` w miejscu → `docker compose down -v` przed startem.**
- [x] **7.2. Statystyki profilu (`P3`, `P4`) — ZROBIONE 2026-08-22.** `GET /api/me/stats`
  i `GET /api/me/stats/competitions` w `predictions` (dane są jego, żadnej nowej zależności
  modułu nie przybyło). **Skuteczność: per zakład, VOID poza mianownikiem** (decyzja usera) —
  „trafione" to `result = WON`, więc `EXACT_HIT`, `WINNER_HIT` i `HIT` razem. Trzy agregaty
  w SQL zamiast wciągania typów do pamięci; brak rozliczonych typów daje `accuracy = null`,
  a rozgrywka bez rozliczonego typu **wypada z listy** zamiast pokazywać 0%.
  Skuteczność per rozgrywka poszła **bulk-portem** `FixturePort.leaguesOf(...)` nad nowym
  `FootballApi.fixtureLeagues(...)`, nie denormalizacją ligi na predykcji — liga meczu należy
  do `football` i kopia rozjechałaby się przy przepięciu meczu. Wiersz łączy typy meczowe
  z rynkami sezonowymi tej samej ligi. `sport` walidowany (nieznany = 400).
- [x] **7.2b. Historia typów (`P5`) — ZROBIONE 2026-08-22.** `GET /api/me/predictions?limit=&cursor=`,
  **sortowanie po dacie meczu** (decyzja usera). Wiersz to ten sam `CompetitionFixture`, co lista
  meczów rozgrywki — front ma jeden komponent, backend jedno mapowanie.
  Kickoffu **nie denormalizowaliśmy**: `predictions` podaje swoje `fixture_api_id`, a stronę
  sortuje i tnie `football` (`FixturePort.listFixturesNewestFirst`). Kopia kickoffu rozjeżdżałaby
  się przy przełożeniu meczu, a w `shared` nie ma zdarzenia „mecz przeniesiony", więc nie byłoby
  czym jej naprawiać. Kursor **keysetowy** (`kickoffMillis:apiId`), nie offsetowy — offset przez
  `Pageable` liczy strony i cicho przeskakiwałby rekordy przy kursorze niebędącym wielokrotnością
  `limit`. Przy okazji wspólne `Pagination` zamiast trzeciej kopii helperów kursora.
- [x] **7.3. Ranga i historia rang — ZROBIONE 2026-08-22.** Nowy moduł **`ranks`**
  (`allowedDependencies = {shared, predictions}`), `V7__ranks.sql`, `GET /api/me/rank`
  i `GET /api/me/rank/history`.
  Decyzje usera: **27 progów** (`UNRANKED`, 5×5 dywizji, `MASTER`), rangę liczy **okno ostatnich
  50 rozliczonych typów**, progi z **wzoru w konfiguracji**.
  **Dlaczego osobny moduł, a nie `users`:** okno typów jest danymi `predictions`, a `users` nie
  może o nie zapytać — `predictions` już zależy od `users`, więc strzałka z powrotem to cykl.
  `ranks` zależy od `predictions` (acyklicznie) i czyta wąskie `PlayerFormApi.recentSettledPoints`.
  Przeliczenie wisi na istniejącym `UserPointsRecalculatedEvent`, a `UserDeletedEvent` czyści rangę
  razem z kontem. Historia zapisuje **tylko zmiany progu**, w obie strony.
- [ ] **7.4. Odznaki i osiągnięcia** (`P6`, `P7`) — po `O-3`, **nowy moduł**. (L)
- [x] **7.5. Usunięcie konta (`A6`) — ZROBIONE 2026-08-22.** `DELETE /api/me/account` anonimizuje
  (`status=DELETED`, login/email/avatar wyczyszczone), kasuje `user_identities` i rewokuje refresh
  tokeny; punkty i predykcje **zostają**, inaczej posypałyby się cudze rankingi.
  **Sprzątanie idzie zdarzeniem `UserDeletedEvent`, nie zapytaniem** — `users` nie może zapytać
  `groups`, bo `groups` już zależy od `users` i powstałby cykl. `groups` rozwiązuje grupy,
  w których usunięty był właścicielem, i kasuje pozostałe członkostwa; `notifications` kasuje
  device-tokeny i ustawienia. Do tego `GET /api/me/groups` zwraca `owner`, żeby front zablokował
  usunięcie, zanim ktoś odbierze ludziom grupę bez pytania (decyzja usera: front blokuje,
  event jest siatką bezpieczeństwa).
  ⚠️ Świadoma luka: access token żyje jeszcze do 15 minut po usunięciu (refresh już nie).
- [ ] **7.5b. Awatar i eksport danych** (`A4`, `A5`) — po `O-4` i `O-5`; oba wymagają magazynu
  plików, którego projekt nie ma. (L)
- [x] **7.6. Uwagi z przeglądu klienta mobilnego — ZROBIONE 2026-08-22** (trzy pozycje bez decyzji):
  - **`springdoc.default-{produces,consumes}-media-type: application/json`** — schemat deklarował
    `*/*`, bo żaden kontroler nie ustawia `produces`; generator klienta odwzorowywał to jeden do
    jednego. Jedna właściwość, zero zmian w kontrolerach (`CLAUDE.md` §7b).
  - **`TokenResponse.newUser`** — front nie wiedział, czy pokazać onboarding. Drugi wariant
    z przeglądu („nazwa jest pusta") u nas **nie działa**: `login` generujemy z maila, więc nigdy
    nie jest pusty. `AccountService` zwraca teraz `ResolvedAccount(user, created)`.
  - **`DELETE /api/groups/{id}/members/{memberId}`** — właściciel wyrzuca członka; siebie nie
    (409, ta sama reguła co przy wychodzeniu), nie-członka odrzuca 422. Literał `/members/me`
    wygrywa z szablonem, więc wyjście z grupy działa bez zmian.
  - **`GET /api/leaderboard?scope=FRIENDS`** — zakładka „Znajomi" liczona wg §7.10 (suma
    wszystkich moich grup, bez duplikatów), przez `GroupsApi.groupPeers`. `scope` razem
    z `groupId` to **400**, nie ciche pierwszeństwo jednego z nich.

---

### Ścieżka krytyczna w jednym zdaniu

~~0 (decyzje) → 1 (szlif kontraktu) → 2 (fundament danych) → 3 (pionowe meczu)
→ 4 (społeczność + leaderboardy) → 5 (rynki sezonowe) → 6 (reszta)~~ **ZROBIONE**
→ **7 (profil i ustawienia)** ⬅ tu jesteśmy, krok 7.1 zamknięty.
Flow „Typy" jest pokryty w całości; dalej idzie zakładka Profil z `api-widoki-profil.pdf`.

---

*Podstawa: `CLAUDE.md`, `typowanie_opis_techniczny.md`, `review.md`, **`widoki.pdf`**
(przegląd makiet 2026-07-26) oraz cross-reference z kodem. Statusy **zweryfikowane z kodem
2026-08-01** (nagłówki §3.2–3.5 i §3.9–3.11 wisiały na ❌ mimo zamkniętych ETAP-ów 2 i 3);
przy każdej domkniętej pozycji aktualizuj ten plik. **`CLAUDE.md` nie ma już sekcji §10/§10b
ze stanem faz** — to jedyne miejsce, gdzie prowadzimy statusy.*

*Pozycje `[W]` pochodzą **wyłącznie z makiet** i nie mają odpowiednika w spec tekstowym —
przy rozbieżności spec vs makieta **dopytaj, nie zgaduj**. Sekcje §1 i §2 są już zamknięte
i zostają wyłącznie jako historia; przy planowaniu patrz na **§8**.*

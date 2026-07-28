# TODO — pozostały zakres backendu „Typer/Hunch"

> Dokument wyprowadzony z **głębokiej analizy** wszystkich plików opisowych:
> `CLAUDE.md` (§10/§10b — stan i plan faz), `typowanie_opis_techniczny.md`
> (spec frontu strony „Typowanie", w szczególności tabela endpointów §10) ,
> `review.md` (audyt techniczny — dług i bugi) oraz **`widoki.pdf`** (makiety Figmy,
> flow „Typy" — przegląd 2026-07-26). Metoda: cross-reference endpointów wymaganych
> przez spec i makiety z tym, co realnie istnieje w kodzie (`src/main/java`,
> migracje `V1–V5`).
>
> **Zakres `widoki.pdf`:** jedna plansza Figmy (9882×20331 pt), wyłącznie flow
> **„Typy"** (typowanie meczu + długoterminowe). Zakładki **Grupy / Ranking /
> Profil** z dolnej nawigacji **nie mają jeszcze widoków** — ich zakres pozostaje
> nieznany i nie jest tu wyceniany.
>
> **Legenda statusu:** ✅ zrobione · 🟡 częściowe · ❌ brak
> **Legenda źródła:** `[S]` = spec tekstowy · `[W]` = makiety `widoki.pdf`
> **Nakład (zgrubnie):** S = kilka godzin · M = 1–3 dni · L = >3 dni

---

## 0. Stan faktyczny (cross-reference ze spec §10)

| Ekran (spec) | Endpoint | Status | Gdzie |
|---|---|:--:|---|
| Wybór sportu | `GET /api/sports` | ✅ | `SportController` |
| Akordeon rozgrywek | `GET /api/sports/{id}/competitions` | ✅ | `SportController` |
| Liczniki | `GET /api/competitions/counts?date=` | 🟡 | tylko `matchCount`, brak `marketCount` |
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
| **Rynki długoterminowe** | `GET /api/competitions/{id}/season-markets` | ❌ | — |
| **Zapis typu długoterminowego** | `PUT /api/season-markets/{id}/prediction` | ❌ | — |
| **Rozstrzygnięcie długoterminowego** | (`.../result`) | ❌ | — |
| **Player/team picker (search)** | `GET .../players?search=` / `teams` | ✅ | `FixtureController`, `CompetitionController` |
| Kalendarz (podświetlanie dni) | `GET .../fixtures/days?month=` | ❌ | opcjonalne |
| **[W] Rozkład popularności typów (%)** | `GET /api/fixtures/{id}/predictions/distribution` | ❌ | — |
| **[W] Ranking meczu (znajomi + trend)** | `GET /api/fixtures/{id}/ranking` | ❌ | `leaderboard` = pusty |
| **[W] Typy innego usera („Widok wszystkich typów")** | `GET /api/fixtures/{id}/predictions/{userId}` | ❌ | — |
| **[W] Tabela rozgrywek (standings + strefy)** | `GET /api/competitions/{id}/standings` | ✅ | `CompetitionController`, `StandingSyncService` |
| **[W] Statystyki rozgrywek (top 5 ×4)** | `GET /api/competitions/{id}/leaders` | ✅ | `CompetitionController`; czyste konta liczone z naszych składów (§3.10) |
| **[W] Podział „grupowe / reszta turniejów"** | `GET /api/me/groups` → `leagueApiIds` | ✅ | `GroupsApiImpl.userGroups` |
| **[W] Kod drużyny (FCB/REA) na karcie** | `code` w `TeamInfo`/`TeamCard` | ✅ | `FootballApiImpl`, `PredictionQueryService` |
| **[W] Sezon („Sezon 26/27") na karcie rozgrywek** | `seasonYear`/`seasonLabel` | ✅ | `FootballApiImpl.competitions` |

**Wniosek:** cały **rdzeń meczowy** ze spec (nawigacja + typ meczu + rozliczenie)
jest gotowy i **makiety go nie wywracają** — żadna decyzja z `CLAUDE.md` §5/§10b nie
jest przez widoki podważona. Brakuje **czterech pionowych** ze strony „Typowanie"
(Forma, Składy, Statystyki, rynki długoterminowe), **pickera z wyszukiwarką**,
**całej warstwy społecznej widocznej dopiero na makietach** (§3.8) oraz modułów
wspierających spoza „Typowania" (leaderboardy, powiadomienia, CRUD grup).

---

## 1. Blokery — zrobić NAJPIERW

- [x] **B1. ~~Realm Keycloak~~ — NIEAKTUALNE.** Keycloak usunięty (2026-07-18), auth passwordless
  (Apple/Google/magic link, self-issued tokeny) — patrz `auth-plan.md` + `CLAUDE.md` §7a. Dawny bloker
  „Account is not fully set up" zniknął wraz z Keycloakiem.
- [x] **B2. Minimalne bezpieczeństwo przed ekspozycją publiczną — ZROBIONE** (commity
  `b10ac64` CORS, `72aed6c` rate-limit). `AuthRateLimitFilter` (Redis, fixed window per IP,
  `app.auth.rate-limit.requests/window`) + `SecurityConfig.corsConfigurationSource`
  (whitelist z `CORS_ALLOWED_ORIGINS`). **Nie jest już blokerem.**
  Zostaje z tego wątku: ujednolicenie komunikatu konfliktu (anty-enumeracja, K1 w §6).

---

## 2. Domknięcie rdzenia meczowego — Faza 7 (`CLAUDE.md` §10b)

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

### 3.2. Zakładka „Forma" — ❌ · **L**
Spec §4. Endpointy `GET /api/fixtures/{id}/form` + `/h2h`.

- [ ] Encje + tabele: `standings` (pozycja, punkty, bramki), `team_statistics` (sezonowe).
  Migracja. DTO **już są** (`StandingsResponseDto`, `TeamStatisticsDto`) — brakuje encji,
  sync i mapperów. (M)
- [ ] Sync: gateway + writer dla `/standings` i `/teams/statistics` (wpiąć w `ReferenceSync`
  lub osobny scheduler; uwaga na paginację — patrz `review.md` D8). (M)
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

### 3.3. Zakładka „Składy" — ❌ · **M/L**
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

### 3.4. Zakładka „Statystyki" — ❌ · **M/L**
Spec §6. Endpointy `GET /api/fixtures/{id}/stats` + `/events` (events = quick win 3.F7.3).

- [x] ~~Encja + tabela `fixture_statistics`~~ **ZROBIONE** (`UNIQUE(fixture_id, team_id)`,
  schemat w `V3` w miejscu). **Wszystkie kolumny statystyk NULLOWALNE** — brak danej to `null`,
  nie `0`, żeby front ukrył wiersz zamiast pokazać fałszywe zero.
- [x] ~~Sync statystyk~~ **ZROBIONE**: `FixtureStatisticsSyncService` co 5 min
  (`football.sync.statistics-interval`) dla meczów LIVE **i zakończonych w ostatnich 2h**
  (sweep po wyniku końcowym). Mapowanie `value` w `StatisticValues` — liczba, `"62%"`,
  `"1.87"` i `null`; wartość nieparsowalna leci do `null` zamiast wywalać sync.
- 🟡 `MatchStats`: posiadanie, xG, strzały, celne, zablokowane, interwencje, rożne, faule,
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

### 3.5. Player-picker / team-picker (wyszukiwarka) — ❌ · **M**
Spec §3.2, §7.3, §11.1 (blokuje strzelca/asystę **i** wszystkie rynki zawodnicze/drużynowe).
`CLAUDE.md` §10 pkt 5 („player-picker dane pod search").

- [x] ~~`GET /api/fixtures/{id}/players?search=`~~ **ZROBIONE** — filtr po nazwie
  (case-insensitive) w obrębie obu kadr, w warstwie web (kadra jest ograniczona z definicji).
- [x] ~~`GET /api/competitions/{id}/players?search=` i `/teams?search=`~~ **ZROBIONE** —
  gracze z `player_statistics` (sort `gole+asysty` malejąco, **limit 50**; bez `search`
  ta sama lista służy za „Proponowane" z makiety). **Uwaga modelowa:** `teams` NIE ma FK
  do ligi (drużyna gra w wielu rozgrywkach), więc skład rozgrywek wyprowadzamy z `fixtures`
  bieżącego sezonu — działa też dla pucharów, które nie mają tabeli.
- [x] Single-select, dane: foto, nazwa, pozycja, statystyka sezonowa — `PlayerCandidate`
  wspólny dla pickera meczowego i ligowego (front ma jeden komponent wiersza).

### 3.6. `CompetitionCount.marketCount` — 🟡 · **S**
Spec §2.2/§9: licznik przy lidze jest **kontekstowy** — „spotkania" (Mecze) vs „rynki"
(Długoterminowe). Dziś `CompetitionDayCount` ma tylko `matchCount`.
- [ ] Dodać `marketCount` (liczba aktywnych rynków sezonowych rozgrywki). Zależy od §3.1.
- [ ] Etykieta jednostki **per sport** w konfiguracji (piłka=„spotkania"), nie hardkodować
  (spec §2.2 „nazewnictwo"). (S)

### 3.7. Kalendarz — podświetlanie dni ze spotkaniami — ❌ · **S** (opcjonalne)
Spec §2.4. `GET .../fixtures/days?month=` zwracające dni z dostępnymi meczami.
Makiety: bottom sheet „Kalendarz" z siatką miesiąca, dni bez zdarzeń wyszarzone.

### 3.8. [W] Warstwa społeczna ekranu meczu — ❌ cała pionowa · **L**
**Nie ma jej w spec tekstowym** — widać ją dopiero na makietach. Trzy niezależne
funkcje na ekranie meczu, wszystkie po zablokowaniu typów:

- [ ] **W1. Rozkład popularności typów (%).** Po locku każda karta rynku pokazuje
  **3 najpopularniejsze opcje** z paskiem i procentem („3:1 — 42%"). Dowód, że to
  agregat, a nie typy usera: te same 3 opcje widać na ekranie, gdzie user **nic nie
  obstawił** („Nie obstawiono, czas minął"). → `GET /api/fixtures/{id}/predictions/distribution`
  `?groupId=` (top-N per `BetType` + `%` + `count`). **DECYZJA §7.9: liczymy globalnie**,
  ale `groupId` jest w kontrakcie od początku (dziś ignorowany), żeby późniejsze wejście
  zakresu grupowego nie łamało frontu. (M)
- [ ] **W2. Marker „to się właśnie dzieje" (live).** Na meczu live zielony ptaszek stoi przy
  opcji, która **aktualnie jest prawdą** (przy `1:0`, przy zawodniku z asystą, przy „Brak
  kartek"), **niezależnie od typu usera**. Backend ma już `FootballApi.resultSnapshot(...)`,
  ale `ScoringService` używa go tylko dla `FINISHED` i **nigdzie go nie wystawia**. →
  wystawić **prowizoryczny stan rynków w trakcie meczu** (osobne pole w odpowiedzi W1
  albo `GET /api/fixtures/{id}/live-outcome`). Nie wolno tego mieszać z rozliczeniem —
  scoring dalej tylko na `FINISHED` (`CLAUDE.md` §5). (S/M)
- [ ] **W3. „Ranking meczu".** Lista znajomych pod kartami rynków: pozycja, **strzałka
  trendu (^1 / v2 / –3)**, avatar, nick, `4/4 Typy`, punkty + „Pokaż więcej znajomych"
  (paginacja). → `GET /api/fixtures/{id}/ranking?limit=&cursor=`. Uwaga: **trend wymaga
  poprzedniej pozycji**, więc sam Redis sorted-set nie wystarczy — potrzebny snapshot
  pozycji (np. sprzed rozliczenia meczu). To de facto pierwszy realny konsument modułu
  `leaderboard` (§4.1) — robić razem. (M/L)
- [ ] **W4. „Widok wszystkich typów".** Tap na znajomym otwiera sheet z **jego 4 typami
  i punktami per zakład** („3:1 — 3 pt", „R. Lewandowski — 1 pt"). Dziś każdy odczyt
  predykcji jest twardo `currentUserPort.currentUserId()`. →
  `GET /api/fixtures/{id}/predictions/{userId}` + **twarda reguła widoczności**:
  tylko po locku (§7.12) i tylko dla współczłonka grupy (§7.10). Bez tego to wyciek typów
  przed meczem. **Test bezpieczeństwa obowiązkowy.** (M)

> **DECYZJA §7.10 (2026-07-28):** „znajomi" = **członkowie moich grup**, encji `friendship`
> nie budujemy. Przy kilku grupach ranking idzie z **sumy wszystkich moich grup, bez duplikatów**.
> **DECYZJA §7.12:** cudze typy widoczne **po locku** (od gwizdka), nie dopiero po rozliczeniu.

### 3.9. [W] Zakładka „Tabela" rozgrywek — ❌ · **M**
Makieta: pełna tabela ligowa (`M / Z / R / P / Pkt`), **kolorowe strefy** (Liga Mistrzów /
Liga Europy / Liga Konferencji / spadek) i legenda tie-breaków (H2H → różnica goli → gole
strzelone). W spec tekstowym standings pojawiały się tylko jako **dane pod „Formę"** — tu
są osobnym ekranem z własnym kontraktem.

- [ ] Encja + tabela `standings` (`UNIQUE(season_id, team_id)` — `CLAUDE.md` §6) + sync
  z `/standings`. DTO **już jest** (`StandingsResponseDto`). (M)
- [x] ~~`GET /api/competitions/{id}/standings`~~ **ZROBIONE** (publiczny, bieżący sezon,
  sort po grupie i pozycji; brak tabeli = **200 z pustą listą**, nie 404). Bez parametru
  `season` — front pyta o bieżący sezon, historyczne dopiszemy, gdy będzie potrzebne.
  **Tie-breaki NIE wchodzą jako dane: API-Football ich nie zwraca.** Zostają tekstem
  we froncie albo wymagają własnej tabelki reguł per rozgrywka — do decyzji, gdy ktoś
  tego zażąda.

### 3.10. [W] Zakładka „Statystyki" rozgrywek — ❌ · **M**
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

### 3.11. [W] Kontekst grup w katalogu rozgrywek — ❌ · **S**
Lista rozgrywek jest **podzielona na dwie sekcje**: „Turnieje przypisane do grup" i „Reszta
turniejów". Front nie ma dziś z czego tego zbudować: `/api/sports/{id}/competitions` jest
**publiczny i bezosobowy** (`SecurityConfig:37`), a `GroupInfo` to tylko `(id, name)` —
**nie zwraca lig grupy**.

- [x] ~~Rozszerzyć `GroupInfo` o `leagueApiIds`~~ **ZROBIONE** (dane są w `group_leagues`, `GroupsApi` już
  je czyta w `groupsForUserAndLeague`) **albo** dodać `GET /api/me/competitions`
  z flagą `inMyGroups`. **Rekomendacja: to pierwsze** — jeden request więcej niż dziś,
  zero nowej ścieżki, katalog zostaje publiczny i cache'owalny. (S)

### 3.12. [W] Filtry a liczniki akordeonu — 🟡 · **S** · DECYZJA PODJĘTA
Filtr (status + grupa) jest na makiecie **globalny dla całej listy**, więc licznik
„4 mecze" przy rozgrywce musi go respektować. `GET /api/competitions/counts?date=`
przyjmuje **tylko `date`** i jest publiczny (`SecurityConfig:38`) — nie zna ani usera,
ani statusu.

- [ ] **DECYZJA 2026-07-28: `counts` dostaje `status` i `groupId`.** Do zrobienia:
  parametry na `CompetitionController.counts`, filtrowanie po typach usera i grupach,
  **zdjęcie `/api/competitions/counts` z publicznych w `SecurityConfig`** + aktualizacja
  `SecurityRulesTest` (dziś asertuje 200 bez tokenu → ma być 401). Powiązane z §3.6. (S/M)

---

## 4. Moduły wspierające (spoza „Typowania", z `CLAUDE.md` §10)

### 4.1. Leaderboardy na Redis — ❌ pusta zaślepka · **L**
`leaderboard` = tylko `package-info` (0 klas). `User.points` + `UserPointsRecalculatedEvent`
**już produkują dane, których nikt nie konsumuje**.
- [ ] Listener `UserPointsRecalculatedEvent` → Redis sorted sets (global + per grupa). (M)
- [ ] Endpointy rankingów (global/grupa), paginacja/okna. (M)
- [ ] Materializacja punktów grupowych (dziś liczone na odczyt — `CLAUDE.md` §5). (M)

### 4.2. Powiadomienia + FCM — ❌ pusta zaślepka · **L**
`notifications` = tylko `package-info` (0 klas).
- [ ] Rejestr device-tokenów (tabela + endpoint). (M)
- [ ] Push na zdarzenia (rozliczenie meczu, deadline typu) via FCM. (M)
- [ ] Maskowanie PII/tokenów w logach (`CLAUDE.md` §8). (S)

### 4.3. Grupy — tworzenie / dołączanie — ❌ (zakres sąsiedni) · **M**
`CLAUDE.md` §10b: grupy to dziś **minimalny read-model** (bez tworzenia/dołączania);
membership zasila `dev/seed-dev-groups.sql`. „Ten typ liczy się w grupach" (spec §3.3)
działa tylko dla ręcznie zaseedowanych grup.
- [ ] `POST /api/groups` (tworzenie, owner), `POST /api/groups/{id}/join`, zarządzanie
  ligami grupy i rulesetem. (M) *(uwaga: „Grupy" to osobny dokument spec — potwierdzić zakres).*

---

## 5. Bugi/uwagi frontowe dotykające backendu (spec §11)

- [ ] **§11.4 — „nie wytypowano + rozstrzygnięty" na liście.** Zweryfikować, że filtr
  `RESOLVED` w `PredictionQueryService.competitionFixtures` zwraca mecze zakończone,
  których user **nigdy nie otworzył** (dziś `matches(RESOLVED)` = `over`, `summary=null` →
  wygląda OK, ale **brak testu** tego przypadku). (S)
- [ ] **§11.6 — filtr „Grupa".** Backend dostarcza `GET /api/me/groups` ✅; to bug frontu
  (pokazuje statusy zamiast grup). Potwierdzić kontrakt i zamknąć. (S)
- [ ] **§11.7 — nazewnictwo licznika** per sport (patrz 3.6). (S)
- [ ] **§11.8 (decyzja) — liga z 0 zdarzeń w danym dniu:** wyszarzyć czy ukryć? Wpływa na
  kształt odpowiedzi liczników. (decyzja)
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
- [ ] **Z8. Empty-state jako kontrakt, nie 404.** Makiety mają wprost: „Statystyki pojawią
  się, gdy mecz zostanie rozpoczęty" i „Składy będą dostępne na godzinę przed rozpoczęciem
  meczu". → endpointy §3.3/§3.4 mają zwracać **200 z pustą treścią + `availableFrom`**,
  nie 404. Ustalić to **przed** implementacją tych pionowych. (—)

---

## 6. Dług techniczny i bezpieczeństwo (z `review.md` — PRZED produkcją)

Pełny opis i lokalizacje w `review.md`. Priorytet do domknięcia niezależnie od funkcji:

- 🟡 **K1** — rate-limit `/api/auth/**` **ZROBIONY** (`AuthRateLimitFilter`, Redis, commit
  `72aed6c`). Zostaje: **ujednolicenie komunikatu konfliktu** (anty-enumeracja kont). (S)
- [x] **K3** — ~~konfiguracja CORS~~ **ZROBIONA** (`SecurityConfig.corsConfigurationSource`,
  whitelist z `CORS_ALLOWED_ORIGINS`, commit `b10ac64`).
- [ ] **K2** — wyścig lost-update na `User.points` (przeliczanie w listenerze `users` /
  serializacja per user). (M)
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
- [ ] **D4** — refresh token w body vs `HttpOnly` cookie dla web (decyzja + ew. impl). (S/M)
- [ ] **D2** — nieznany kod statusu cicho → `UPCOMING` + regresja statusu (log WARN + guard
  na `finishedAnnouncedAt`). (S)
- [x] **T9** — ~~`@Version` na `Fixture`~~ **ZROBIONE**: `V6__fixtures_optimistic_lock.sql`
  (`version BIGINT NOT NULL DEFAULT 0`) + `@Version` w encji. `LiveFixtureSyncService`
  i `FixtureWindowSyncService` łapią `OptimisticLockingFailureException` **per mecz**
  (WARN + skip, następny przebieg naprawia) — bez tego jeden konflikt zabijał całą partię.
  Test: `LiveFixtureSyncServiceTest`.
- [ ] **T15** — bezpieczny catch-all w handlerach `predictions`/`football`. (S)
- [ ] **T3/T5** — utwardzić actuator/swagger na prodzie (profil/env). (S)
- 🟡 **Testy** — luki z `review.md`. **Domknięte:** `ApiFootballClient` (429/5xx/`errors`
  w ciele/paginacja) → `ApiFootballClientTest`; `LiveFixtureSyncService` → `LiveFixtureSyncServiceTest`.
  **Zostaje:** `FixtureWindowSyncService`/`ReferenceSync*`, wyścig scoringu (K2), web-auth
  (MockMvc `AuthController`), regresja statusu zakończonego meczu (fallback `fromShort` jest
  już pokryty w `FixtureStatusTest`). (M)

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
`./gradlew test` zielony (w tym `ApplicationModules.verify()` i `contextLoads` na
Testcontainers) · nowy schemat = **nowa** migracja `V6+` (nie edytujemy zaaplikowanych;
wyjątek z `CLAUDE.md` §7a dotyczył tylko `V2` w trakcie prac nad auth) · **zero komentarzy
w kodzie**, teksty w kodzie po angielsku (`CLAUDE.md` §12) · nowy endpoint = adnotacje
springdoc + request w `http/` · po kroku: odhaczenie tutaj + aktualizacja `CLAUDE.md`
(§10/§10b).

---

### ETAP 0 — Decyzje (blokują kształt kodu, nie kod) · **0,5 dnia**

- [ ] **0.1.** Potwierdzić z produktem/projektantem: **§7.11** (czy 4 zakłady meczowe są
  niezależne → Z1), **§7.9** (zakres % — globalny czy grupowy → W1), **§7.10** („znajomi”
  = członkowie grup? → W3/W4), **§7.12** (kiedy widać cudze typy), **§7.13** (ile rynków
  długoterminowych w MVP: 4 czy 6).
- [ ] **0.2.** Decyzja techniczna **§7.1**: `SeasonMarketType` jako nowy enum czy poszerzenie
  `BetType`. Nie blokuje etapów 1–4, ale blokuje `V*` pod rynki sezonowe.

> Etapy 1–2 można zacząć **bez** 0.2. Bez **0.1/§7.11** nie ruszaj kroku 1.7.

---

### ETAP 1 — Szlif kontraktu · **1–2 dni** · zero nowych tabel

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

### ETAP 2 — Fundament danych pod wszystkie kolejne ekrany · **4–6 dni**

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

### ETAP 3 — Pionowe ekranu meczu · **5–8 dni**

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

### ETAP 4 — Warstwa społeczna (§3.8) + leaderboardy (§4.1) · **6–10 dni**

Robić **razem** — W3 to pierwszy realny konsument `leaderboard`, dziś pustego modułu.

- [ ] **4.1. W1** — rozkład popularności typów (agregat po `user_predictions`, cache
  w Redis, invalidacja przy locku i przy rozliczeniu).
- [ ] **4.2. W2** — prowizoryczny stan rynków na meczu live z `resultSnapshot`.
  **Nie dotykać `ScoringService`** — rozliczenie dalej wyłącznie na `FINISHED`.
- [ ] **4.3. `§4.1`** — listener `UserPointsRecalculatedEvent` → Redis sorted sets
  (global + per grupa) + endpointy rankingów. Przy okazji **K2** (wyścig lost-update
  na `User.points`).
- [ ] **4.4. W3** — `GET /api/fixtures/{id}/ranking` + **snapshot poprzedniej pozycji**
  pod strzałki trendu (sam sorted-set nie wystarczy).
- [ ] **4.5. W4** — `GET /api/fixtures/{id}/predictions/{userId}` + reguła widoczności
  (po locku, tylko współczłonek grupy). **Test bezpieczeństwa jest tu obowiązkowy** —
  to jedyny endpoint w projekcie ujawniający cudze dane.

---

### ETAP 5 — Rynki długoterminowe (§3.1) · **L**

Po decyzjach 0.2 i §7.13. Kandydaci i rozstrzyganie „auto” jadą z danych z etapu 2
(`standings` → zwycięzca/spadkowicz, `player_statistics` → gole/asysty/czyste konta),
więc **wcześniej się nie opłaca**. Wraz z tym: `Z5` (`MATCH_BET_TOTAL`), `§3.6`
(`marketCount`), wygaszanie typów niedostępnych w pucharach.

---

### ETAP 6 — Reszta · po ustaleniu zakresu

Powiadomienia + FCM (§4.2), CRUD grup (§4.3), kalendarz (§3.7), pozostały dług z §6
(`D2`, `T9`, `T15`, `T3/T5`, luki testowe).

---

### Ścieżka krytyczna w jednym zdaniu

**0 (decyzje) → 1 (szlif kontraktu) → 2.1 (paginacja) → 2.2–2.5 (standings +
player_statistics) → 3 (pionowe meczu) → 4 (społeczność + leaderboardy) → 5 (rynki
sezonowe) → 6.**

---

*Podstawa: `CLAUDE.md`, `typowanie_opis_techniczny.md`, `review.md`, **`widoki.pdf`**
(przegląd makiet 2026-07-26) oraz cross-reference z kodem (`src/main/java`, `V1–V5`).
Statusy odzwierciedlają stan repo na dziś; przy każdej domkniętej pozycji aktualizować ten
plik i `CLAUDE.md` (§12). Pozycje `[W]` pochodzą wyłącznie z makiet i **nie mają
odpowiednika w spec tekstowym** — przy rozbieżności spec vs makieta dopytać, nie zgadywać.*

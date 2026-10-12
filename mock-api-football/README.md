# mock-api-football

Lokalny mock **API-Football v3** (https://v3.football.api-sports.io) do developmentu
i testów bez płatnego klucza. Zero zależności (czysty Node ≥ 20), bez bazy danych.

## Jak to działa

Mock nie przechowuje żadnego stanu — **cały świat jest deterministyczną funkcją
`(seed, czas)`**. Każde ID meczu koduje ligę i okno czasowe, a wynik, wydarzenia,
składy i statystyki są generowane z PRNG zasianego ID-kiem. Konsekwencje:

- **nieskończona, spójna historia** — mecze istnieją od 1 stycznia poprzedniego roku
  (sezon = rok kalendarzowy; dostępne sezony: poprzedni i bieżący rok),
- **zawsze ~2 mecze live** — każda liga gra mecz co `MOCK_CYCLE_MINUTES` (domyślnie
  120 min; 105 min „trwa mecz", 15 min przerwy między meczami; ligi są przesunięte
  o pół cyklu, więc prawie zawsze trwają 2 mecze naraz),
- **mecz progresuje w czasie rzeczywistym** — kolejne wywołania `/fixtures?live=all`
  i `/fixtures/events` pokazują rosnącą minutę i przybywające gole; wynik live,
  eventy, statystyki i tabela są ze sobą w 100% spójne,
- **pełna powtarzalność** — te same odpowiedzi po restarcie (przy tym samym seedzie
  i tym samym czasie zapytania), kursy też są deterministyczne.

Świat: 2 kraje (Testland, Mockovia) → 2 ligi (**1001** Testland Super League,
**1002** Mockovia Premier Division) → po 10 drużyn (ID **1101–1110** i **1201–1210**)
→ po 22 zawodników (ID `teamId * 100 + 1..22`), trenerzy (`teamId * 100 + 99`),
stadiony (`teamId + 800`), pseudo-transfery, kontuzje, trofea.

Do tego dwa turnieje (kraj „World”, typ `Cup`), po 16 drużyn wziętych z obu lig. Edycja to rok
kalendarzowy, a rundy są rozłożone na cały rok, więc co miesiąc coś się dzieje:

- **1003 Mock Cup** — *Round of 16* (marzec), *Quarter-finals* (czerwiec), *Semi-finals* (październik),
  *Final* (grudzień). Bez tabeli (`coverage.standings = false`, `/standings` zwraca pustą listę).
- **1004 Mock Champions League** — 4 kolejki *League Stage* (luty–maj) z tabelą i opisami stref,
  *Knockout Round Play-offs* (miejsca 5–12, lipiec), ćwierćfinały (miejsca 1–4 kontra zwycięzcy baraży,
  wrzesień), półfinały (listopad) i finał (grudzień). Backend musi mieć 1004 w `KNOCKOUT_LEAGUE_IDS`.

Mecz następnej rundy pojawia się w `/fixtures` dopiero, gdy skończy się cała poprzednia runda. Remis
w meczu pucharowym idzie przez przerwę (`BT`, minuta 90), dogrywkę (`ET`), przerwę (`BT`, 105), a przy
dalszym remisie przez przerwę (`BT`, 120) i karne (`P`) — kończy się `AET` albo `PEN`, z wynikiem po
90 minutach w `score.fulltime`, golami dogrywki w `score.extratime` i serią w `score.penalty`. Strzały
z serii są zdarzeniami z `comments: "Penalty Shootout"`.

## Uruchomienie

```
docker compose up -d football-mock      # z korzenia repo; port hosta 8090
```

albo bez Dockera:

```
cd mock-api-football
node src/server.js                          # PORT=8080 domyślnie
```

Szybki test:

```
curl -H "x-apisports-key: dev" "http://localhost:8090/fixtures?live=all"
```

## Podpięcie backendu

W `.env` (serwis `app` w composie czyta te zmienne):

```
API_FOOTBALL_BASE_URL=http://football-mock:8080
API_FOOTBALL_KEY=mock-local-key
```

Backend uruchamiany z hosta (bootRun): `API_FOOTBALL_BASE_URL=http://localhost:8090`.

## Konfiguracja (env)

| Zmienna | Domyślnie | Opis |
|---|---|---|
| `PORT` | `8080` | port HTTP |
| `MOCK_SEED` | `42` | seed świata — zmiana przetasowuje wyniki/kursy |
| `MOCK_CYCLE_MINUTES` | `120` | długość cyklu meczowego; mniejsza wartość = szybsze mecze (fazy 45/15/45 min skalują się), np. `30` → cały mecz w ~26 min |
| `MOCK_REQUIRE_KEY` | `true` | wymagaj nagłówka `x-apisports-key` (jak realne API: brak klucza → 200 z `errors.token`) |
| `MOCK_DAILY_LIMIT` | `75000` | pula dzienna: po jej przekroczeniu **realne 429** |
| `MOCK_MINUTE_LIMIT` | `450` | pula minutowa: po jej przekroczeniu **realne 429** |
| `MOCK_CHAOS` | `false` | wpuszcza do świata rzeczy, które psują dzień: odwołania, mecze bez wyniku i cofnięte gole |

Wartość nieliczbowa którejkolwiek z liczbowych zmiennych **nie wygasza świata** — mock loguje
ostrzeżenie i bierze wartość domyślną. (Kiedyś `MOCK_CYCLE_MINUTES=two` dawało `NaN`, przez co
`/fixtures` zwracało zero wyników na zawsze, a `/healthz` dalej mówił `ok`.)

### Chaos — ścieżki, których inaczej nie uruchomisz

`MOCK_CHAOS=true` sprawia, że część meczów (deterministycznie, z seeda — ten sam mecz zawsze
dostaje ten sam los) zachowuje się nieprzyjemnie:

- **~4% odwołanych** (`CANC` od gwizdka) → `FixtureCancelledEvent`, typy na `VOID`,
- **~3% kończy się bez wyniku** (`AWD`, gole `null`) → ścieżka „FINISHED bez wyniku" z §5,
  ta, dla której `MatchResult` trzyma `Integer` zamiast `int`,
- **~5% traci gola 20 minut po gwizdku** (gol znika też z timeline'u) → korekta wyniku w dół,
  czyli strażnik z §7c „gol tylko gdy suma **wzrosła**".

Domyślnie wyłączone, żeby demo było spokojne. Przy `false` świat wygląda dokładnie jak wcześniej.

### Testowanie limitów

Oba limity są **egzekwowane**, nie tylko raportowane w nagłówkach:

- `MOCK_MINUTE_LIMIT=3` → czwarte zapytanie w tej samej minucie dostaje 429,
- `MOCK_DAILY_LIMIT=100` → **odwzorowuje realny darmowy plan**; przydatne, żeby zobaczyć, jak
  aplikacja zachowuje się po wyczerpaniu puli. Uwaga: przy tej wartości dev umiera po kilku
  minutach, bo sam poll meczów na żywo to ~1440 zapytań dziennie. Dlatego domyślne 75000.

Specjalny klucz **`x-apisports-key: force-429`** wymusza 429 bez czekania na wyczerpanie puli.

**`/status` nie zużywa puli dziennej** — jak w realnym API, więc nadaje się na health-check.

## Zaimplementowane endpointy

`/status`, `/timezone`, `/countries`, `/leagues`, `/leagues/seasons`, `/teams`,
`/teams/countries`, `/teams/statistics`, `/teams/seasons`, `/venues`, `/standings`,
`/fixtures` (id, ids, live, date, league, season, team, last, next, from/to, round,
status), `/fixtures/rounds`, `/fixtures/headtohead`, `/fixtures/events`,
`/fixtures/lineups`, `/fixtures/statistics`, `/fixtures/players`, `/players`,
`/players/seasons`, `/players/squads`, `/players/profiles`, `/players/teams`,
`/players/topscorers`, `/players/topassists`, `/players/topyellowcards`,
`/players/topredcards`, `/predictions`, `/coachs`, `/transfers`, `/trophies`,
`/injuries`, `/sidelined`, `/odds`, `/odds/live`, `/odds/live/bets`, `/odds/mapping`,
`/odds/bookmakers`, `/odds/bets`.

Wszystkie odpowiedzi w kopercie `{get, parameters, errors, results, paging, response}`
+ nagłówki `x-ratelimit-*` — zgodnie z realnym API.

## Świadome uproszczenia

- parametr `timezone` jest ignorowany — wszystko w UTC (`+00:00`),
- gęstość terminarza jest nierealistyczna (mecz ligi co 2 h, ~12 meczów/dzień/ligę) —
  to celowe: zawsze jest co typować, co oglądać live i co rozliczać,
- statusy meczów ligowych tylko `NS / 1H / HT / 2H / FT`, a przy `MOCK_CHAOS` dochodzą `CANC` i `AWD`
  (bez `PST`; `BT`, `ET`, `P`, `AET` i `PEN` mają tylko mecze pucharowe turniejów),
- kursy: 3 bukmacherów (Bet365=8, Unibet=16, 1xBet=11) × 3 rynki (Match Winner=1,
  Goals Over/Under=2.5=5, Both Teams Score=8),
- składy wyjściowe są stałe per drużyna (zmienne są zmiany w trakcie meczu),
- brak paginacji tam, gdzie realne API jej nie wymusza; paginowane: `/players` (20),
  `/players/profiles` (50), `/odds` (10), `/odds/mapping` (100).
  `/fixtures` i `/leagues` z parametrem `page` odpowiadają jak dostawca: HTTP 200
  z `errors: {"page": "The Page field do not exist."}` i pustą listą.

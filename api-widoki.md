# api-widoki.md — kontrakt API wyprowadzony z makiet

> **Co to jest.** Mapa **ekran z `widoki.pdf` → endpoint → kształt odpowiedzi**, plus lista
> tego, czego backend jeszcze nie ma. Powstało z przejrzenia całej planszy Figmy
> (1 strona 9882×20331 pt, **43 ramki ekranów**, flow „Typowanie meczu" + „Typowanie
> długoterminowe") i cross-referencji z kodem (2026-08-01).

**Relacja do pozostałych plików — nie duplikuj, nie rozjeżdżaj:**

| Pytanie | Plik |
|---|---|
| **Czego front oczekuje od API, ekran po ekranie** | **ten plik** |
| Jak budujemy (architektura, konwencje, decyzje) | `CLAUDE.md` |
| Co zostało do zbudowania i w jakiej kolejności | `todo.md` §8 |
| Źródło graficzne | `widoki.pdf` |
| Spec tekstowy frontu (**starszy** niż makiety) | `typowanie_opis_techniczny.md` |

Ten plik **nie prowadzi statusów projektu** — kolumna „stan" jest tu tylko po to, żeby agent
wiedział, czy pisze kod od zera, czy dokłada pole. Odhaczanie robisz w `todo.md`.

**Legenda stanu:** ✅ jest w kodzie · 🟡 jest, ale nie pokrywa makiety · ❌ nie ma
**Legenda auth:** 🌐 publiczny · 🔒 authenticated (reguła `CLAUDE.md` §7: chronione ⇔ dotyka kontekstu usera)

**Uwaga o czytaniu `widoki.pdf`:** harness raportuje „118 stron" — to nieprawda, plansza ma
**jedną stronę**. Czytaj przez render PyMuPDF (`page.get_pixmap(clip=...)`), nie przez `Read pages:`.

---

## 1. Mapa ekranów

Nawigacja główna ma 4 zakładki: **Typy / Grupy / Ranking / Profil**. Makiety pokrywają
**wyłącznie „Typy"**. Grupy, Ranking (globalny) i Profil **nie mają widoków** — ich zakres jest
nieznany i tu go nie wyceniamy.

| # | Ekran / sheet | Endpointy | Stan |
|---|---|---|:--:|
| 1 | Lista rozgrywek, zakładka **Mecze** | `K1`, `K2`, `K3`, `K5` | ✅ |
| 2 | Akordeon rozwinięty — karty meczów | `L1` | ✅ |
| 3 | Sheet **Wybierz rozgrywkę** (sport picker) | `K1` | ✅ |
| 4 | Sheet **Filtruj** (status + grupa) | `K5` + parametry `L1`/`K3` | ✅ |
| 5 | Sheet **Kalendarz** (siatka miesiąca) | `K4` | ✅ |
| 6 | Ekran meczu → **Typowanie** (przed lockiem) | `M1`, `M3`, `M2`, `M8` | ✅ |
| 7 | Sheet **Wybierz piłkarza** (strzelec / asysta) | `M8` | ✅ |
| 8 | Ekran meczu → **Typowanie** (po locku: live / rozliczony / odwołany) | `M4`, `S1`, `S2` | ✅ |
| 9 | Sekcja **Ranking meczu** | `S3` | ✅ |
| 10 | Sheet **Widok wszystkich typów** (porównanie 2 graczy) | `S4` | ✅ |
| 11 | Ekran meczu → **Statystyki** | `M5`, `M6` | ✅ |
| 12 | Ekran meczu → **Forma** | `M7` | ✅ |
| 13 | Ekran meczu → **Składy** | `M9` | ✅ |
| 14 | Lista rozgrywek, zakładka **Długoterminowe** | `R1` | ✅ |
| 15 | Ekran rozgrywek → **Typowanie** (7 rynków w lidze) | `R2`, `R3`, `R4` | ✅ |
| 16 | Sheet **Wybierz drużynę / piłkarza** (rynki sezonowe) | `T3`, `T4` | ✅ |
| 17 | Ekran rozgrywek → **Tabela** | `T1` | ✅ |
| 18 | Ekran rozgrywek → **Statystyki** (4× top 5) | `T2` | ✅ |

---

## 2. Reguły przekrojowe

Obowiązują **każdy** endpoint z tego pliku. Złamanie którejś to bug, nie „inna interpretacja".

- **R-1. Lock = gwizdek.** `lockTime == kickoff`. Przed lockiem user widzi wyłącznie swoje typy;
  od locku odsłaniają się: rozkład % (`S1`), ranking meczu (`S3`), cudze typy (`S4`).
  Decyzja `todo.md` §7.12 — po locku nikt nie skopiuje cudzego typu, więc to bezpieczne.
- **R-2. Empty-state to 200, nigdy 404.** Makiety mają wprost napisane: „Statystyki pojawią się,
  gdy mecz zostanie rozpoczęty", „Składy będą dostępne na godzinę przed rozpoczęciem meczu".
  Kontrakt: `{ available: false, availableFrom: <ISO>, ...puste }`.
- **R-3. Brak danej to `null`, nie `0`.** Front ukrywa wiersz. Dotyczy w szczególności `xG`
  (API-Football podaje tylko w części rozgrywek, mock nigdy).
- **R-4. Odliczanie liczy front.** Backend zwraca `lockTime`/`deadline` (ISO-8601); czerwona
  plakietka „🕐 10 min" i „Do 30.01" to formatowanie po stronie klienta. Nie dokładaj `minutesLeft`.
- **R-5. Nowy endpoint = 4 rzeczy naraz:** adnotacje springdoc + reguła w `SecurityConfig`
  + wpis w `SecurityRulesTest` + request w `http/typing.http`. Bez wpisu w `SecurityConfig`
  endpoint wpada w `anyRequest().authenticated()`.
- **R-6. Pułapka matcherów.** `/api/fixtures/*` łapie **dokładnie jeden segment**. Działa to
  w obie strony i obie kosztują:
  - **2+ segmentów wpada w `authenticated()`** — wszystko z §Społeczność
    (`/predictions/distribution`, `/ranking`, `/predictions/compare/{userId}`) **musi** dostać
    własny matcher, inaczej odpadnie mimo `permitAll` obok.
  - **1 segment wpada w `permitAll`** — i to jest wariant groźniejszy, bo cichy.
    `GET /api/fixtures/days` (`K4`, user-scoped 🔒) łapie się w `permitAll` na `/api/fixtures/*`
    i **stałby się publiczny bez jednego ostrzeżenia**; routing zadziała normalnie, bo literał
    wygrywa z szablonem `{id}`. Albo własny matcher **przed** tamtą linią, albo ścieżka
    `/api/me/fixtures/days`. W obu wypadkach test 401 w `SecurityRulesTest` jest obowiązkowy.
- **R-7. Scoring wyłącznie na `FINISHED`.** Marker live (`S2`) to warstwa **odczytu**
  (`FootballApi.resultSnapshot`), nie rozliczenie. Nie ruszaj `ScoringService` (`CLAUDE.md` §5).

---

## 3. Katalog — Katalog i listy

### `K1` — Sporty i rozgrywki 🌐 ✅

```
GET /api/sports                     → List<SportView>
GET /api/sports/{id}/competitions   → List<CompetitionInfo>
```

Zasila nagłówek („Piłka nożna" jako przycisk sportu) i całą listę rozgrywek.
`CompetitionInfo` ma już `seasonYear` + `seasonLabel` → karta „Hiszpania · Sezon 26/27". ✅

Sheet „Wybierz rozgrywkę" pokazuje **listę pogrupowaną**: sporty płaskie (Piłka nożna,
Koszykówka, Siatkówka, F1, Tenis, Sporty walki) + **nagłówek „E-sport"** z dziećmi
(League of legends, Fortnite, Valorant, Counter Strike 2, Dota 2). Kontrakt to **pokrywa**:
`SportView` ma `category` (`sport`/`esport`), `available` i `order`, więc front narysuje
sekcję i wyszarzy niedostępne. Brakuje wyłącznie **danych** — `SportController.SPORTS` to
lista jednoelementowa (`football`, `available = true`). Dopisanie pozostałych sportów to
zmiana jednej stałej, nie zmiana API. **Nie jest to blokada MVP.**

### `K2` — Podział listy na „Turnieje przypisane do grup" / „Reszta turniejów" 🔒 ✅

```
GET /api/me/groups → List<GroupInfo>
    { id, name, leagueApiIds, owner, memberCount, memberPreview[≤3], myRank }
```

Front sumuje `leagueApiIds` ze wszystkich moich grup i tym dzieli katalog z `K1`.
Katalog zostaje publiczny i cache'owalny — świadomie, jeden request więcej zamiast nowej ścieżki.

Cztery ostatnie pola należą do **karty grupy**, nie do tego podziału (dodane 2026-09-07):
`memberCount` to całe „6 członków", `memberPreview` to najwyżej trzy awatary (najstarsi stażem,
kolejność stabilna, `avatar` bywa `null` i wtedy karta robi inicjał z `login`), a `myRank` to
„1. miejsce w grupie" — liczone **tym samym porządkiem** co `GET /api/leaderboard?groupId=`, więc
karta i tabela grupy nie mogą się rozjechać. `myRank` jest `null`, dopóki w grupie nikt nie zdobył
punktu; wtedy karta rysuje kreskę zamiast pozycji. Uzasadnienie kierunku zależności:
`CLAUDE.md` §11, „Rozstrzygnięte 2026-09-07".

### `K3` — Licznik „4 mecze" przy rozgrywce 🔒 ✅

```
GET /api/competitions/counts?date=YYYY-MM-DD&status=&groupId= → List<CompetitionDayCount>
```

Filtr na makiecie jest **globalny dla całej listy**, więc licznik go respektuje: `status`
i `groupId` są te same co w `L1`, a nagłówek akordeonu zgadza się z tym, co akordeon rozwija.

Dwie własności, na które trzeba uważać przy zmianach:

- **Endpoint nie jest już publiczny.** Zna typy usera i jego grupy, więc mieszka
  w module `predictions` (nie `football` — ten zależy wyłącznie od `shared` i nie odfiltruje
  niczego po typach). To ta sama droga, którą wcześniej przeszło `/api/competitions/{id}/fixtures`.
- **Rozgrywka bez pasującego meczu wypada z odpowiedzi**, nie wraca z `matchCount: 0`.
  Zachowuje to dotychczasową semantykę i zostawia otwarte pytanie „wyszarzyć czy ukryć"
  (§10, pytanie 5) po stronie frontu — front dostaje brak wiersza i decyduje sam.

W zakładce **Długoterminowe** ten sam wiersz pokazuje licznik rynków, nie meczów → `marketCount`
dochodzi razem z ETAP-em 5 (patrz `R1`); dziś byłoby to pole na stałe zerowe.

### `K4` — Kalendarz (podświetlanie dni ze spotkaniami) 🔒 ✅

**DECYZJA 2026-08-01: zakres globalny**, nie per rozgrywka — sheet otwiera się nad listą
wszystkich rozgrywek, więc wariant `GET /api/competitions/{id}/fixtures/days` z `todo.md` §3.7
kazałby frontowi zbierać dni z N rozgrywek i sumować je samemu.

```
GET /api/me/fixtures/days?month=YYYY-MM&status=&groupId= → { month, days: [ "2026-01-03", ... ] }
```

**Ścieżka to `/api/me/...`, nie `/api/fixtures/days`** — wariant jednosegmentowy wpadał
w `permitAll` na `/api/fixtures/*` (R-6) i stałby się publiczny po cichu. Prefiks `/api/me`
jest bezpieczny **z konstrukcji**, a nie dlatego, że ktoś pamiętał o kolejności matcherów;
przy okazji ustawia się w jeden rząd z `/api/me/groups` i `/api/me/season-markets`.

Sheet „Kalendarz" rysuje siatkę miesiąca; **dni bez zdarzeń są wyszarzone**, wybór potwierdza
„Zatwierdź". Bez tego front musiałby wołać listę 31 razy albo nie wyszarzać nic.
`status`/`groupId` te same co w `L1` — kalendarz respektuje globalny filtr listy, więc dzień
odfiltrowany w całości ma być wyszarzony. To czyni endpoint user-scoped → 🔒.

Filtrowanie wyszło **z tego samego kodu co `K3`** — ta sama pętla „mecze → typy usera →
`matches(filter, …)`", puszczona po miesiącu zamiast po dniu.

**Dzień liczy się w strefie `app.display-zone`, nie w UTC.** Mecz o 23:30 UTC to w Warszawie
już następny dzień — kalendarz musi wyszarzać te same dni, które lista pokazuje jako pełne,
więc obie rzeczy biorą `matchDay` wyliczone raz w module `football` (który jako jedyny zna strefę).
Test pilnuje właśnie tego przypadku.

### `K5` — Sheet „Filtruj" 🔒 ✅

Makieta: sekcja **Status** (Wszystkie / Do wytypowania / Trwające / Obstawione / Rozstrzygnięte)
+ sekcja **Grupa** (nazwy moich grup: Studia, Praca, Ekipa z liceum) + „Zatwierdź".

Mapuje się **1:1** na istniejące: `FixtureFilter` = `ALL | TO_PREDICT | LIVE | PLACED | RESOLVED`
oraz `GET /api/me/groups`. Nic nowego. Front przekazuje wybór do `L1` **i** do `K3`.

> **`PLACED` i `RESOLVED` patrzą wyłącznie na moje typy** (decyzja 2026-08-29): pierwszy pokazuje
> obstawione i jeszcze nierozstrzygnięte, drugi obstawione i już rozstrzygnięte. `RESOLVED`
> **przestał** pokazywać cudze zakończone mecze — to zakładka „Typy", a nie katalog wyników.

---

## 4. Katalog — Lista meczów

### `L1` — Karty meczów pod rozwiniętym akordeonem 🔒 ✅

```
GET /api/competitions/{id}/fixtures?date=&status=&groupId= → List<CompetitionFixture>
```

Karta z makiety = `TeamCard.code` (FCB/REA) + herb + `kickoffTime` („16:00" + „Dziś")
+ `prediction.betsPlaced`/`betsTotal` („0/4 – Obstaw") + `lockTime` (plakietka „🕐 10 min").
Wszystko jest w kontrakcie. ✅

Stany karty widoczne na makietach i ich źródło:

| Stan karty | Sygnał w odpowiedzi |
|---|---|
| „16:00 / Dziś" + „0/4 – Obstaw" | `status=scheduled`, `prediction=null` lub `betsPlaced=0` |
| „1:0 · 50'" (live) | `status=live`, `liveMinute`, `score` |
| „3:1 / Dziś" + „4/4 – 4 Trafione" | `status=finished`, `prediction.resolved=true`, `points` |
| „-:- / Odwołany" | `status=cancelled` |
| (brak makiety) „Przerwany" | `status=abandoned` — mecz przerwany, czeka do 3 dni na dokończenie, potem `cancelled` |
| „1:1 (4:5 k.)" | `score.penaltyHome`/`penaltyAway` obok `score.home`/`away` |

**Runda i karne są w karcie** (2026-09-05). `round` to napis dostawcy (`"Regular Season - 12"`,
`"Semi-finals"`, `"Final"`) — **nie parsuj go na sztywną drabinkę**, dopasowuj luźno.
`score.home`/`away` zostają **wynikiem po regulaminowym czasie**, bo na nim rozliczają się zakłady
(`CLAUDE.md` §5); karne dochodzą osobną parą i są `null`, gdy ich nie było.

**Które zakładki pokazać, mówi `CompetitionInfo`**, nie mapa zaszyta w aplikacji: `hasTable`
i `hasKnockout`. ⚠️ **Nie czytaj tego z `type`** — dostawca nazywa Ligę Mistrzów `League`.
`hasKnockout` jest `false`, dopóki drabinka nie jest rozlosowana, bo rundy poznajemy z meczów.

Do **treści pytań** służy trzecie pole: **`decidedByFinal`** (2026-09-06). Mówi „ta rozgrywka
rozstrzyga się finałem" i jest prawdziwe **od pierwszego dnia sezonu**, także zanim powstanie
jakikolwiek mecz pucharowy — czym różni się od `hasKnockout`, które opisuje stan danych, nie format.
Do treści pytania o `RUNNER_UP` **nie jest już potrzebne** (od 2026-09-06 ten rynek przychodzi tylko
tam, gdzie jest finał, więc zawsze znaczy „przegrany finalista"); przydaje się do reszty copy, która
mówi, jak rozgrywka się kończy.

### `K5` — Faza pucharowa (drabinka) 🌐 ✅

Makieta „Faza pucharowa": chipy rund, dwie kolumny kart połączone liniami, karne w nawiasach.

```
GET /api/competitions/{id}/bracket
→ { competitionId, seasonYear, seasonLabel,
    rounds: [ { code: "ROUND_OF_32|…|FINAL|OTHER", label: "Round of 32", order: 0,
                ties: [ { id, home: TeamInfo, away: TeamInfo,
                          scoreHome, scoreAway, penaltyHome, penaltyAway, winnerTeamApiId,
                          legs: [ { fixtureId, homeTeamApiId, awayTeamApiId, kickoffTime, status,
                                    goalsHome, goalsAway, penaltyHome, penaltyAway } ],
                          feeders: [tieId, tieId] } ] } ] }
```

Zakładkę pokazujesz, gdy `CompetitionInfo.hasKnockout` (§4). Cała drabinka wraca **naraz** — to
kilkadziesiąt meczów, nie ma czego stronicować.

- **`code` zamiast napisu.** Chipy renderujesz ze swoich stringów, tak samo jak teksty pushy —
  backend nie oddaje polskiego (`CLAUDE.md` §12). `OTHER` to wczesne rundy pucharu krajowego
  („1st Round"), których nie da się nazwać żadnym kodem; dla nich pokaż `label`.
- **`order` jest chronologiczny, nie z nazwy** — inaczej „1st Round" nie miałby gdzie się znaleźć.
  Sortuj po nim, nie po `code`.
- **`scoreHome`/`scoreAway` to suma dwumeczu, policzona po stronie serwera** i zapisana z punktu
  widzenia `home` **pierwszego** meczu. Nie sumuj sam: rewanż jest grany na odwrót, więc dodanie
  kolumn daje wynik na opak. `null`, dopóki żaden mecz nie ma wyniku; po pierwszym meczu to suma
  bieżąca.
- **`winnerTeamApiId` mówi, kto przeszedł, i tylko on.** Suma nie wystarcza — 2:2 w dwumeczu
  rozstrzygają karne. Przy jednym meczu bierzemy flagę dostawcy (więc dogrywka i karne są już
  uwzględnione), przy dwumeczu wyższą sumę, a przy remisie karne z meczu rewanżowego. Zasady bramek
  na wyjeździe **nie stosujemy** (zniesiona w 2021). `null` = jeszcze nie wiadomo.
- **`legs` zachowuje własne strony każdego meczu** (`homeTeamApiId`/`awayTeamApiId`), bo z karty
  wchodzi się na ekran meczu, a tam gospodarz ma znaczenie. Jeden element = mecz jednorazowy.
- **`feeders` to identyfikatory par poprzedniej rundy**, czyli linie do narysowania. ⚠️ Zawsze
  **wsteczne**: puchar krajowy losuje pary przed każdą rundą, więc drzewo nie istnieje z góry.
  Runda nierozlosowana nie ma meczów i po prostu **nie ma jej w odpowiedzi** — prawa kolumna jest
  wtedy pusta i to jest poprawny stan ekranu, nie błąd.
- **Faza ligowa nie jest częścią drabinki.** W Lidze Mistrzów wracają wyłącznie rundy pucharowe;
  „League Stage", „Group A" i „Regular Season" są odrzucane, inaczej drabinka zaczynałaby się od
  ośmiu kolejek tabeli.

⚠️ **Historii sezonów nie ma.** Wraca wyłącznie sezon bieżący — synchronizujemy tylko jego.
Napis „Sezon 25/26" na makiecie przy nagłówku „Sezon 26/27" to pomyłka (potwierdzone), nie selektor.

---

## 5. Katalog — Ekran meczu

Zakładki na makiecie: **Typowanie · Statystyki · Forma · Składy**
(część ramek pokazuje 3 zakładki bez „Składy" — to starszy wariant).

### `M1` — Szczegół meczu 🌐 ✅
```
GET /api/fixtures/{id} → FixtureDetailView
```
Nagłówek „Spotkanie": kody drużyn, herby, wynik/godzina, minuta live, `lockTime`.

### `M2` — Zapis typu 🔒 ✅
```
PUT /api/fixtures/{id}/prediction
body: { homeGoals?, awayGoals?, scorerPlayerId?, assistPlayerId?, cardsBucket? }
→ PredictionSummary { fixtureId, betsPlaced, betsTotal, exactScoreLabel, resolved, points }
```
Przycisk „Zapisz typy" zapisuje **wszystkie 4 zakłady naraz** — kontrakt to pokrywa.
Zakłady są **niezależne**: `homeGoals`/`awayGoals` oba naraz albo żadne (400), minimum jeden
z czterech (400). Pusty `{}` **nie kasuje** typu. Błędy: 404 / 409 (locked) / 422 (gracz spoza kadr).

### `M3` — Mój typ 🔒 ✅
```
GET /api/fixtures/{id}/my-prediction → MyPrediction { locked, exactScore, scorerPlayerId, assistPlayerId, cardsBucket, groups }
```
Zasila podpisy „3:1 – Obstawiono", „R. Lewandowski – Obstawiono", „Brak kartek – Obstawiono"
oraz licznik „4/4 – Obstawione" w nagłówku.

### `M4` — Rozstrzygnięcie 🔒 ✅
```
GET /api/fixtures/{id}/prediction/result → PredictionResultView
```
Zasila „3:1 – Trafiony" / „– Nietrafiony" / „– Odwołany" i nagłówek „4/4 – 4 Trafione".
`BetResult.outcome` + `result` rozróżniają `MISS` od `VOID` — to jest to, czego wymaga
osobny ekran meczu odwołanego. ✅ `PlayerRef { id, name }` daje „R. Lewandowski" zamiast id.
`ActualScore` niesie też `penaltyHome`/`penaltyAway` (2026-09-06), `null` gdy karnych nie było:
zakłady rozliczają się wynikiem regulaminowym (`CLAUDE.md` §5), ale karta po dwumeczu nie może
pokazać 1:1 bez słowa o tym, kto awansował.

### `M5` — Statystyki meczu 🌐 ✅
```
GET /api/fixtures/{id}/stats → FixtureStatistics
```
Sekcja „Podsumowanie meczu". Wiersze z makiety: Posiadanie, xG, **Sytuacje bramkowe**, Strzały,
Strzały celne, Interwencje bramkarza, Rzuty rożne, Faule, Żółte kartki, Czerwone kartki, Spalone.

> **„Sytuacje bramkowe" wypada z projektu** (decyzja `todo.md` §7.15) — API-Football nie ma
> „big chances" i nie ma czym tego zastąpić. **Do naniesienia w Figmie**, backend nic nie robi.

### `M6` — Przebieg meczu (timeline) 🌐 ✅
```
GET /api/fixtures/{id}/events → List<FixtureEventInfo>
```
„Start meczu / gol 12' z asystą / żółta kartka 14' / zmiana 34' (Za: …) / Start drugiej połowy".

### `M7` — Forma 🌐 ✅
```
GET /api/fixtures/{id}/form?competition= → FixtureForm
```
Jedna odpowiedź na całą zakładkę, **osobnego `/h2h` nie ma**:
- „Ostatnie spotkania między sobą" + bilans H2H (2–1–2),
- „Ostatnie spotkania" per drużyna: `WWWWR` (najstarszy pierwszy), bilans bramkowy 19:7,
  zwycięstwa z rzędu, mecze bez straty bramki, lista 5 meczów,
- **chipsy rozgrywek** (La liga / Puchar / Liga Mistrzów) → lista w `availableCompetitions`,
  wybór wraca parametrem `?competition=`. Lista jest **zawsze nieprzefiltrowana**, także gdy
  `?competition=` jest ustawione — inaczej kliknięcie chipsa zwijałoby zestaw chipsów do jednego
  i nie dałoby się wrócić,
- „Potencjał obu zespołów" — 7 wierszy 1:1 z `fixture_predictions` (Siła, Potencjał ofensywny,
  Potencjał defensywny, Prognoza wyniku, Siła w bezpośrednich starciach, Bramki
  w bezpośrednich starciach, Faworyt meczu).

> ⚠️ Forma liczona z **naszych** `fixtures` (okno syncu −1/+7 dni) → na starcie listy krótsze
> niż 5. To oczekiwane, nie bug. Nie wołamy API-Football na odczycie.

### `M8` — Picker zawodnika 🌐 ✅
```
GET /api/fixtures/{id}/players?search= → List<PlayerCandidate>
```
Sheet „Kto strzeli gola w meczu?" / „Kto zaliczy asystę w meczu?": pole Search, sekcja
„Proponowane", wiersze `foto · nazwa · „26 goli w sezonie 25/26"`, single-select, „Zatwierdź".
Bez `search` ta sama lista jest listą proponowanych. ✅

### `M9` — Składy 🌐 ✅
```
GET /api/fixtures/{id}/lineups → FixtureLineups
```
Makieta: obie drużyny, trener, „Formacja 4-3-3", „Wyjściowa 11-tka", „Rezerwy”,
w wierszu zawodnika **pozycja po polsku** (Bramkarz / Obrońca / Pomocnik / Napastnik) i statystyka.

Wiersze bramkarzy i obrońców pokazują **„12 cz. konta"** — `LineupPlayer` niesie
`seasonCleanSheets` obok `seasonGoals`/`seasonAssists` (źródło: `player_statistics.clean_sheets`,
liczone w `PlayerStatisticsSyncWriter.recalculateCleanSheets`). Front wybiera liczbę wg
`position`: G/D → czyste konta, M → asysty, F → gole. Brak danych to `0`, nie `null` —
ta trójka jest zawsze policzalna, tylko bywa pusta na starcie sezonu.

---

## 6. Katalog — Warstwa społeczna (cała ❌, `todo.md` ETAP 4)

To jedyna część ekranu meczu, której backend nie ma **w ogóle**. Wszystko widoczne **po locku** (R-1).

> ### Gdzie mieszka warstwa społeczna — ROZSTRZYGNIĘTE 2026-08-01
>
> `S3` i `S4` wypisują **`login` i `avatar` cudzych graczy**, a moduł `users` nie miał
> publicznego API. Rozważane były trzy warianty; wybrany:
>
> **`predictions` jest gospodarzem, `users` daje tylko dane prezentacyjne.**
> Powstał wąski `UsersApi.findByIds(...) → List<UserRef>{id, login, avatarUrl}`, a `predictions`
> sięga po niego przez `UserDirectoryPort` z lokalnym rekordem `PlayerProfile` (§2a.3).
> `predictions` ma odtąd `allowedDependencies = {shared, football, groups, users}`.
>
> **Dlaczego nie `leaderboard`:** ranking i porównanie musiałyby wtedy pobierać **cudze
> predykcje** przez publiczne API `predictions` — czyli moduł będący właścicielem reguły
> „tylko po locku i tylko dla współczłonka grupy" oddawałby wrażliwe dane przez granicę,
> a egzekwowanie reguły wywędrowałoby gdzie indziej. Tak zostają **razem**: dane i reguła
> w jednym module, a zależność od `users` jest wyłącznie prezentacyjna.
>
> **Ranking meczu to nie leaderboard.** `S3` liczy punkty **z jednego meczu**, czyli zwykłe
> zapytanie po `user_predictions` — Redis nie jest do tego potrzebny. Moduł `leaderboard`
> zostaje przy tym, do czego służy: sorted sety punktów **całkowitych** zasilane eventem.

### `S1` — Rozkład popularności typów 🔒 ✅

Po locku **każda** karta rynku zamienia listę opcji na **3 najpopularniejsze** z paskiem i procentem.
Dowód, że to agregat globalny, a nie typy usera: te same 3 opcje widać na ekranie, gdzie user
**nic nie obstawił** („Nie obstawiono, czas minął").

```
GET /api/fixtures/{id}/predictions/distribution?groupId=
→ {
    fixtureId, locked,
    markets: [
      { betType: "EXACT_SCORE", totalCount: 305,
        options: [ { homeGoals: 3, awayGoals: 1, count: 128, percent: 42, live: false, me: false }, ... ] },
      { betType: "SCORER", options: [ { player: { id, name }, count, percent, live, me } ], ... },
      { betType: "ASSIST", ... },
      { betType: "CARDS",  options: [ { cardsBucket: "NONE", count, percent, live, me } ], ... }
    ]
  }
```

- **Bez pola `label`** — wcześniejszy szkic tego pliku je zakładał, ale backend musiałby wtedy
  zwracać polski tekst UI („Brak kartek"), a `CLAUDE.md` §12 trzyma teksty w kodzie po angielsku
  i lokalizacja należy do frontu. Zamiast tego wraca **surowa wartość**: `homeGoals`+`awayGoals`
  dla `EXACT_SCORE`, `player` dla `SCORER`/`ASSIST`, `cardsBucket` dla `CARDS`. Wypełniona jest
  zawsze **dokładnie jedna** grupa, zgodnie z `betType`. Front i tak potrzebuje wartości surowej,
  żeby podświetlić własny typ z `M3`.
- **Rynek, na który nikt nie postawił, wypada z listy** (a nie wraca z `totalCount: 0`).
- **Top-3 per `BetType`**, procent liczony od `totalCount` danego rynku — **plus opcja `live`
  i własny typ wołającego, gdy wypadły poza trójkę.** Faktyczny strzelec, którego prawie nikt nie
  obstawił, wchodzi z `count: 0` i `live: true`, bo inaczej karta po meczu nie pokazywałaby, kto
  trafił; własny typ wchodzi z flagą `me`, bo stopka tej samej karty (`M3`) i tak go pokazuje
  i dwa miejsca na jednym ekranie nie mogą sobie przeczyć. Strzelców bywa kilku, więc lista bywa
  dłuższa niż pięć pozycji — ucinanie do pięciu i „Inne (N)" (`totalCount` minus suma `count`)
  zostaje po stronie aplikacji.
- **Zakres GLOBALNY** (decyzja `todo.md` §7.9), ale `groupId` jest w kontrakcie **od początku**
  i dziś **ignorowany** — inaczej późniejsze wejście zakresu grupowego złamie front.
- Przed lockiem: `locked=false` + `markets: []` (nie 403 — front i tak nie rysuje tej sekcji).
- Cache w Redis. **Uwaga na „invalidacja przy locku": takiego zdarzenia nie ma.** Lock jest
  stanem **pochodnym** (`now ≥ kickoff`), nikt nie publikuje eventu o gwizdku —
  w `shared.events` są tylko `FixtureFinished/ResultCorrected/Cancelled`. Realne opcje to
  **TTL na kluczu** (rozkład i tak zmienia się do samego locku) albo klucz zawierający
  `locked` wyliczone przy odczycie. Invalidacja **przy rozliczeniu** działa normalnie — tam
  event jest.

### `S2` — Marker „to się właśnie dzieje" 🔒 ✅

Na meczu live **zielony ptaszek** stoi przy opcji, która **aktualnie jest prawdą** — przy `1:0`,
przy zawodniku, który ma asystę, przy „Brak kartek" — **niezależnie od tego, co obstawił user**.

Detal z makiety, który zmienia implementację: przy „Kto strzeli gola?" ptaszka **nie ma**, mimo
że jest gol — bo faktyczny strzelec nie mieści się w top-3. **Marker dotyczy wyłącznie opcji
wyświetlonych**, nie „prawdy w ogóle". Dlatego najtaniej jest wystawić go jako pole `live`
w `S1` (bool per opcja), a nie osobnym endpointem.

Zrobione jako **pole `live` w `S1`**, nie osobny endpoint — jeden request, zero rozjazdu między
listami. Źródłem jest `FootballApi.resultSnapshot(...)`, wcześniej używany tylko przez scoring;
`predictions` sięga po niego przez `FixturePort.matchTruth(...)` z lokalnym rekordem `MatchTruth`
(§2a.3). `ScoringService` **nietknięty** — rozliczenie dalej wyłącznie na `FINISHED` (R-7).

Test pilnuje detalu z makiety: przy strzelcu spoza top-3 **żadna** wyświetlona opcja nie dostaje
ptaszka, mimo że gol padł.

### `S3` — Ranking meczu 🔒 ✅

Lista pod kartami rynków: **strzałka trendu · pozycja · avatar · nick · „4/4 Typy" · punkty**,
na końcu „Pokaż więcej znajomych".

```
GET /api/fixtures/{id}/ranking?limit=20&cursor=
→ { rows: [ { userId, login, avatar, rank: 1, trend: "UP"|"DOWN"|"SAME"|"NEW",
              betsPlaced: 4, betsTotal: 4, points: 6, livePoints: null, me: false } ],
    nextCursor }
```

- **„Znajomi" = członkowie moich grup**, suma wszystkich moich grup **bez duplikatów**
  (decyzja `todo.md` §7.10). Encji `friendship` **nie budujemy**.
- **Trend nie ma wielkości.** Makieta pokazuje sam chevron (zielony w górę / czerwony w dół /
  szara kreska) obok **numeru pozycji** — liczba przy strzałce to rank, nie delta.
  *(`todo.md` §3.8 W3 opisuje to jako „^1 / v2 / –3", czyli deltę — makieta tego nie potwierdza;
  enum `UP/DOWN/SAME` wystarczy i jest tańszy.)*
- **`trend` ma już wartości** (2026-08-29). Mówi, **co ten mecz zrobił z pozycją gracza wśród tych
  samych znajomych**: porównujemy jego sumę punktów teraz z sumą bez tego meczu i patrzymy, czy
  wyprzedził kogoś, czy został wyprzedzony. `NEW` dostaje ktoś, kto przed tym meczem nie miał
  **żadnego** rozliczonego typu.
  - **`null`, dopóki mecz nie jest rozliczony** — po locku widać już ranking, ale nic się jeszcze
    nie przesunęło. **Front nadal musi umieć nie rysować strzałki.**
  - Snapshot okazał się niepotrzebny: `predictions` liczy obie sumy ze **swojej** tabeli, więc nie
    ma zależności od `leaderboard` ani nowej kolumny. Uwaga przy zmianach: `rank` w wierszu to
    pozycja **w tym meczu**, a `trend` mówi o **standingu ogólnym** — to dwa różne porządki i tak
    ma być (kto zdobył najwięcej w meczu, nie może spaść).
- **Punkty w trakcie meczu są w `livePoints`, nie w `points`** (decyzja usera 2026-09-05).
  `points` to liczba **po rozliczeniu**, więc w trakcie gry jest zerem u wszystkich; `livePoints`
  mówi, ile gracz **już ma**, i po nim serwer sortuje wiersze. Dokładnie jedna z tych dwóch jest
  prawdziwa: `livePoints` znika (`null`), gdy mecz jest rozliczony. Klient bierze
  `livePoints ?? points`.
  ⚠️ **`livePoints` liczy tylko zakład na wynik.** Wynik dostajemy na żywo, ale strzelców, asyst
  i kartek uczymy się dopiero ze zdarzeń meczu przy gwizdku końcowym (`CLAUDE.md` §7c), więc te
  trzy rynki dokładają zero, dopóki mecz trwa. To nie jest „0 bo pudło" — to „jeszcze nie wiadomo",
  a punktuje tak samo, więc liczba nie kłamie. Konsekwencja dla UI: po gwizdku wynik potrafi
  **skoczyć w górę** i warto, żeby ekran tego nie podawał jako korekty błędu.
- **Paginacja kursorem.** `nextCursor` jest **nieprzezroczysty** — oddawaj go bez interpretacji.
  Kursor, którego endpoint nie wydał, to **400**, nie ciche zignorowanie. `rank` liczy się
  ciągle przez strony (druga strona zaczyna się od 21, nie od 1).
- Punkty w wierszu to punkty **z tego meczu**, nie totalne.
- **DECYZJA 2026-08-01: ranking widzą tylko uczestnicy meczu.** Ekran „Nie obstawiono, czas
  minął" **celowo** nie ma tej sekcji. User bez żadnego typu na tym meczu dostaje **200 z pustym
  `rows`** (nie 403 — front po prostu nie rysuje sekcji). Rozkład % (`S1`) obowiązuje odwrotnie:
  widzą go **wszyscy** po locku, też ci, którzy nie obstawili.

### `S4` — Sheet „Widok wszystkich typów" 🔒 ✅

> **DECYZJA 2026-08-01: jeden endpoint `compare/{userId}`**, backend zwraca obie strony gotowe
> do wyrenderowania. Wariant „`predictions/{userId}` + sklejanie na froncie" **odrzucony** —
> front musiałby dopasowywać zakłady po `BetType` i sam liczyć punkty, a na meczu LIVE
> nie ma ich jeszcze po żadnej ze stron.

Tap na wierszu rankingu otwiera sheet, który jest **porównaniem head-to-head dwóch graczy**,
a nie podglądem cudzych typów:

```
┌ Widok wszystkich typów                    ✕ ┐
│  (A) Patryk                      Karol (A)  │
│      4/4 Typy · 6 pt        3 pt · 3/4 Typy │
├─────────────────────────────────────────────┤
│  3:1              3 pt  [🗓]  0 pt      1:1 │
│  R. Lewandowski   3 pt  [⚽]  1 pt  R. Lew. │
│  Lamine Yamal     3 pt  [👟]  1 pt  L. Yamal│
│  Więcej niż 3 k…  3 pt  [🟨]  1 pt  Więcej… │
└─────────────────────────────────────────────┘
```

Lewa kolumna = **gracz, w którego kliknąłem**, prawa = **ja**. Cztery wiersze = cztery `BetType`
(ikona w środku identyfikuje rynek). Kolor zielony = trafione, biały = pudło (u Karola „1:1", 0 pt).

```
GET /api/fixtures/{id}/predictions/compare/{userId}
→ { fixtureId, locked: true,
    left:  { userId, login, avatar, betsPlaced, betsTotal, points },
    right: { userId, login, avatar, betsPlaced, betsTotal, points },
    rows: [ { betType: "EXACT_SCORE",
              left:  { homeGoals: 3, awayGoals: 1, outcome: "EXACT_HIT", points: 3 },
              right: { homeGoals: 1, awayGoals: 1, outcome: "MISS",      points: 0 } }, ... ] }
```

- **Wartości surowe, bez `label`** — dokładnie ten sam kształt `Pick` co opcje w `S1`, więc front
  renderuje jedno i drugie tym samym kodem.
- **Wiersz powstaje, gdy postawiła choć jedna strona**; brakująca strona to `null` (stąd „3/4"
  obok „4/4"). Rynek, na który nie postawił nikt z dwójki, wypada.

**Twarda reguła widoczności — pomyłka tutaj psuje grę:**
1. tylko **po locku** (§7.12) — przed lockiem 403/404 **nawet dla współczłonka grupy**,
2. tylko dla **współczłonka którejś z moich grup** (§7.10),
3. **test bezpieczeństwa obowiązkowy** (`SecurityRulesTest` + test serwisowy na obie reguły).

Dziś każdy odczyt predykcji jest twardo `currentUserPort.currentUserId()` — to jedyne miejsce
w projekcie, gdzie backend ujawnia **cudze** dane. Rób je świeżą głową.

Na meczu **live** (makieta pokazuje sheet przy 1:0) punktów jeszcze nie ma — wtedy `points`
jest `null` po **obu** stronach, a `outcome` puste. Nie wymyślaj punktów cząstkowych: scoring
leci wyłącznie na `FINISHED` (R-7).

---

## 7. Katalog — Rynki długoterminowe (cała ❌, `todo.md` ETAP 5)

**Dziewięć rynków w katalogu** (decyzja §7.13, `RUNNER_UP` z 2026-09-05 zawężony 2026-09-06, dwa
rynki fazy ligowej z 2026-09-06; licznik „0/4" na makiecie to nieaktualny artefakt, ma być **0/6**
w lidze i **0/8** w LM):

| Etykieta na makiecie | `SeasonMarketType` | Źródło rozstrzygnięcia |
|---|---|---|
| Zwycięzca rozgrywek | `COMPETITION_WINNER` | **finał**, a gdy rozgrywka go nie gra — szczyt `standings` |
| Przegrany finalista | `RUNNER_UP` | **finał**; oferowany tylko tam, gdzie finał jest |
| Najsłabszy spadkowicz | `WORST_RELEGATED` | `standings` |
| Zwycięzca fazy ligowej | `LEAGUE_PHASE_WINNER` | pierwszy wiersz `standings` |
| Ostatni w fazie ligowej | `LEAGUE_PHASE_LAST` | ostatni wiersz `standings` |
| Najwięcej goli | `TOP_SCORER` | `player_statistics` |
| Najwięcej asyst | `TOP_ASSISTS` | `player_statistics` |
| Najwięcej czystych kont w bramce | `MOST_CLEAN_SHEETS_GK` | `player_statistics.clean_sheets` |
| Najwięcej czystych kont w defensywie | `MOST_CLEAN_SHEETS_DEF` | `player_statistics.clean_sheets` |

Dane pod wszystkie dziewięć **już są** (ETAP 2). Rozstrzyganie **auto** po zamknięciu sezonu,
bez wariantu ręcznego i bez endpointów admina (§7.2).

**Ile rynków dostaje rozgrywka** (2026-09-06): **6 liga, 6 puchar, 4 faza grupowa, 8 rozgrywka
z fazą ligową.** Które dokładnie odpadają — bo lista rynków w odpowiedzi jest jedynym źródłem
prawdy, a `422` przy zapisie mówi tylko „nie oferowany", nie który:

| Kształt rozgrywki | Odpada | Zostaje |
|---|---|---|
| liga (jedna tabela) | `RUNNER_UP`, oba `LEAGUE_PHASE_*` | 6 |
| puchar | `WORST_RELEGATED`, oba `LEAGUE_PHASE_*` | 6 |
| faza grupowa | `COMPETITION_WINNER`, `RUNNER_UP`, `WORST_RELEGATED`, oba `LEAGUE_PHASE_*` | 4 zawodnicze |
| LM/LE/LK (tabela + finał) | `WORST_RELEGATED` (nikogo nie degraduje) | 8 |

⚠️ **Zwykła liga nie pyta o drugie miejsce** (decyzja usera 2026-09-06 — cofa część ustalenia
z 2026-09-05). Rynek pyta o **przegranego finalistę**, a liga finału nie gra; „wicemistrz" jest
tylko drugim wierszem tabeli. Puchar dostaje zwycięzcę i drugie miejsce, bo oba **ma** — tyle że
wyłania je finał, nie tabela; nie dostaje spadkowicza, bo nikogo nie degraduje. Faza grupowa nie
dostaje żadnego z tych trzech, bo rank restartuje się w każdej grupie.

**Puchar europejski to jedyny kształt, który gra dwie rozgrywki w jednym sezonie**: tabelę 36 drużyn
od sierpnia do stycznia i drabinkę od lutego. Dlatego dostaje własną parę rynków o tabeli, a te dwa,
które rozstrzyga finał, **zamykają się dopiero przy losowaniu drabinki** — patrz `deadline` niżej.
Rynki fazy ligowej nie wchodzą do ligi krajowej, bo tam pierwsze miejsce w tabeli **jest** tytułem
i `LEAGUE_PHASE_WINNER` byłby drugą nazwą na `COMPETITION_WINNER`.

**Jeden klub nie może być naraz zwycięzcą i drugim miejscem** — zapis z taką parą to `422`
(„cannot both name team", ten sam kod co „rynek nie oferowany"). Grupy wykluczające się:
`{COMPETITION_WINNER, RUNNER_UP, WORST_RELEGATED}` i `{LEAGUE_PHASE_WINNER, LEAGUE_PHASE_LAST}`.
**Między grupami wolno**: ten sam klub może wygrać fazę ligową i całe rozgrywki, i to jest zwyczajny
sezon, nie sprzeczność.

⚠️ **`RUNNER_UP` to przegrany finalista i nic innego** (zawężone 2026-09-06; wcześniej znaczył też
„wicemistrz" w lidze). Skoro rynek jest oferowany wyłącznie tam, gdzie jest finał, tekst pytania jest
**jeden dla wszystkich rozgrywek, w których go dostaniesz** — nie musisz go już przełączać po
`decidedByFinal`. **Nie mapuj go na `WORST_RELEGATED`** — ten rynek w pucharze w ogóle nie
przychodzi, a gdyby przyszedł, rozstrzygnąłby się jako ostatnia drużyna tabeli.

**Jak poznać kształt rozgrywki:** nie po `CompetitionInfo.type` (dostawca nazywa Ligę Mistrzów
`League`), tylko **po tym, które rynki przyszły w `R2`**. Backend policzył to sam z tabeli i typu
rozgrywki; klient nie ma po co powtarzać tej reguły u siebie.

Zwycięzcę finału bierzemy z **flagi `winner` od dostawcy** (`fixtures.winner_side`), nie z bramek:
finał kończy się remisem i karnymi częściej niż którykolwiek inny mecz, a wynik 1:1 nie wskazuje
zwycięzcy. Finałem jest mecz, którego runda ma słowo **`Final`** — dokładnie to słowo, więc
`Semi-finals` i `Quarter-finals` (liczba mnoga u dostawcy) nie łapią się przypadkiem.

### `R1` — Lista rozgrywek w zakładce „Długoterminowe" 🔒 ✅

Makieta: **ta sama lista rozgrywek**, ale wiersz nie ma licznika meczów — ma **własny licznik
typów i deadline**: „0/4 – Obstaw · 🕐 10 min" albo „0/4 – Obstaw · Do 30.01". Rozgrywki
są tak samo podzielone na „przypisane do grup" / „resztę".

```
GET /api/me/season-markets → List<{ leagueApiId, seasonYear, seasonLabel, betsPlaced, betsTotal, deadline }>
```
Osobny endpoint, nie `marketCount` w `K3` — `counts` jest per dzień (`?date=`), a rynki sezonowe
nie mają z dniem nic wspólnego.

⚠️ **`betsTotal` nie jest liczbą oferowanych rynków, tylko liczbą tych, które jeszcze coś znaczą**
(2026-09-06): otwarte, rozstrzygnięte i już obstawione. Rynek, którego termin minął nieobstawiony,
wypada z **obu** liczb — inaczej licznik zastygałby na „2/8" bez szansy na komplet do końca sezonu.
Pełna oferta jest w liście `markets` w `R2`, nie w tym liczniku.
⚠️ **Możliwe jest `0/0`** — rozgrywka, w której wszystko się zamknęło, a gracz nic nie obstawił.
Pasek postępu musi to znieść bez dzielenia przez zero; czyta się to jako „nie ma tu już nic do
zrobienia", a nie jako „komplet".

⚠️ **`deadline` na wierszu to najbliższy otwarty termin, nie termin całej rozgrywki** (2026-09-06).
Terminy są **per rynek**: rynki tabeli zamykają się startem sezonu, a w LM/LE/LK dwa rynki, które
rozstrzyga finał, zostają otwarte aż do **pierwszego gwizdka fazy pucharowej**. Wiersz LM ma więc
w październiku termin lutowy, choć większość jego rynków jest już zamknięta. `null` = nic tu nie jest
otwarte.

### `R2` — Lista rynków rozgrywki 🔒 ✅

```
GET /api/competitions/{id}/season-markets
→ { leagueApiId, seasonYear, seasonLabel, betsPlaced, betsTotal, deadline,
    markets: [ { leagueApiId, seasonYear, seasonLabel, type: "COMPETITION_WINNER",
                 candidate: "TEAM|PLAYER", deadline, status: "OPEN|CLOSED|RESOLVED",
                 myPick: { id, name, imageUrl } | null,
                 result: { id, name, imageUrl } | null, outcome, points,
                 distribution: { totalCount,
                                 options: [ { candidate, count, percent, winner, me } ] } | null } ] }
```

- **Rynek adresujemy przez `type`, nie przez `marketId`.** Rynek jest jednoznacznie wyznaczony
  przez `(rozgrywka, sezon, typ)`, a zapis i tak idzie batchem per rozgrywka (`R3`, decyzja D2),
  gdzie kluczem jest `type`. Osobne `marketId` dawałoby dwa sposoby adresowania tego samego
  i pierwszą okazję, żeby się rozjechały.
- `candidate` mówi frontowi, który picker otworzyć (`T3` drużyny vs `T4` zawodnicy).
- **`deadline` i `status` są liczone dla tego jednego rynku, nie dla rozgrywki** (2026-09-06).
  W LM w listopadzie ta sama odpowiedź niesie `LEAGUE_PHASE_WINNER` jako `CLOSED` i
  `COMPETITION_WINNER` jako `OPEN` z terminem lutowym. `deadline: null` znaczy **otwarty na czas
  nieokreślony** (drabinka jeszcze nierozlosowana), nigdy „zamknięty".
- **Etykiet nie ma i nie będzie** — nazwy rynków renderuje aplikacja ze swoich stringów, tak samo
  jak teksty pushy (`CLAUDE.md` §7c). Backend oddaje `type`, nie napis.
- **`myPick` i `result` niosą `imageUrl`** (logo drużyny albo zdjęcie zawodnika), żeby karta
  narysowała się bez ponownego otwierania pickera. Picker jest ucięty do 50 wierszy, więc typ
  sprzed miesiąca nie ma jak się w nim odnaleźć.
- **Wygaszanie rynków niedostępnych** (spec §8.2): rynek, którego nie da się rozstrzygnąć, po
  prostu **nie trafia na listę** — nie ma `status: "UNAVAILABLE"`. ⚠️ Sygnału **nie da się wziąć
  z samej obecności `standings`**: dostawca podpisuje grupą **każdą** tabelę, łącznie ze zwykłą
  ligą (`"group": "Premier League"`), a przed pierwszą kolejką tabeli nie ma wcale — czyli
  dokładnie wtedy, kiedy typuje się rynki sezonowe. Dlatego liczymy **różne** etykiety
  (jedna = jedna tabela), a zanim tabela powstanie, kształt bierzemy z typu rozgrywki u dostawcy
  (`leagues.type`). ⚠️ Jednej rzeczy nie da się wziąć **z żadnych danych**: czy rozgrywka kończy się
  finałem. Dostawca nazywa LM `League`, a `hasKnockout` jest `false` do losowania. To jedyna rzecz
  w tym module, która idzie z **konfiguracji** (`app.football.knockout-league-ids`), i wychodzi jako
  `CompetitionInfo.decidedByFinal` — prawdziwe od pierwszego dnia sezonu.
- `distribution` jest `null` dopóki rynek jest `OPEN` — przed deadlinem pasek popularności to
  pomoc w kopiowaniu cudzego typu, ta sama reguła co `S1`/`M4`. Po zamknięciu: trzy najczęściej
  typowane kandydatury, `totalCount` liczy wszystkie typy rynku. Rynek, którego nikt nie obstawił,
  ma `distribution: null` zamiast pustej listy.
- **Zwycięzca i mój własny typ są na liście zawsze**, także gdy wypadły z pierwszej trójki —
  stąd najwyżej **pięć** wpisów (3 + te dwa) i flagi `winner` / `me` na opcji. Bez tego karta po
  rozstrzygnięciu potrafiła nie pokazać, kto wygrał, a stopka tej samej karty pokazywała typ,
  którego pasek nad nią przemilczał. Zwycięzca, którego nikt nie obstawił, wchodzi z `count: 0`
  i `percent: 0` — **zero jest prawdziwą wartością**, nie powodem, żeby pominąć wiersz.
  Kolejność w `options` jest **od najczęstszego**; przypięcie zwycięzcy na górę to decyzja
  wyświetlania, więc zostaje po stronie aplikacji. „Inne (N)" liczy się jako `totalCount` minus
  suma `count` wypisanych opcji.

### `R3` — Zapis typów sezonowych 🔒 ✅

Ekran ma **jeden przycisk „Zapisz typy"** na wszystkie oferowane rynki, dokładnie jak ekran meczu
(`M2`), oraz „Zmień" przy pojedynczym rynku.

**DECYZJA 2026-08-01: batch per rozgrywka**, symetrycznie do `M2` — jeden request na „Zapisz
typy", jedna walidacja deadline'u, jedna transakcja. Wariant per rynek
(`PUT /api/season-markets/{id}/prediction`, zakładany w `todo.md` §5.2) **odrzucony**: robiłby
z „Zapisz typy" 6 requestów i dopuszczał zapis częściowy, gdy któryś padnie.
**Przy realizacji ETAP-u 5 popraw `todo.md` §5.2.**

```
PUT /api/competitions/{id}/season-predictions
body: { picks: [ { type: "COMPETITION_WINNER", teamApiId: 529 },
                 { type: "TOP_SCORER",         playerApiId: 521 } ] }
→ 200 { leagueApiId, seasonYear, seasonLabel, betsPlaced, betsTotal }
```

Odpowiedź zapisu to **licznik, nie echo typów** — `betsPlaced/betsTotal` zasila stopkę „x/6",
a wybrane nazwiska i herby front i tak ma z pickera, z którego przed chwilą wybierał. Po zapisie
pełny stan (z nazwami, obrazkami i, po deadlinie, rozkładem) daje `R2`. Endpointu per rynek
**nie ma** — `PUT /season-markets/{id}/prediction` z `typowanie_opis_techniczny.md` to wariant
odrzucony 2026-08-01, nie luka do dorobienia.

Reguły zapisu — **te same co w meczu** (`M2`), żeby front miał jeden model mentalny:
- pominięty `type` = **usunięcie** tego typu; pusta lista `picks` = 400, **nie** wyczyszczenie
  wszystkiego (świadome kasowanie = przyszły `DELETE`),
- kandydat musi należeć do bieżącego sezonu rozgrywki → 422,
- rynek po `deadline` → 409; **zapis jest per rynek atomowy**: jeden zamknięty rynek w paczce
  odrzuca cały request, żeby nie zostawić usera z połową zapisanych typów.

### `R4` — Rozstrzygnięcie rynku 🔒 ✅

Zawarte w `R2` jako pole `result` (makieta pokazuje rozkład % + „– Trafiony" **na tej samej
liście**, nie na osobnym ekranie). Osobny `GET .../result` nie jest potrzebny — chyba że
`R2` zrobi się za ciężkie.

Punktacja: **5 pkt** za trafiony rynek (`point_rulesets.season_market_points`, seed w `V4`).
Idempotencja i odporność na korekty — jak w meczach (`CLAUDE.md` §5).

> ⚠️ Czyste konta liczymy z **naszych** składów, zbieranych od 2026-07-28 → pierwszy sezon
> będzie niepełny dla dwóch rynków. **Backend radzi sobie z tym sam:** rynek, dla którego nie ma
> danych, zostaje `PENDING` i nie jest rozstrzygany, a pozostałe rozliczają się normalnie.
> Do decyzji zostaje wyłącznie komunikat w UI.

---

## 8. Katalog — Ekran rozgrywek: Tabela i Statystyki

Zakładki: **Typowanie · Tabela · Statystyki**.

### `T1` — Tabela 🌐 ✅
```
GET /api/competitions/{id}/standings → List<StandingRow>
```
Kolumny z makiety `Klub | M | Z | R | P | Pkt`, **kolorowe strefy** (Liga Mistrzów / Liga Europy /
Liga Konferencji / Spadek) → `QualificationZone`. Brak tabeli (puchar) = **200 z pustą listą**.

**Tabela fazy ligowej pucharu europejskiego ma własne trzy wartości** (2026-09-06):
`KNOCKOUT_DIRECT` (1–8, prosto do fazy pucharowej), `KNOCKOUT_PLAYOFF` (9–24, baraże),
`ELIMINATED` (25–36, koniec). Nie mieszają się z krajowymi: w tabeli Ekstraklasy pasmo
`CHAMPIONS_LEAGUE` znaczy **awans do** LM, a w tabeli LM to samo zdanie u dostawcy znaczy etap
w niej samej — dlatego pasma wybiera rozgrywka, nie tekst. Nierozpoznane brzmienie opisu schodzi
na `ELIMINATED`, nigdy na losowe pasmo krajowe; surowy `description` zostaje w wierszu do tooltipa.

**Legenda tie-breaków zostaje tekstem we froncie** — API-Football nie zwraca reguł kolejności.
Makieta ma je wypisane wprost (H2H → różnica goli → gole strzelone) i to jest statyczny tekst.

### `T2` — Statystyki rozgrywek 🌐 ✅
```
GET /api/competitions/{id}/leaders → CompetitionLeaders
```
Cztery listy top 5: `topScorers`, `topAssists`, `topCleanSheetsGoalkeepers`,
`topCleanSheetsDefenders` — 1:1 z makietą („Najlepsi strzelcy 25/26", „Najlepsi asystenci 25/26",
„Czyste konta w bramce 25/26", „Czyste konta w obronie 25/26"). ✅

### `T3` / `T4` — Pickery pod rynki sezonowe 🌐 ✅
```
GET /api/competitions/{id}/teams?search=   → List<TeamCandidate>
GET /api/competitions/{id}/players?search= → List<PlayerCandidate>
```
Podtytuły wierszy z makiety mają pokrycie w kontrakcie:
- picker drużyn — **„miejsce w sezonie"**: `TeamCandidate.seasonRank` (ze `standings`).
  **`seasonRank` jest nullowalny** — puchar nie ma tabeli, więc front musi obsłużyć jego brak
  (R-3: ukryj podtytuł, nie pokazuj „0 miejsce").
- picker zawodników — **„10 czystych kont w sezonie"**: `PlayerCandidate.seasonCleanSheets`.

> **Dlaczego osobny `TeamCandidate`, a nie `seasonRank` w `TeamInfo`:** `TeamInfo` siedzi
> w składach, statystykach, tabeli i na każdej karcie meczu. Pozycja w tabeli ma sens wyłącznie
> w pickerze, więc w pozostałych miejscach byłaby polem stale `null`. Picker dostał własny DTO,
> `TeamInfo` zostaje chudy.

**Sezon w podtytule nie jest już zgadywany**: oba pickery (a także `M8`) zwracają `seasonLabel`
sezonu, z którego pochodzą liczby. Front pisze „w sezonie {seasonLabel}" zamiast wyprowadzać
rok z czegokolwiek innego — to zamyka pytanie otwarte 3 z §10.

---

## 9. Luki w **istniejących** kontraktach — zbiorczo

Nie są to braki funkcji, tylko pola, których makieta wymaga, a DTO nie ma. Wszystkie tanie,
warto zrobić **zanim front zacznie kodować przeciw temu API**.

**Zamknięte 2026-08-01** (kod + testy, `./gradlew test` zielony):

| # | Gdzie | Co doszło |
|---|---|---|
| G1 | `FixtureLineups.LineupPlayer` | `seasonCleanSheets` — „12 cz. konta" w składzie |
| G2 | `PlayerCandidate` | `seasonCleanSheets` + `seasonLabel` |
| G3 | `TeamCandidate` (nowy DTO pickera) | `seasonRank` + `seasonLabel`; `TeamInfo` zostaje chudy |
| G4 | `CompetitionDayCount` | `status` + `groupId`, endpoint przeniesiony do `predictions` i zdjęty z `permitAll` |
| G7 | `FixtureForm` | `availableCompetitions` — chipsy rozgrywek, zawsze nieprzefiltrowane |
| G8 | pickery `M8`/`T3`/`T4` | `seasonLabel` — koniec zgadywania sezonu w podtytule |

**Otwarte:**

| # | Gdzie | Czego brakuje | Kiedy |
|---|---|---|---|
| G5 | `SportController.SPORTS` | **nie luka kontraktu** — `SportView` ma już `category`/`available`/`order`, brakuje wierszy poza piłką | gdy wejdzie drugi sport |
| ~~G6~~ | ~~`MATCH_BET_TOTAL`~~ | zamknięte: mecz liczy `BetType.values().length`, sezon liczy rynki oferowane dla rozgrywki | ✅ |
| ~~G9~~ | ~~`CompetitionDayCount`~~ | ~~`marketCount`~~ **zamknięte inaczej**: osobny `GET /api/me/season-markets` (`R1`) | ✅ |

---

## 10. Decyzje i pytania otwarte

### Rozstrzygnięte 2026-08-01 — nie podważaj

| # | Decyzja | Gdzie opisana |
|---|---|---|
| D1 | `S4` to **jeden endpoint `compare/{userId}`**, backend zwraca obie strony | §6 `S4` |
| D2 | Rynki sezonowe zapisujemy **batchem per rozgrywka**, nie per rynek | §7 `R3` |
| D3 | **Ranking meczu widzą tylko uczestnicy**; kto nie obstawił, dostaje puste `rows` | §6 `S3` |
| D4 | Kalendarz jest **globalny** (`GET /api/fixtures/days`), nie per rozgrywka | §3 `K4` |
| D5 | Endpoint katalogowy, który zaczyna znać usera, **przenosi się do `predictions`** — `football` zależy tylko od `shared` | §3 `K3`, `CLAUDE.md` §2 |
| D6 | Picker drużyn dostaje **własny DTO** (`TeamCandidate`), `TeamInfo` zostaje chudy | §8 `T3`/`T4` |
| D7 | Rynki sezonowe adresujemy przez **`type`**, bez `marketId` | §7 `R2` |

D2 wymaga poprawki w `todo.md` §5.2 przy realizacji ETAP-u 5.

### Nadal otwarte

Rzeczy, których **nie da się wyczytać z makiet** albo gdzie makieta przeczy sama sobie.
Nie zgaduj — dopytaj.

1. **Mecz odwołany — sprzeczność w makietach.** Jedna ramka pokazuje per zakład „– Odwołany”
   (zgodne z `VOID`), inna „4/4 – Nietrafione” i „3:1 – Nietrafiony”, a jeszcze inna miesza
   „Trafiony"/„Nietrafiony" przy `-:-`. Backend ma `VOID` = 0 pkt i to jest właściwe —
   potwierdzić, że **nagłówek ma mówić „Odwołany", nie „Nietrafione"**, i poprawić Figmę.
2. **Ranking na meczu odwołanym** pokazuje 6 pt / 3 pt, choć `VOID` = 0 pkt. Ranking meczu
   odwołanego ma znikać, czy pokazywać same zera?
3. ~~**Sezon w podtytułach pickerów.**~~ **Zamknięte 2026-08-01:** backend zwraca `seasonLabel`
   sezonu, z którego pochodzą liczby (`M8`, `T3`, `T4`), a front go po prostu wypisuje.
   „25/26" na makiecie to artefakt — nie ma czego zgadywać, więc nie ma o co pytać.
4. **`S1`: co przy remisie popularności / mniej niż 3 opcjach?** Rynek, w którym padły tylko
   2 różne typy — pokazujemy 2 wiersze czy dopychamy do 3 pustymi?
5. **Rozgrywka bez pasujących meczów w liczniku (`K3`) — wyszarzyć czy ukryć?** Backend dziś
   **pomija ją w odpowiedzi** (brak wiersza, nie `matchCount: 0`), więc front może zrobić jedno
   i drugie: pominięcie = ukrycie, a wyszarzenie = zestawienie odpowiedzi `K3` z pełną listą
   z `K1`. Decyzja nic dziś nie blokuje, ale gdy padnie na „wyszarzyć", warto rozważyć zwracanie
   zer wprost, żeby front nie robił różnicy zbiorów. To ten sam temat co `todo.md` §11.8.

---

*Podstawa: `widoki.pdf` (43 ramki, przegląd 2026-08-01) + cross-reference z kodem
(`SecurityConfig`, kontrolery `football`/`predictions`/`groups`, DTO w `com.typer.football`
i `com.typer.predictions.internal`). Decyzje produktowe pochodzą z `todo.md` §7 i `CLAUDE.md` §5/§11 —
tu są tylko **przywołane**, nie podważane.*

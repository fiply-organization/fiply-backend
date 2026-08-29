# TODO — co zostało do zrobienia

> **Jedyne miejsce ze statusami.** `CLAUDE.md` mówi **jak** budujemy (architektura, decyzje,
> pułapki), `api-widoki.md` i `api-widoki-profil.md` — **czego oczekuje front**, ekran po ekranie.
> Ten plik mówi **co zostało**. Nic tu nie kronikujemy: pozycja zamknięta znika stąd, a jeśli
> zostawiła regułę wartą pamiętania, ląduje w `CLAUDE.md`.

**Stan na 2026-08-29:** `491 testów, 0 nieprzeszłych` (z Dockerem, integracyjne włącznie).
Cały flow „Typy" z makiet, grupy, rankingi, rynki sezonowe, powiadomienia, konto, statystyki
profilu, historia typów i rangi — zrobione. Otwarte jest to, co niżej.

⚠️ **Migracje `V2`, `V3`, `V6` i `V7` były edytowane w miejscu** → przed startem stacku
deweloperskiego `docker compose down -v`, inaczej Flyway wywali się na checksumie.

### Zanim zaczniesz — stan gałęzi

**`master` jest o 3 commity przed `origin/master` i NIE jest wypchnięty.** To domknięcie przeglądów
#6 i #8; historia commitów jest jedynym opisem, co dokładnie zmieniły, i jest w nich pełne
uzasadnienie każdej poprawki:

| commit | czego dotyczy |
|---|---|
| `72f79d0` | PR #6: sortowanie tabeli po grupie, mecz bez wyniku ≠ czyste konto, okno odpytywania na żywo |
| `b1e42e3` | regresja z `72f79d0`: podłoga odcinała jedyną drogę odzysku, więc doszło przemiatanie zaległych |
| `855e504` | PR #8: kasowanie rozgrywek pustym ciałem, wycofywanie tokenów bez commitu, 9 dalszych |

**Dwie rzeczy, które trzeba wiedzieć, zanim odpalisz testy:** pełny zestaw wymaga **Dockera**
(Testcontainers) — bez niego wywala się 76 testów integracyjnych i to nie jest błąd w kodzie (§13
`CLAUDE.md`). Liczbę przejść czytaj z `build/test-results/test/*.xml`, bo Gradle drukuje podsumowanie
tylko przy porażce.

**Co robić dalej, w kolejności:** przegląd stosu jest **domknięty** (§1), więc następne w kolejce są
poprawki mocka z §3a — są samodzielne, nie wymagają niczyjej decyzji i odblokowują testowanie
ścieżek, których dziś w dev nie da się uruchomić. Równolegle warto dostać od użytkownika odpowiedzi
z §4, bo blokują więcej pracy niż cały dług techniczny razem wzięty.

---

## 1. Przeglądy kodu

Kod leży w **stosie dziewięciu PR-ów** przeciw pustej gałęzi `main` — każdy dokłada jedną warstwę,
bazą jest poprzedni, więc diff pokazuje wyłącznie to, co dany kawałek wnosi.

| PR | gałąź | przeglądnięte |
|---|---|---|
| #4 | `rev/1-foundation` | ✅ lokalny `max` — 15 znalezisk, naniesione |
| #5 | `rev/2-football-provider` | ✅ ultra — 5 znalezisk, naniesione |
| #6 | `rev/3-football-model` | ✅ lokalny `high` — 6 znalezisk, 3 naniesione, 3 odłożone (§3) |
| #7 | `rev/4-users` | ✅ ultra — 3 znaleziska, naniesione |
| #8 | `rev/5-groups-notifications` | ✅ lokalny `xhigh` — 15 znalezisk, 12 naniesionych, 3 do decyzji (§4) |
| #9 | `rev/6-predictions-core` | ✅ ultra + lokalny `mid` — 15 znalezisk, część odłożona (§3) |
| #10 | `rev/7-predictions-social` | ✅ ultra — 2 znaleziska, naniesione |
| #11 | `rev/8-after-the-whistle` | ✅ ultra — 3 znaleziska, naniesione |
| #12 | `rev/9-dev-tools` | ✅ lokalny `xhigh` — 15 znalezisk, 1 nieaktualne, 14 spisanych (§3a) |

**Stos jest przejrzany w całości — nic tu już nie zostało.** Znaleziska z #12 nie zostały naniesione:
sesja skończyła się na ich spisaniu, więc czekają w §3a jako gotowa lista roboczą.

⚠️ **Stos gubi pliki, które na `master` są.** Jedyna różnica między `rev/9-dev-tools` a `master`
w katalogach `mock-api-football/` i `http/` to **brakujące `mock-api-football/README.md`** (97 linii).
`rebuild_prs.py` weryfikuje, że ostatnia gałąź różni się od `master` „wyłącznie plikami dokumentacji"
— i README przeszło przez to sito dokładnie dlatego, że *jest* dokumentacją. Recenzent zgłosił przez
to brak README jako błąd. Przebudowując stos, sprawdź, czy warunek nie przepuszcza czegoś istotnego.

**Jak odpalać, żeby recenzent czytał to, co trzeba.** Poziom wysiłku (`low`/`medium`/`high`/`xhigh`/
`max`) to **cały argument** lokalnego `/code-review` — numer po nim nie jest żadnym parametrem.
Lokalny przegląd czyta **working diff**: niezacommitowane zmiany plus `@{upstream}...HEAD`. Numer PR-a
bierze wyłącznie `ultra`. Stąd dwa nieporozumienia: „mid 6" trafiło w gałąź `rev/6` (czyli PR #9),
a „high 8" zignorowało numer i przejrzało dwa świeże commity na `master`. Zadziałało tylko „high 6",
bo drzewo było wtedy czyste i zsynchronizowane z originem, więc nie było lokalnej roboty do czytania.

**Sposób bez kredytów na `ultra`** — zrób z diffu PR-a swój working diff:

```
git checkout -b review-N <gałąź PR-a>
git branch --set-upstream-to=origin/<gałąź bazowa PR-a> review-N
/code-review xhigh          # bez numeru
```

Tak przejrzano PR #8. Zweryfikuj przed odpaleniem, że `git diff --stat @{upstream}...HEAD` zgadza się
z `gh pr diff <N>` co do liczby plików. Po wszystkim `git checkout master` i `git branch -D review-N`;
na gałęzi roboczej niczego nie buduj ani nie commituj, bo to stary wycinek stosu.

PR-y #5, #6, #9 i #10 mają w opisie akapit o cięciu stosu — bez niego recenzent zgłasza
„brakujące klasy", które siedzą w sąsiednim kawałku tego samego modułu.

---

## 2. PR-y do zamknięcia

**Nic nie czeka na merge — `master` jest gałęzią integracyjną i wszystko już w nim jest.**
Stos istnieje wyłącznie po to, żeby dało się przejrzeć kod porcjami.

- [ ] **#2** (`review/full-codebase` → `main`) — 535 plików, **narzędzie odrzuca go jako za duży**.
  Do zamknięcia, zastąpiony stosem #4–#12.
- [ ] **#3** (`master` → `review/before-profile-work`) — diff całej sesji profilowej, zbędny,
  bo mieści się w #4–#11. Do zamknięcia.
- [ ] **#4–#12** — wszystkie przejrzane, można zamykać. **Nie mergować**: baza `main` jest pusta
  z założenia, więc merge wsypałby do historii pusty katalog.

---

## 3. Do naprawy — znane, odłożone świadomie

Każda pozycja pochodzi z przeglądu i została zweryfikowana w kodzie. Odłożone, bo wymagają
decyzji albo zmiany schematu, a nie dopisania linijki.

- [ ] **Nieograniczone `IN` w historii typów i statystykach profilu.** `history()` oraz
  `ProfileStatsService.collectMatchBets` wrzucają **wszystkie** kiedykolwiek obstawione
  `fixture_api_id` do jednego `IN`, na każdej stronie. Przy tysiącach meczów to pełny skan
  i twardy limit 65 535 parametrów Postgresa. Poprawka to `EXISTS`/join, ale ten join przecina
  granicę modułów (`predictions` nie sięga do `fixtures`) — **wymaga decyzji**.
- [ ] **Forma rangi sortowana po `updated_at`.** Korekta VAR podbija znacznik staremu meczowi
  i wciąga go do „ostatnich 50 typów", a remisy rozstrzyga losowy UUID. Poprawka: kolumna
  `settled_at` ustawiana przy rozliczeniu (zmiana `V5`).
- [ ] **N+1 w `applyOutcomes`** — jedno zapytanie agregujące na każdego obstawiającego, w jednej
  transakcji.
- [ ] **`GroupsContextAdapter.leaguesTrackedByGroup`** ładuje wszystkie grupy usera z ligami, żeby
  odpowiedzieć o jednej. Obca `groupId` daje **pustą odpowiedź zamiast 403/404** — nie do
  odróżnienia od grupy, która nie śledzi żadnej ligi.
- [ ] **Reguła „czy grupa śledzi tę ligę" liczona dwiema drogami** (`groupsForFixture` vs
  `leaguesTrackedByGroup`) plus trzy kopie tego samego bloku filtrowania w `competitionFixtures`,
  `competitionCounts` i `fixtureDays`.
- [ ] **`AuthRateLimitFilter`** — `INCR` i `EXPIRE` jako dwa polecenia zamiast skryptu Lua (wzorzec
  jest w `LeaderboardStore`); przerwanie między nimi zostawia klucz bez TTL. Ciało 429 sklejone
  ręcznie zamiast `ProblemDetail`.
- [ ] **Maskowanie logów pokrywa 2 z 74 wywołań loggera** — działa tam, gdzie ktoś pamiętał
  o `LogMasking`. Pełne pokrycie dałby konwerter Logbacka albo `%replace` we wzorcu.
- [ ] **Domyślne wartości zdublowane** między `@Value` a `application.yaml` (`SecurityConfig`,
  `AuthRateLimitFilter`, `FootballApiImpl`, `FcmConfig`) — w repo jest już wzorzec
  `@ConfigurationProperties` w pięciu miejscach; brakuje go dla `app.cors` i `app.auth.rate-limit`.
- [ ] **18 klas testowych powtarza `@SpringBootTest` + `@Import(TestcontainersConfiguration)`** —
  jedna meta-adnotacja.
- [ ] **CHECK-i w `V5` wypisują wartości enumów** `BetType` i `SeasonMarketType` — podwójne
  utrzymanie przy każdym nowym rynku, przy czym reszta tabel trzyma enumy w gołym `VARCHAR`.
- [ ] **`/api/auth/**` jest `permitAll` dla wszystkich metod**, a rate-limit patrzy tylko na POST.
  Dziś nieszkodliwe, bo wszystkie endpointy to POST — pierwszy `GET` urodzi się bez limitu.
- [ ] **`CurrentUserPort` skopiowany w sześciu modułach** (`O-9`) — zostaje kopiowany czy ląduje
  w `shared`.
- [ ] **Brak indeksu na samym `kickoff_at`.** `findByKickoffRange` (kalendarz, listy dzienne)
  filtruje czystym zakresem, a jedyny indeks to `(season_id, kickoff_at)` — wiodąca kolumna
  nie pasuje, więc przy wzroście danych to seq scan.
- [ ] **Definicja „gola liczonego do statystyk" istnieje w dwóch miejscach:** `FixtureEvent
  .isScoringGoal()` i ten sam warunek wpisany jako string w `FixtureEventRepository`
  (`detail not in ('Own Goal','Missed Penalty')`). Rozjadą się przy pierwszej zmianie reguły.
- [ ] **`fixtureSquads` i `resultSnapshot` liczą agregaty przy każdym żądaniu** (trzy zapytania
  plus sortowanie w pamięci) na publicznym, niecache'owanym katalogu. **`fixtureLineups` woła
  `fixtureSquads` tylko po to, żeby odczytać trzy liczby na zawodnika** — czyli `/api/fixtures/*/lineups`,
  publiczny i bez tokenu, uruchamia trzy agregaty `group by` po całym sezonie na godzinę przed
  gwizdkiem, gdy ruch jest największy. W repo nie ma ani jednego `@Cacheable`.
- [ ] **Króla strzelców i asyst liczymy z pojedynczego wiersza, nie z sumy sezonu** (przegląd PR #6).
  `PlayerStatisticsSyncWriter` zapisuje wiersz per `(sezon, klub, zawodnik)`, a `findSeasonTopScorer`
  /`findTopScorers`/`searchPlayers` sortują po `s.goals` **bez `group by s.player`**. Zawodnik, który
  zmienił klub w obrębie tej samej ligi, ma dorobek rozbity na dwa wiersze — 12 + 10 przegrywa z 15,
  więc rynek `TOP_SCORER` (5 pkt) rozstrzyga się **na złego zawodnika**, a `/leaders` i `/players`
  pokazują go dwa razy z częściowym dorobkiem. Poprawka jest w samym zapytaniu (`group by` + `sum`),
  ale **wymaga decyzji o kontrakcie widoku**: przy sumie sezonu trzeba wybrać, który klub pokazać
  przy nazwisku.
- [ ] **Wysyłka do FCM leci wewnątrz transakcji nasłuchiwacza gola.** `@ApplicationModuleListener`
  otwiera `REQUIRES_NEW`, a `NotificationsApi.send` robi w środku synchroniczne `sendEach` — połączenie
  z bazą jest trzymane przez cały round-trip do Firebase. Wycofywanie tokenów już z tej transakcji
  wyszło (`REQUIRES_NEW`), więc zapisy są bezpieczne, ale samo wołanie dostawcy powinno być poza
  transakcją albo asynchroniczne. Ścieżka rozliczenia (`AFTER_COMMIT`) tego problemu nie ma.
- [ ] **`form` i serie w formie drużyny nie zgadzają się co do meczu bez wyniku.** `formString`
  pomija taki mecz, a `streak` traktuje go jako przerwanie — więc drużyna po dwóch wygranych do zera
  i jednym `AWD` pokazuje `form = "WW"` obok `winStreak = 0`. Obie liczby są uczciwe osobno
  (nie wiemy, czy wygrali), ale razem czytają się jak sprzeczność. Do rozstrzygnięcia z frontem:
  albo mecz o nieznanym wyniku dostaje własny znak w `form`, albo `@Schema` opisuje rozbieżność.
- [ ] **Żadne `FOOTBALL_SYNC_*` nie jest przekazywane do kontenera `app`.** `application.yaml` mapuje
  komplet pokręteł syncu na zmienne środowiskowe, ale jawna lista `environment:` w `docker-compose.yml`
  nie zawiera **ani jednego** z nich — łącznie z `FOOTBALL_SYNC_LEAGUES`, które przy uruchomieniu
  produkcyjnym trzeba ustawić. Dziś jedyną drogą jest edycja yamla w obrazie.
- [ ] **`CANDIDATE_ORDER` rozpakowuje nullowalne `Integer`** (`FixtureController`,
  `comparingInt(seasonGoals + seasonAssists)`). Dziś nie wybucha, bo sortuje wyłącznie listę
  z `fixtureSquads`, gdzie jest `getOrDefault(..., 0)` — ale bliźniaczy producent
  `FootballApiImpl.toCandidate` przepuszcza `row.getGoals()` wprost, a te kolumny są nullowalne
  od 2026-08-23. Mina czeka na pierwszego, kto posortuje tym komparatorem `competitionPlayers`.

---

## 3a. Mock API-Football i kolekcje `http/` (przegląd PR #12)

Wszystko zweryfikowane w kodzie na `master` i **nienaniesione** — sesja skończyła się na spisaniu.
To narzędzia deweloperskie, więc nic z tego nie boli użytkownika; boli nas, bo mock istnieje po to,
żeby dało się w dev uruchomić najtrudniejsze ścieżki aplikacji, a części z nich uruchomić się nie da.
Pozycje są niezależne, można brać w dowolnej kolejności.

**Najwięcej warte — mock nie odtwarza tego, po co powstał:**

- [ ] **Limit zapytań jest atrapą.** `server.js` `handle()` nigdy nie porównuje `requestsToday`
  z `config.dailyLimit`, więc pula dzienna nigdy nie kończy się 429; jedyne 429 daje magiczny klucz
  `force-429`. Nagłówki minutowe są zabetonowane (`X-RateLimit-Limit: 450`,
  `X-RateLimit-Remaining: 449`), a `ApiFootballLoggingInterceptor` czyta dokładnie te dwa.
  `dailyLimit` domyślnie **75000** zamiast realnych 100/dzień. Skutek: pułapka z §10 `CLAUDE.md`
  (`ApiFootballRateLimitException` dziedziczy po `ApiFootballException`, więc wspólny `catch` połyka
  429 i pętla dokłada zapytań) **nie da się przetestować** — a poprawialiśmy ją już dwa razy.
- [ ] **`/status` zużywa pulę dzienną.** `countRequest(nowMs)` leci przed dyspozytorem tras;
  `/healthz` jest wyjęty kilka linii wyżej, `/status` nie. §10 mówi wprost, że `/status` puli nie
  zużywa i dlatego nadaje się na health-check.
- [ ] **Świat nie umie odwołać meczu ani cofnąć gola** — `schedule.js` `statusAt` emituje wyłącznie
  `NS/1H/HT/2H/FT`, a `scoreAt` liczy widoczne zdarzenia, więc rośnie monotonicznie i `score.fulltime`
  zawsze jest wypełnione. Martwe w dev zostają: `FixtureCancelledEvent` → VOID,
  `FixtureResultCorrectedEvent` z `result_signature`, FINISHED bez wyniku → VOID (to, po co
  `MatchResult` trzyma `Integer` zamiast `int`) i strażnik z §7c „gol tylko gdy suma **wzrosła**",
  dopisany po tym, jak cofnięcie VAR 2:1 → 1:1 wysyłało push „GOL!". **To rozbudowa mocka, nie
  naprawa — czeka na decyzję, patrz §4.**
- [ ] **`/fixtures/lineups` oddaje pełną jedenastkę dla meczu przed gwizdkiem.** `lineupsJson(m)`
  jako jedyny sub-zasób nie dostaje `nowMs`, więc nie potrafi bramkować fazą; `statistics` i `events`
  zwracają puste poprawnie. §13 wymaga „200 z pustą treścią + `available`/`availableFrom`",
  a `http/typing.http` krok 7b opisuje stan, którego mock nigdy nie wyprodukuje.

**Ciche błędy w samym mocku:**

- [ ] **`last=0` i `last=abc` zwracają cały sezon** zamiast niczego (`handlers.js`): `int()` daje
  `null`, `?? 0` robi zero, a `slice(-0)` to `slice(0)`. Bliźniacze `next` ma ten sam zapis, ale
  `slice(0, 0)` daje pustkę — więc błąd jest asymetryczny i tym bardziej mylący. Prawdziwe
  API-Football odrzuca nieliczbowe `last`.
- [ ] **Nieliczbowa konfiguracja cicho wygasza świat.** `config.js`: `Math.max(10, Number('two'))`
  to `NaN`, więc `windowMs` jest `NaN`, każde porównanie okna fałszywe i `/fixtures` zwraca zero
  wyników **na zawsze** — a `/healthz` dalej mówi `ok`. `docker-compose.yml` podaje
  `MOCK_API_FOOTBALL_CYCLE_MINUTES` prosto z `.env`, więc wystarczy literówka. To samo `PORT`
  (`server.listen(NaN)` bierze losowy port) i `MOCK_DAILY_LIMIT`.
- [ ] **`/teams/statistics` nie waliduje `season`** — `/standings` i `topPlayersRoute` walidują przez
  `seasonYears(nowMs).includes(...)`, ta trasa jest wyjątkiem. `season=1999` albo `season=notanumber`
  zwraca zmyśloną tabelę, a po drodze `Date.UTC(null, 0, 1)` daje 1900-01-01 i symuluje ~4380
  nieistniejących meczów z ujemnymi id, dopychając `matchCache` do progu czyszczenia.
- [ ] **`/players/squads` liczy wiek z `Date.now()` zamiast `nowMs`** — jedyny handler, który nie
  bierze zegara żądania, więc łamie regułę „świat = funkcja `(seed, czas)`" z §9. Każdy sąsiedni
  zasób (`/players/profiles`, `/coachs`, `/players`) używa `nowMs` do tego samego pola.
- [ ] **`weightedPick` potrafi wybrać element o wadze 0.** `rng.js`: przy `roll` równym dokładnie 0
  pierwsza iteracja liczy `roll -= 0` i `0 <= 0` jest prawdą, więc zwraca `items[0]` — a w
  `goalEvents` elementem zerowym jest **bramkarz** z wagą `SCORER_WEIGHTS.Goalkeeper = 0`. Gol wpada
  wtedy do `player_statistics`, rankingu strzelców i rozliczenia zakładu `SCORER`. Szansa ~2⁻³² na
  gol, poprawka to `roll < 0` (przelot do `return items[items.length - 1]` na końcu).
- [ ] **Kontuzje omijają połowę kadry.** `injuriesForMatch` losuje z `team.players.slice(14)`, a sloty
  to 1–2 bramkarze, 3–9 obrońcy, 10–17 pomocnicy, 18–22 napastnicy — więc kontuzja bramkarza jest
  nieosiągalna, a `/injuries?player=<slot ≤14>` zawsze zwraca zero. Do tego `pick` nie ma strażnika
  różnorodności, więc ten sam zawodnik może wypaść dwa razy w jednym meczu (`substitutionEvents`
  używa do tego `distinctPicks`).

**Wydajność mocka — dziś nie boli, ale wiadomo gdzie leży:**

- [ ] **`finishedSeasonMatches` buduje cały sezon przed sprawdzeniem cache'u** (`aggregates.js`),
  tylko po to, żeby jego długość trafiła do klucza — więc kosztowny przebieg leci też przy trafieniu
  w cache. `standings`, `playerAggregates` i `teamStatisticsJson` wołają go pierwszy. Ponieważ
  `playerSeasonStatisticsJson` woła `playerAggregates` per zawodnik, jeden sync statystyk
  (`PlayersByLeagueSeason`, 11 stron × 20) to ~220 pełnych przebudów sezonu. Klucz da się wyliczyć
  w O(1) z `seasonWindowRange` i `lastFinishedWindow`.
- [ ] **`matchCache` czyści się w całości po 20000 wpisów** (`simulation.js`) — dwie ligi × dwa sezony
  to już ~14 500 meczów, a `/fixtures/headtohead` i niewalidowane `/teams/statistics` dokładają
  resztę. Po przekroczeniu progu `clear()` wyrzuca też bieżący sezon i następne `/standings`
  przelicza od zera ~2900 meczów. Wystarczy LRU albo mapa per sezon.

**Kolekcje `http/`:**

- [ ] **`@today = 2026-07-26` jest zabetonowane** w `http/typing.http`, w pliku, którego nagłówek
  mówi „the mock world moves in real time, so never hardcode them". Data jest już przeterminowana,
  więc kroki 4, 4-bis, 5 i 13 zwracają pustkę i czytają się jak zepsuty endpoint zamiast jak nieświeża
  zmienna. To samo `month=2026-07` w kroku 4e. Reszta pliku używa konwencji `REPLACE_WITH_...`.
- [ ] **Brak requestu na `PUT /api/groups/{groupId}`** (zmiana nazwy i śledzonych rozgrywek), mimo że
  §12 `CLAUDE.md` wymaga wpisu w `http/` dla każdego endpointu, a `typing.http` pokrywa wszystkie
  pozostałe trasy grup. Akurat ten endpoint kasował ostatnio rozgrywki przy zmianie nazwy, czyli
  najbardziej potrzebował ręcznej reprodukcji.

---

## 4. Czeka na decyzję produktową

Nic z tego nie ruszamy bez odpowiedzi. Pełne uzasadnienia: `api-widoki-profil.md` §7.

- [ ] **`O-3` Odznaki i osiągnięcia** — co, za co, jakie progi. Największy kawałek: **nowy moduł**
  karmiony zdarzeniami (`predictions` ma już pięć zależności).
- [ ] **`O-4` Awatar** — upload własny (potrzebny storage) czy zestaw gotowych.
- [ ] **`O-5` Eksport danych (RODO)** — gdzie ląduje plik, jak długo żyje link, co obejmuje.
  Makieta obiecuje „Grupy i wiadomości", a **wiadomości w produkcie nie istnieją**.
- [ ] **Krótki kod zaproszenia** (`FIPLY-7X3K`) zamiast UUID grupy — nowa kolumna, unikalność,
  wygasanie. Albo rezygnacja i zostaje sam link.
- [ ] **Zgłoszenie i wyciszenie użytkownika** — nie ma czatu ani treści od innych graczy, więc
  najpierw: **co wyciszamy** i gdzie trafia zgłoszenie (nie ma panelu admina ani ról).
- [ ] **Porównanie dwóch graczy na sumie punktów** — dziś `compare/{userId}` działa tylko w obrębie
  meczu; totale to inna reguła widoczności.
- [ ] **Czy mock ma symulować odwołania, brak wyniku i korekty w dół** (przegląd PR #12; pytanie
  zadane użytkownikowi, sesja skończyła się przed odpowiedzią). To **jedyna** droga, żeby ścieżki
  VOID z §5 i strażnik „gol tylko gdy suma wzrosła" z §7c dały się w ogóle uruchomić w dev — dziś są
  martwe. Koszt: mecze zaczną się w dev odwoływać i zmieniać wynik wstecz, co przy demonstrowaniu
  aplikacji bywa mylące. Warianty: włączyć na stałe, schować za zmienną (`MOCK_CHAOS=true`), albo
  zostawić i testować te ścieżki wyłącznie testami integracyjnymi.
- [ ] **Model przejęcia urządzenia** (przegląd PR #8). `PUT /api/me/devices` przepina istniejący
  token na wołającego — bez dowodu, że ma to urządzenie. Kto zdobędzie cudzy token, przejmuje kanał
  push: ofiara cichnie, napastnik dostaje jej powiadomienia. Dokumentacja opisuje to jako celowe
  („moves it to the caller"), i **jest** potrzebne, gdy dwie osoby logują się na jednym telefonie.
  Do rozstrzygnięcia: czy przepięcie wymaga potwierdzenia, czy token wiążemy z sesją, która go
  zarejestrowała, czy zostaje jak jest, skoro token i tak nie wychodzi już query stringiem.
- [ ] **Odwoływalność zaproszenia do grupy.** `removeMember` kasuje członkostwo, ale `join` nie ma
  listy wykluczonych, a id grupy **jest** zaproszeniem i nigdy się nie zmienia — wyrzucony gracz
  wraca tym samym linkiem. Wyjścia: krótki kod zaproszenia z rotacją (siedzi już wyżej w tej
  sekcji), lista wykluczeń, albo zatwierdzanie wejścia przez właściciela.
- [ ] **Polityka `INVALID_ARGUMENT` przy kasowaniu tokenów.** `CLAUDE.md` §7c mówi „kasujemy tylko na
  `UNREGISTERED`/`INVALID_ARGUMENT`", ale ten drugi **nie jest** błędem per token — FCM zwraca go też
  za wadliwy payload, więc jedna zła wysyłka mogłaby wyrejestrować całą paczkę 500 urządzeń naraz.
  Pusty blok `Notification` (główny podejrzany) już zniknął, co ryzyko zmniejsza, ale reguła stoi
  niezmieniona. Decyzja: zostawić, zawęzić do `UNREGISTERED`, czy kasować dopiero po N odrzuceniach.
- [ ] **Co znaczy „zwycięzca" i „spadkowicz" w rozgrywkach grupowych.** Dostępność rynków wynika
  z obecności `standings`, a rozgrywka grupowa tabelę ma — dostaje więc komplet 6 rynków, w tym
  „spadkowicz", który w fazie grupowej nic nie znaczy. Sortowanie tabeli poprawione (przegląd PR #6),
  więc `getFirst()`/`getLast()` są już deterministyczne, ale **sens pozostaje otwarty**: albo
  rozgrywki grupowe dostają węższy zestaw rynków, albo definiujemy te dwa inaczej.
- [ ] **Filtr `RESOLVED` pokazuje mecze, których gracz nie obstawiał** — asymetria wobec `PLACED`
  (test przypina obecne zachowanie). Wszystkie rozstrzygnięte czy tylko moje?
- [ ] **Różne rulesety per grupa** — `pointsPerGroup` to zakłada, ale w bazie jest jeden wiersz
  `Default` i nie ma CRUD-u. Z tego wisi też wybór rulesetu przy tworzeniu grupy.
- [ ] **`O-7` Język** — kolumna w `users` (maile z kodem w języku usera) czy ustawienie frontowe.
- [ ] **`O-8` „Zgłoś błąd"** — link czy endpoint.
- [ ] **`U3` Zasady punktacji** — tekst w aplikacji czy `GET /api/scoring-rules` z rulesetu.
- [ ] **`Achievement.rewardPoints`** → punkty rankingowe czy waluta (wróci przy `O-3`).

---

## 5. Operacyjne

- [ ] **Weryfikacja pusha na prawdziwym telefonie** — potwierdzone jest tylko uwierzytelnienie
  w FCM (400 na zły token, nie 401/403). Dostarczenie i kasowanie tokenów po `UNREGISTERED`
  wymaga urządzenia. Przy okazji: nowy klucz `push.settled.void.*` musi mieć napis w aplikacji.
- [ ] **Front: sprawdzić `/v3/api-docs`** — schemat ma deklarować `application/json` zamiast `*/*`,
  a katalog ma być bez kłódki.
- [ ] **Strzałki trendu w rankingu meczu** — pole jest w kontrakcie i zawsze `null`; wymaga
  snapshotu pozycji sprzed rozliczenia. Nic nie blokuje.
- [ ] **Materializacja punktów grupowych** — dziś liczone na odczyt (`CLAUDE.md` §5).

Stos PR-ów przebudowuje się skryptem z katalogu roboczego sesji (`scratchpad/rebuild_prs.py`):
buduje dziewięć gałęzi od `main`, wypycha `--force-with-lease` i weryfikuje, że ostatnia różni się
od `master` **wyłącznie plikami dokumentacji**. ⚠️ Ten warunek już raz przepuścił zgubiony plik —
szczegóły przy tabeli w §1.

---

## 6. Historia

Etapy 0–7 zamknięte (decyzje, szlif kontraktu, fundament danych, pionowe ekranu meczu, warstwa
społeczna i leaderboardy, rynki sezonowe, powiadomienia i CRUD grup, profil). Dług przedprodukcyjny
z `review.md` również — łącznie z maskowaniem PII w logach i `@Max` na wyniku (`T6`).
Reguły, które z tego zostały, żyją w `CLAUDE.md`, kontrakty ekranów w `api-widoki.md`
i `api-widoki-profil.md`. **`review.md` i `architektura-przeglad.md` są archiwalne** — jedyna
otwarta pozycja z tego drugiego to `CurrentUserPort` (§3).

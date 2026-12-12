# Reguły scoringu (§5)

Wydzielone z `CLAUDE.md` 2026-10-11 bez zmian treści. Numery paragrafów (§) zostały, więc odwołania między plikami dalej działają — mapa w `CLAUDE.md`.

## 5. REGUŁY SCORINGU (serce aplikacji — czytaj uważnie)

**DECYZJA (2026-07-05): MVP = punktacja STAŁA; kursy wracają POST-MVP.**

- **Punktacja stała** (decyzja usera 2026-09-25). Zakłady meczowe z `PointRuleset` (domyślny
  `isDefault = true`, seed w `V4`): dokładny wynik = **4 pkt**; sam poprawny rezultat (zwycięzca/remis)
  = **2 pkt** (nigdy oba naraz); strzelec = **2**; asysta = **2**; kartki = **1**. Pudło = 0, **nigdy ujemne**.
- **Punktacja jest jedna dla wszystkich i API jej nie zmienia** (decyzja usera 2026-09-28). Własnej
  punktacji grupy **nie ma**: zniknęły `/api/groups/{id}/scoring-rules` (odczyt, zapis i reset),
  `groups.ruleset_id` i `pointsPerGroup` w wyniku typu. W `point_rulesets` jest wyłącznie wiersz domyślny,
  a stawki zmienia **migracja**, nie endpoint — nikt, łącznie z właścicielem grupy i adminem, nie przestawi
  ich z aplikacji. Pilnuje tego `OpenApiContractTest` (jedyna operacja ze `scoring-rules` w ścieżce to
  publiczny `GET /api/scoring-rules`). Nie przywracaj żadnego z tych endpointów bez nowej decyzji.
- **Rynki sezonowe mają własną tabelę, niezależną od rulesetu** — `groups.SeasonMarketScoring`,
  `switch` bez `default`, więc nowy rynek bez ceny się nie skompiluje. Cena zależy od rynku i od tego,
  czy rozgrywki rozstrzyga finał (`decidedByFinal`):

  | rynek | liga (np. La Liga) | rozgrywki z finałem (puchar, LM/LE/LK) |
  |---|---|---|
  | `COMPETITION_WINNER` | 30 | 20 (zwycięzca finału) |
  | `RUNNER_UP` | — | 10 (przegrany finalista) |
  | `WORST_RELEGATED` | 15 | — |
  | `LEAGUE_PHASE_WINNER` / `LEAGUE_PHASE_LAST` | — | 30 / 15 (jak mistrz i spadkowicz ligi) |
  | `TOP_SCORER` | 20 | 20 |
  | `TOP_ASSISTS`, `MOST_CLEAN_SHEETS_GK`, `MOST_CLEAN_SHEETS_DEF` | 10 | 10 |

- **Rynek, którego dane nigdy nie rozstrzygnęły, idzie na `VOID`** (decyzja usera 2026-11-11, D-2). Sezon jest
  zakończony (jak w D-6), a dla danego rynku nie ma zwycięzcy przez 30 dni od dnia ostatniego meczu
  (`SeasonOutcome.lastMatchDay`, nie `end_date`, który bywa za wczesny). Wtedy `SeasonMarketResolver` stawia typom
  `PENDING` tego rynku `VOID` z zerem punktów, więc nie psują skuteczności. Wcześniej wisiały jako oczekujące na zawsze.
  Rynek dostaje też znacznik w `season_market_voids` (2026-11-11, prośba Patryka). Odczyty liczą go jako
  rozstrzygnięty: status `RESOLVED` z pustym `results` i `SeasonMarketRow.resolved = true`. Bez znacznika wiersz
  w zakładce „Sezonowe” czekał na rozliczenie na zawsze. Znacznik dostaje każdy typ rynku bez zwycięzcy, także
  rynek, którego nikt nie typował. Gdy zwycięzca przyjdzie później, resolver kasuje znacznik i przelicza typy.
  Ta sama droga domyka typ na rynku, który zniknął z oferty: spadkowicz w lidze bez spadków (np. MLS) nie dostaje
  zwycięzcy, więc jego typy idą na `VOID` miesiąc po ostatnim meczu (#47).

  Tabeli **nie ma w `point_rulesets`** (kolumna `season_market_points` wypadła): rynek płaci wszędzie
  tyle samo. `/api/scoring-rules` pokazuje tabelę
  (`seasonMarkets`), a karta rynku niesie `pointsForHit` policzone dla swoich rozgrywek — aplikacja nie
  składa ceny sama z `decidedByFinal`, bo reguła gry ma jedną implementację (ta sama zasada co przy
  `livePoints`, §11).
- **Kartki (bucket), na cały mecz — obie drużyny razem, każde zdarzenie kartkowe osobno** (decyzja
  usera 2026-09-24, wdrożone 2026-09-28): od 2026-12-12 (prośba aplikacji) `ZERO_TO_ONE` = 0–1,
  `TWO_TO_FOUR` = 2–4, `FIVE_OR_MORE` = ≥5 (dokładnie 5 → `FIVE_OR_MORE`). Stare `NONE` = 0
  i `ONE_TO_FOUR` = 1–4 **zostają w enumie**: postawione typy rozliczają się po staremu, a zapis
  przyjmuje je dalej, bo starsze wersje aplikacji wysyłają wszystkie typy naraz. Przedziały się nakładają,
  więc rozliczenie pyta `CardsBucket.covers(kartki)`, a rozkład (`live`) zaznacza **każdy** pasujący
  przedział — stary tylko wtedy, gdy ktoś go obstawił. Wartości są w bazie jako napisy bez CHECK-a,
  więc zmiana progów czy nazw nie ma migracji — **stara baza deweloperska z `UNDER_3`/`OVER_3` wymaga
  `docker compose down -v`**.
- **„Brak strzelca” / „Brak asystenta”** (prośba aplikacji 2026-12-12): typ `SCORER`/`ASSIST` bez gracza
  (`predicted_player_api_id` = `null`, V55 zdjęło wymóg z CHECK-a). Zapis `noScorer`/`noAssist: true`
  zamiast id; razem z id to 400, a zmiana gracz ↔ brak nadpisuje ten sam typ. Trafiony, gdy nie padł
  gol liczony strzelcom (`isScoringGoal`: dogrywka tak, seria i samobój nie — 1:0 po samobóju trafia),
  a „brak asystenta”, gdy żaden taki gol nie miał asysty (id **albo** samo nazwisko). Gol lub asysta bez
  rozpoznanego zawodnika liczy się dalej, więc pusty `scorerApiIds` nie wystarcza — liczy to
  `FixtureResultSnapshot.anyScorerGoal/anyAssistedGoal`. **Gol na tablicy (90 min) bez zdarzenia**
  (brak `events`, opóźnienie live) liczy się jak gol z asystą — brak danych nie może dać trafienia.
  Punkty te same: 2 i 2.
- **Strzelec/asysta:** karny **się liczy**; gol samobójczy i niestrzelony karny **NIE**.
  AET/PEN rozliczane po wyniku z 90 minut (`score.fulltime` → `fulltime_home/away`).
  ⚠️ **Karny z SERII rzutów karnych nie liczy się w ogóle** (2026-09-13). Karny w grze zmienia wynik,
  a konwersja w serii rozstrzyga tylko awans — więc zaliczanie jej strzelcowi przeczyłoby zdaniu
  wyżej: obstawiający dostawałby trafienie za gola, którego nie widać na tablicy, z której liczymy
  zakład na wynik. Rozróżnia je **wyłącznie `fixture_events.comments`** (`"Penalty Shootout"`);
  `detail` mówi w obu przypadkach `Penalty`, a minuta nie pomaga, bo gol w dogrywce **ma się liczyć**.
  Regułę trzyma `FixtureEvent.isScoringGoal()` i **te same zapytania agregujące**
  (`countSeasonGoals`/`countSeasonAssists` dostają `SHOOTOUT_COMMENT` parametrem, tak samo jak
  `NON_SCORING_GOAL_DETAILS`) — trafienie tylko w jedną z tych dwóch ścieżek rozjeżdża kartę meczu
  z koroną strzelców.
  ⚠️ **Nie zweryfikowane na produkcyjnym API** — dokumentacja dostawcy jest za Cloudflare, a mock
  serii karnych nie modeluje (`comments` zawsze `null`). Filtr jest celowo **fail-safe**: jeśli
  dostawca tych zdarzeń nie wysyła albo nazywa je inaczej, nic nie odsiewa i zachowanie zostaje
  dzisiejsze. Przy pierwszym finale po karnych warto zajrzeć w `fixture_events.comments`
  i dopisać brzmienie, jeśli jest inne.
  Ten sam znacznik rysuje oś czasu (2026-09-24): `FixtureEventInfo.period` to `FIRST_HALF`/`SECOND_HALF`/
  `EXTRA_TIME` z minuty i **`PENALTIES` wyłącznie z `comments`**, kopnięcia serii idą na końcu w kolejności
  wykonania (wszystkie mają minutę 120, więc rozstrzyga kolejność zapisu), a `FixtureDetailView` niesie
  karne i `extraTime` ze statusu dostawcy (`ET`/`BT`/`P`/`AET`/`PEN`), bo dogrywka bez zdarzeń po 90.
  minucie inaczej byłaby niewidoczna.
- **Kursy = POST-MVP:** schema jest forward-compatible (`user_predictions.odd_snapshot
  NUMERIC NULL`, `point_rulesets.odd_multiplier NUMERIC NULL`, `odds_bookmaker_api_id NULL`).
  W MVP NIE liczymy punktów z kursów; przejście na `round(oddSnapshot * oddMultiplier)`
  ma się odbyć bez łamiącej migracji.
- **Jedna predykcja na `(user, mecz/sezon, type)` — NIE per grupa** (shared prediction).
  To rozwiązuje farming: globalny wynik liczony raz.
- **4 zakłady meczowe są NIEZALEŻNE** (decyzja 2026-07-28). Wynik nie jest obowiązkowy;
  „tylko strzelec" to poprawny zapis. Kontrakt zapisu: `homeGoals`/`awayGoals` **oba naraz
  albo żadne** (400), **min. jeden z 4 zakładów** (400). Pusty `{}` **NIE kasuje typu** —
  żeby zgubione ciało requestu nie wyczyściło 4/4.
- **Typ można zmienić, ale nie wycofać** (decyzja produktowa 2026-09-24). Pole pominięte w zapisie
  **zostawia zakład, jaki był** — dotyczy i meczu, i rynków sezonowych; `DELETE` typu nie powstanie.
  Przy rynkach sezonowych to nie kosmetyka: od kiedy terminy są per rynek (§11, 2026-09-06), zapis
  rynków finału w lutym nie może zawierać rynków zamkniętych w sierpniu, więc dawne „pominięty =
  usunięty" kasowało graczowi sierpniowe typy. Z tego samego powodu reguła „jeden klub nie może być
  naraz…" sprawdza **stan po zapisie** (zachowane typy plus nowe), a nie samą treść requestu.
- **Punkty liczone raz:** `globalPoints` wg domyślnego rulesetu; scoring zapisuje granularny `outcome`
  (`EXACT_HIT`/`WINNER_HIT`/`HIT`/`MISS`/`VOID`) + `globalPoints` na predykcji; suma zasila
  `User.points` przez event `UserPointsRecalculatedEvent` (**total absolutny**). Punktów grupowych
  osobno od globalnych **nie ma** — grupa różni się tylko tym, kogo i które rozgrywki liczy.
- **„Skuteczność" to punkty zdobyte ÷ maksimum możliwe z rozliczonych typów** (decyzja aplikacji 20, K70,
  wdrożone 2026-09-28; zastępuje „odsetek trafionych" z 2026-08-22). Samo trafienie rezultatu daje więc
  połowę dokładnego wyniku, a nie całe trafienie. Maksimum zapisuje rozliczenie na typie
  (`user_predictions.max_points`, `BetOutcome.maxPoints`): przy zakładzie meczowym to najlepszy wynik
  z rulesetu (`RulesetPoints.maxFor`), przy rynku sezonowym jego cena w tych rozgrywkach. Zapisane, a nie
  liczone na odczycie, bo cena rynku zależy od kształtu rozgrywek, a stawki może kiedyś zmienić migracja —
  stary typ zostaje wtedy z maksimum, z którym go rozliczono. `VOID` i typ nierozliczony wypadają z obu
  stron ułamka; brak rozliczonych typów = `accuracy` **`null`**, nie `0`.
  Kafelek rangi (`RankView.accuracy`) liczy tę samą skuteczność, ale **wyłącznie z typów meczowych
  z okna 50 ostatnich w sezonie rang** (§11, 2026-09-29) — rynki sezonowe do rangi nie wchodzą.
  **Typ wygrany (`wonPredictions`) to `result = WON`**, czyli każdy z punktami: `EXACT_HIT`, `WINNER_HIT`
  (sam zwycięzca w dokładnym wyniku, 2 z 4 pkt) i `HIT`. Jest w `RankView` (typy meczowe sezonu rang),
  w `ProfileStats` i w `CompetitionAccuracy` (życiowo, z rynkami sezonowymi, jak `predictions`); w `RankView`
  liczony na odczycie z typów sezonu, więc jest też przed pierwszą rangą. Skuteczności z całego sezonu rang
  **nie ma** — aplikacja przestała pokazywać procenty (2026-11-02), pola `accuracy` w API zostają.
  **Liczba typów na profilu (`ProfileStats.predictions`) ma tę samą podstawę** — tylko rozliczone,
  `WON` + `LOST` (decyzja produktowa 2026-09-24). Wcześniej liczyła każdy postawiony typ, a wiersze
  per rozgrywki tylko rozliczone, więc karta „Liczba typów" nie sumowała się do „Wytypowano łącznie".
  **Najdłuższa seria (`ProfileStats.longestPointsStreak`, decyzja aplikacji z 2026-09-23)** liczy **mecze**,
  nie typy: mecz jest w serii, gdy typy gracza na nim dały razem co najmniej punkt. Kolejność po gwizdku,
  mecz odwołany albo przełożony (same `VOID`) ani się nie liczy, ani serii nie przerywa, a nierozliczony
  jeszcze w niej nie jest. Seria jest życiowa, nie z okna rangi.
- **Dorobek zawodnika w sezonie to SUMA po klubach, nie pojedynczy wiersz** (poprawione 2026-08-30).
  `player_statistics` ma wiersz na `(sezon, klub, zawodnik)`, więc transfer w obrębie jednej ligi
  rozbija dorobek na dwa: bez `group by` 12 + 10 przegrywało z 15 i rynek `TOP_SCORER` (20 pkt)
  rozstrzygał się **na złego zawodnika**, a `/leaders` pokazywało go dwa razy. Każde pytanie
  o sezonowy dorobek grupuje po zawodniku i sumuje. **Transfer między ligami jest już rozdzielony
  z samego modelu** — sezon należy do ligi, więc obie korony liczą się niezależnie i można wygrać
  obie. Klub przy nazwisku (`/leaders`, picker rynku) to **obecny klub**: ten z wierszem statystyk w tym sezonie,
  w którego kadrze zawodnik jest (decyzja usera 2026-10-21 — Jordi Sánchez strzelił 6 dla Wisły i 3 dla Pogoni,
  gra w Pogoni, a ranking pokazywał go w Wiśle bez numeru). Gdy żadna kadra nie pasuje, klub to ten z większym
  dorobkiem (remis → więcej minut). Wybór klubu zmienia tylko to, co widać przy nazwisku: suma, kolejność
  i rozliczenie rynków zostają bez zmian.
- **Rynek może mieć kilku zwycięzców** (decyzja usera 2026-09-24, K24/K25, wdrożone 2026-09-28).
  Na czterech rynkach zawodniczych trafiają **wszyscy zawodnicy z najwyższym dorobkiem** — dawny
  tie-break „mniej minut" zniknął z rozliczenia (został tylko w kolejności `/leaders`). Na
  `WORST_RELEGATED` trafia **każdy bezpośredni spadkowicz**, choć nazwa rynku została, żeby nie łamać
  aplikacji. Bezpośredni = wiersz strefy `RELEGATION` **z tym samym opisem co ostatnie miejsce**:
  `QualificationZone` wrzuca do `RELEGATION` wszystko, co zawiera „relegation", razem z barażem o
  utrzymanie, a tabela nie mówi, jak baraż się skończył — więc barażowicz nie trafia nigdy (decyzja
  usera 2026-09-28). Reguła celowo nie zależy od brzmienia opisów, bo tych u dostawcy nie znamy;
  ⚠️ **jeśli dostawca opisuje baraż tak samo jak spadek, barażowicz trafi** — sprawdź przy pierwszym
  prawdziwym sezonie z barażem. Ostatnie miejsce bez opisu to stare zachowanie: spada tylko ono.
  Konsekwencje w modelu: `season_market_results` ma **wiersz na zwycięzcę** (unikat
  `NULLS NOT DISTINCT` na rynku i zwycięzcy), korekta wyniku zastępuje cały zbiór, a porównanie
  „czy coś się zmieniło" idzie na **zbiorach**, więc inna kolejność wierszy niczego nie przelicza.
  W kontrakcie `SeasonMarketView.results` jest listą, a flaga `winner` w rozkładzie stoi przy każdym z nich.

**Rozliczanie (`scoring`) MUSI być idempotentne** — mecz rozlicza się raz, nawet gdy job
poleci dwa razy. I odporne na korekty wyniku (VAR, walkower): zmiana wyniku po fakcie
(detekcja: `fixtures.result_signature`, SHA-256 z goli + strzelców/asyst + liczby kartek)
przelicza punkty i koryguje rankingi. Mecz odwołany → predykcje `VOID` (0 pkt).

**Mecz przerwany (`ABD`) nie jest odwołany — czeka 3 dni** (decyzja usera 2026-09-24). Przerwane mecze
bywają dokańczane pod tym samym id, a mapowanie `ABD` → `CANCELLED` voidowało je od razu: gracz
dostawał push „unieważniony", a po dograniu drugi, „zdobyłeś N", i dwie korekty rankingu. Dziś `ABD`
to osobny `FixtureStatus.ABANDONED`: nierozliczony (`isSettled()` fałszywe), typowanie zablokowane,
a dokończony mecz przychodzi jako `FT` i rozlicza się **raz**. Po 3 dniach (`ABANDONED_GRACE`,
przemiatanie w `LiveFixtureSyncService.sweepStaleFixtures`) przestajemy czekać: mecz przechodzi na
`CANCELLED` i leci `FixtureCancelledEvent`. ⚠️ **Ta decyzja jest trwała** — `FixtureMapper` nie
przywraca `ABANDONED`, gdy dostawca dalej raportuje `ABD`, bo inaczej każdy dzienny przelot sezonu
cofałby unieważnienie i przemiatanie voidowałoby mecz od nowa. Front dostaje nowy status
(`ABANDONED` w katalogu, `abandoned` na karcie w „Typach").

**Drugie źródło `VOID`: mecz FINISHED bez wyniku.** `FootballResultsPort.MatchResult` trzyma gole
jako **`Integer`, nie `int`** — celowo, żeby „nie znamy wyniku" dało się odróżnić od „padło 0:0".
Gdy oba są `null` (najbardziej prawdopodobne przy `AWD`/`WO`, które mapujemy na FINISHED),
`ScoringService` **voiduje** typy i loguje WARN, zamiast rozliczać je przeciw zmyślonemu 0:0 —
inaczej każdy, kto wytypował 0:0, dostawałby `EXACT_HIT` za mecz bez znanego wyniku.
Nie „upraszczaj" tego z powrotem do `int` z domyślnym zerem; to jest ta sama reguła co §6
„brak danej to `null`, nie `0`".

**Scoring nie pisze po tabeli predictions** — woła `PredictionScoringApi.applyOutcomes(...)`;
`predictions` persystuje i publikuje event punktowy. `users` aplikuje punkty tylko wtedy,
gdy `calculatedAt` z eventu jest **ściśle nowszy** niż `points_calculated_at` (wartownik
przeciw zdarzeniom nie po kolei).

⚠️ **Suma, którą niesie event, powstaje pod blokadą doradczą** (2026-09-24). Wartownik chroni
odbiorcę, ale nie naprawi sumy, która była nieaktualna już u źródła: dwa mecze kończące się w tej
samej minucie rozliczały się równolegle, każde liczyło sumę **przed commitem drugiego** (READ
COMMITTED), a wartownik przepuszczał późniejszą, czyli tę bez pierwszego meczu. Punkty ginęły do
następnego rozliczenia gracza, a po ostatniej kolejce na zawsze. Dziś `applyOutcomes` bierze
`pg_advisory_xact_lock(hashtext('points-settlement'))` **pierwszą instrukcją**, a `SeasonMarketResolver`
tę samą blokadę przed `publishPoints`, więc następne rozliczenie czyta sumę z poprzednim w środku,
a `calculatedAt` powstaje dopiero po jej uzyskaniu. Blokada jest globalna, bo rozliczeń jest
kilkadziesiąt na dobę. `RankService.recalculate` bierze osobną, **per gracz**, zanim przeczyta typy —
inaczej dwa pierwsze przeliczenia kolidowały na unikacie `player_rank_seasons`, a późniejsze nadpisywały
się nieaktualnym stanem. **Każdy nowy kod, który publikuje `UserPointsRecalculatedEvent`, liczy sumę pod
tą samą blokadą**; pilnuje tego `ConcurrentSettlementIntegrationTest`.

**`rescore` i `voidFixture` biorą tę blokadę, zanim przeczytają wynik meczu** (2026-11-15, audyt A8).
Wcześniej wynik czytało się przed blokadą: przeliczenie, które czekało w kolejce na inne, mogło po korekcie
zapisać punkty według starego wyniku, i to jako ostatnie. Dziś cała metoda jest jedną transakcją
(`PredictionScoringApi.holdSettlementLock`, `MANDATORY`), a odczyt po blokadzie widzi najnowszy zatwierdzony
wynik (READ COMMITTED). Pilnuje tego test w `ScoringIntegrationTest`.

**Pod blokadą zapis jest zbiorczy** (audyt 2026-11, C1): `applyOutcomes` czyta projekcję
`ScoredPrediction` (bez encji), pomija typy o tym samym wyniku i punktach, a resztę zapisuje jednym
`UPDATE … WHERE id IN` na każdą kombinację (wynik, punkty, maksimum), po 1000 id. `settled_at` bierze
`coalesce` (korekta nie przesuwa pierwszego znacznika), `updated_at` ustawiamy jawnie, bo bulk update omija
`@UpdateTimestamp`. Wcześniej był to jeden `UPDATE` na typ, czyli tysiące instrukcji pod globalną blokadą.

**Co noc wszystkie sumy są publikowane od nowa** (decyzja usera 2026-09-24, `PointsReconciliation`,
`predictions.points-reconciliation.cron`, domyślnie 04:45). Blokada zamyka przyczynę rozjazdu, ale
nie naprawia rozjazdu już powstałego, a ranking w Redisie nie miał żadnej ścieżki odbudowy: pusty
Redis znaczył pusty ranking aż do następnego rozliczenia **każdego** gracza z osobna. Job idzie
paczkami po 200 graczy z rozliczonymi typami (klucz `user_id`, bez `OFFSET`), każdą paczkę liczy pod
tą samą blokadą i publikuje `UserPointsRecalculatedEvent` z bieżącym `calculatedAt`. Źródłem jest
`predictions`, nie `users`, bo `UsersApi` punktów nie oddaje (§2). Wszyscy odbiorcy są idempotentni,
a odznaki i rangi reagują wyłącznie na zmianę, więc przebieg nie wysyła nikomu pusha — kosztuje za to
kilka zapisów na gracza, stąd pora nocna i ograniczona pula listenerów (§2b).

**Rozliczenie tylko na `FINISHED`.** Jeśli potrzebujesz „co jest prawdą w trakcie meczu"
(marker live), użyj `FootballApi.resultSnapshot(...)` w warstwie odczytu — **nie ruszaj
`ScoringService`**.

**Mecz przełożony (`PST`) WSTRZYMUJE typy, nie unieważnia ich; po nowym terminie gracz typuje od nowa**
(decyzja aplikacji 9, przyjęta przez usera 2026-10-05; zastępuje `VOID` z 2026-09-28). `FixtureSyncWriter`
ogłasza wejście w `POSTPONED` zdarzeniem `FixturePostponedEvent` i powrót z `POSTPONED` do `UPCOMING`
zdarzeniem `FixtureReopenedEvent`. Oba słucha `predictions` (`FixtureScheduleListener`); `scoring` przełożenia
nie widzi wcale. Pierwsze stempluje `user_predictions.held_at` na typach `PENDING` tego meczu i wysyła
obstawiającym `push.postponed.*` (`data.type = FIXTURE_POSTPONED`, przełącznik wyniku) — nic nie jest
rozliczone, więc aplikacja pokazuje „Wstrzymany”, a nie „Odwołane”. Drugie **kasuje** wstrzymane typy, więc
karta jest pusta, a nowe typy liczą się normalnie. Punktów to nie zmienia, więc nie leci
`UserPointsRecalculatedEvent`. Trzy rzeczy trzymają to przy zdrowiu:

- **Obaj odbiorcy sprawdzają bieżący stan, nie treść zdarzenia.** Wstrzymanie rusza wyłącznie mecz, który
  **wciąż** jest przełożony, a kasowanie tylko mecz, który **jest** `UPCOMING` — ponowienie (§2b) przychodzi
  po kilku minutach. Typ postawiony na nowy termin nigdy nie ma `held_at`, więc spóźnione kasowanie go nie
  dotknie. Push leci tylko za wiersze, które ten przebieg faktycznie ostemplował, więc druga dostawa milczy.
- **Zapis typu sam sprząta resztki.** Mecz otwarty z typem wstrzymanym może być wyłącznie przełożonym, więc
  `PredictionCommandService` kasuje takie wiersze przed zapisem.
- **Przejście `PST` → na żywo albo `FT` z pominięciem `NS` NIE otwiera meczu.** Nikt nie miał jak typować
  od nowa, więc wstrzymane typy rozliczają się normalnie z wynikiem — `scoring` bierze każdy typ meczu
  i o `held_at` nie wie.

Zdarzenia są **chude** (`com.fiply.shared.events`, `fixtureApiId` + `occurredAt`) i jest ich dziesięć:
`FixtureFinishedEvent`, `FixtureResultCorrectedEvent`, `FixtureCancelledEvent`,
`FixturePostponedEvent` i `FixtureReopenedEvent` (mecz przełożony i jego nowy termin, wyżej),
`FixtureKickedOffEvent` (pierwszy gwizdek, push o starcie meczu, §7c),
`FixtureScoreChangedEvent` (gol na żywo, §7c), `FixtureRescheduledEvent` (przesunięty gwizdek, §6),
`UserPointsRecalculatedEvent(userId, totalPoints, calculatedAt)` oraz
`UserDeletedEvent(userId, occurredAt)` (§7e). Konsument dociąga
aktualną prawdę przez własny port — stąd idempotencja i odporność na kolejność.

Enumy gry w `com.fiply.shared.game` (pięć): `BetType` (`EXACT_SCORE`/`SCORER`/`ASSIST`/`CARDS`),
`PredictionOutcome`, `CardsBucket`, `PredictionScope` oraz `SeasonMarketType` — rynki sezonowe
mają **własny enum i własną kolumnę `market_type`**, `BetType` zostaje meczowy.

---


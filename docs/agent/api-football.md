# Klient API-Football (§10)

Wydzielone z `CLAUDE.md` 2026-10-11 bez zmian treści. Numery paragrafów (§) zostały, więc odwołania między plikami dalej działają — mapa w `CLAUDE.md`.

## 10. Warstwa klienta API-Football

Wszystko w `com.fiply.football.internal.client` (niewidoczne dla innych modułów).

Warstwy: **API JSON → DTO → mapper → encja JPA**. Żelazna zasada: **DTO ≠ encja.**
DTO odwzorowuje brzydki kształt API (nullable, snake_case), encja to nasz czysty model.
Nigdy nie używaj DTO jako encji.

Struktura: `ApiFootballClient` + `ApiResponse<T>` + `Paging` w korzeniu; `config/`
(`RestClient` na JDK `HttpClient`, nagłówek `x-apisports-key`, timeouty,
`ApiFootballRateLimitInterceptor` — dławi i loguje limity, **NIGDY klucza**);
`exception/`; `dto/<zasób>/` + `dto/common/`.

Reguły DTO (pod pułapki API i scoring §5/§6):
- **`odd` zostaje `String`** w DTO → `BigDecimal` dopiero w mapperze.
- **`value` w oddsach i `fixtures/statistics` = `Object`** (raz liczba, raz `"62%"`, raz `null`).
  Wartość nieparsowalna → `null`, nie wysypanie syncu.
- `@JsonIgnoreProperties(ignoreUnknown = true)` na każdym rekordzie.
- Pole JSON `for` (słowo kluczowe Javy) → `@JsonProperty("for")` **na komponencie rekordu**
  (nie jawny konstruktor — Sonar S6207). Daty: `OffsetDateTime`/`LocalDate`.
- Każdy nowy zasób = nowy gateway, który zna swój `path` i woła
  `ApiFootballClient.get(...)` lub `getAllPages(...)`.
- **DTO bez gatewaya nie trzymamy** (2026-09-13). Skasowane: `CoachDto`, `TeamStatisticsDto`,
  `FixturePlayersDto`, `TransferDto`, `PlayerProfileDto`. To **nie** są braki dostawcy — te endpointy
  istnieją; my ich nie wołamy, bo żaden widok o nie nie prosi, a mapowanie, którego nic nie
  wykonuje, nikt nie sprawdzi z realną odpowiedzią i cicho się zestarzeje.
  ⚠️ **Trenera mamy i to za darmo** — `/fixtures/lineups` niesie zagnieżdżone
  `coach {id, name, photo}` (`LineupDto.Coach`, zapisywane w `fixture_lineups.coach_*`), więc
  `CoachDto` był drugą, płatną drogą (1 zapytanie na trenera) po dane, których nikt nie chce:
  wiek, wzrost, wagę i przebieg kariery. Nie odtwarzaj go „bo brakuje trenera".
  Podobnie forma liczy się z meczów, nie z `/teams/statistics`: z **naszych** `fixtures`, uzupełnionych
  ostatnimi meczami od dostawcy (wyjątek niżej).
  **Forma i mecze bezpośrednie to stan sprzed oglądanego meczu** (decyzja produktowa 2026-09-24): zapytania
  biorą mecze rozegrane przed jego gwizdkiem, więc karta meczu sprzed miesięcy pokazuje formę, z jaką
  drużyny do niego przystępowały, a nie dzisiejszą — łącznie z tym, że sam mecz nie wlicza się do swojej
  formy. „Potencjał" (`fixture_predictions`) i tak jest przedmeczowy, bo dostawca liczy go per mecz.
  **Potencjał pobieramy tydzień przed meczem i odświeżamy co 12 h** (decyzja usera 2026-10-28; wcześniej raz,
  dobę przed meczem, i już bez odświeżania). `FixturePredictionSyncService` co 30 min bierze mecze `UPCOMING`
  w ciągu 7 dni i woła `/predictions` dla tych bez zapisu albo z `fetched_at` starszym niż 12 h. Licz na to
  `fetched_at`, nie `updated_at`: `@UpdateTimestamp` nie ruszy się, gdy dostawca odda te same liczby, a wtedy
  mecz wracałby co 30 min. **Pusta odpowiedź też zostawia wiersz** (same `null`-e, tylko `fetched_at`; audyt 2026-11,
  C10), bo bez niego mecz bez potencjału był pytany co 30 min przez cały tydzień. Odczyt (`FixtureFormAssembler`)
  traktuje taki wiersz jak brak potencjału (`hasForecast()`). Koszt: ok. 14 zapytań na mecz w tygodniu przed nim, przy 11 ligach ok. 200–300 na dobę.
  **Wyjątek: mecze bezpośrednie sięgają poza naszą bazę** (decyzja usera 2026-10-14). Z samych `fixtures`
  para miała w październiku 0–1 mecz, bo trzymamy tylko bieżący sezon. `HeadToHeadSyncService` co 30 min
  bierze mecze `UPCOMING` w ciągu 7 dni (od 2026-10-14; było 48 h, ale mecz da się typować wcześniej, a H2H
było puste) i dla każdej **pary** (A–B = B–A) woła
  `/fixtures/headtohead?h2h=A-B&last=10`: jedno zapytanie na parę, ponownie najwcześniej po 7 dniach.
  Zapisuje tylko mecze zakończone i **bez sparingów** (nazwa rozgrywek z „Friendl…”; `h2h` z `/predictions`
  odpada, bo ma najwyżej 5 meczów razem ze sparingami i duplikatami). Odczyt łączy nasze mecze z zapisanymi,
  nasza kopia wygrywa przy tym samym `apiId`, a z całości bierze **5 najnowszych sprzed gwizdka**. Mecze
  nie trafiają do `fixtures`, więc nie wchodzą w formę, rozliczenia ani pushe.
  **Forma też sięga poza naszą bazę** (decyzja usera 2026-10-21). Drużyna z LM, której ligi nie śledzimy, miała
  w formie same mecze LM rozłożone na miesiące, a na początku sezonu każda drużyna miała ich mniej niż 5.
  `TeamFormSyncService` co 30 min bierze drużyny meczów `UPCOMING` w ciągu 7 dni i woła
  `/fixtures?team=X&last=10` (jedno zapytanie na drużynę, ponownie najwcześniej po dobie, bo forma zmienia się
  po każdym meczu), ale **tylko wtedy, gdy nasze mecze nie wystarczają**: przed jej najbliższym meczem ma ich
  mniej niż 5 albo piąty jest starszy niż 40 dni. Drużyna z pokrytą ligą nic więc nie kosztuje; w tygodniu
  pucharowym to kilkadziesiąt zapytań na dobę. Filtr jak przy H2H (zakończone, bez sparingów, wspólny
  `ProviderMatches`). Odczyt łączy nasze mecze z zapisanymi tak samo jak H2H (nasza kopia wygrywa, 5 najnowszych
  sprzed gwizdka), filtr rozgrywek i chipy `availableCompetitions` obejmują oba źródła. Przeciwnik spoza `teams`
  dostaje nazwę i herb ze snapshotu, `code = null`. Mecze nie trafiają do `fixtures`, więc nie liczą się nigdzie
  poza samą formą (punkty, rangi, tabela, statystyki, „Potencjał” — ten liczy dostawca na swoich danych).
  Ograniczenie jak przy H2H: karta meczu sprzed tygodni dostaje z tego źródła tylko to, co pobraliśmy przed nim.
  **Oddsowa piątka zostaje** (`OddsDto`, `OddsLiveDto`, `OddsMappingDto`, `BetTypeDto`,
  `BookmakerDto`) — tam „nieużywane" znaczy „przygotowane pod post-MVP" (§5), a nie „zapomniane".

**Zasób listowy → ZAWSZE `getAllPages(...)`, nigdy `get(...)`.** API-Football paginuje, a rozmiar
strony **różni się per endpoint**: `/players` co 20, `/odds` co 10, `/odds/mapping` co 100,
`/players/profiles` co 250. `get` widzi tylko pierwszą stronę — braki wyglądają jak „liga ma mniej
zawodników", nie jak błąd. `getAllPages` chodzi do `paging.total`, z limitem
`apifootball.max-pages` i WARN-em, gdy limit uciął dane. `get` zostaje wyłącznie
dla zapytań z natury jednowynikowych (`?id=`, `?team=`, `?fixture=`, `/status`).

⚠️ **Pierwsza strona nigdy nie niesie `page`** (poprawione 2026-09-24). `/fixtures` i `/leagues`
u dostawcy nie paginują i na `page=1` odpowiadają **HTTP 200** z `errors: {"page": "The Page field
do not exist."}`, a `getAllPages` doklejał `page` do każdego żądania — produkcja wstałaby bez meczów,
bez pollingu na żywo i bez drużyn, przy zielonych testach, bo mock przyjmował `page` wszędzie.
Dziś pierwsze żądanie idzie z gołym zapytaniem, a `page=N` dokładamy wyłącznie od N = 2 i tylko
wtedy, gdy `paging.total` poprzedniej odpowiedzi to przewiduje. Mock odrzuca `page` na `/fixtures`
i `/leagues` tak samo jak dostawca; na pozostałych endpointach brzmienia nie znamy, więc go tam
nie zmyślamy.

⚠️ **Default `max-pages` to 60, nie 20** (poprawione 2026-09-13). Realna liga to 20 klubów
× ~28 zawodników **z występami**, czyli ~550 wierszy, czyli **28–35 stron** po 20. Przy limicie 20
sync brał 400 z 550 i **cicho gubił resztę** — a `/players` nie deklaruje żadnego porządku, więc
król strzelców potrafił siedzieć na stronie 27. Rozstrzygało to rynki `TOP_SCORER` i `TOP_ASSIST`
(20 i 10 pkt) **na złym zawodniku**, a `/leaders` pokazywało niepełną ligę. WARN o obcięciu leciał
od początku i nikt go nie czytał — dlatego limit ma być z zapasem, a nie „w sam raz".
**Od 2026-10-15 default to 200**: puchary z eliminacjami są kilka razy większe niż liga. Liga Konferencji
2026 ma 165 klubów, a na prodzie miała w bazie równo 1 200 zawodników, czyli 60 × 20 — limit uciął resztę
tak samo jak kiedyś w lidze (Liga Mistrzów: 1 260, bo kolejne noce dopisywały różne kawałki).

**Zakończonego sezonu nie odpytujemy co noc** (2026-10-15). `SeasonProgress.concluded`: `end_date` od dostawcy
minął ponad 7 dni temu **i** w bazie nie ma meczu `UPCOMING`, `LIVE` ani `PST` (sam koniec według dostawcy nie
wystarcza — przełożony finał trzyma sezon otwarty). Taki sezon pomija terminarz, okno meczów i statystyki
zawodników, gdy już je mamy. Mundial 2026 i Euro 2024 zostają w `FOOTBALL_SYNC_LEAGUES` (rynki i historia)
i kosztowały ~180 zapytań dziennie za dane, które się już nie zmienią. Nowa edycja dostaje flagę `current`
z `/leagues` (to zapytanie zostaje), a sezon bez `end_date` nigdy nie uchodzi za zakończony.

**Dzienny koszt przy 11 ligach (szacunek 2026-10-15, plan PRO 7 500/dobę):** ~700 w nocnym bloku (składy
~220 po zmianach wyżej, `/players` ~430 przy limicie 200 stron, terminarz, ligi), okno meczów ~550–800,
polling na żywo ~1 na minutę z meczem (2, gdy gra naraz ponad 20), plus ~5 na mecz (zdarzenia, korekta,
prognoza, H2H, składy i statystyki paczkami) i ok. 200–300 na odświeżanie potencjału (od 2026-10-28). Najcięższa sobota (~40 meczów od 12:30 do 22:45) to ~2 500–2 800,
czyli poniżej 40% puli. Pierwsze źródło do sprawdzenia przy zmianie: `GET /api/admin/sync/quota` wieczorem.

**Limit planu darmowego to 100 requestów/dzień.** Dlatego statystyki zawodników chodzą
**cronem dziennym**, nie fixed-delay (~30 requestów na ligę na przebieg).

⚠️ **Wpis `statistics` z `/players` zapisujemy tylko wtedy, gdy należy do pytanej rozgrywki**
(2026-09-13). Pytamy `?league=X&season=Y`, ale odpowiedź nie jest kontraktowo zawężona do X, a wpis
z innej rozgrywki zapisany przeciwko temu sezonowi psuje dokładnie to, przed czym broni reguła
„dorobek to SUMA po klubach" (§5) — rynek `TOP_SCORER` (20 pkt) rozstrzygnąłby się na doliczonym
dorobku z innych rozgrywek. `belongsToAnotherCompetition` odrzuca wyłącznie **jawną** niezgodność
id ligi albo roku; brak bloku `league` przepuszczamy, bo odpowiedź na `?league=X` i tak jest o X,
a fail-closed gubiłby tu realne wiersze.

**Start aplikacji nie pobiera składów, które już mamy** (2026-09-13). `ReferenceSyncService` chodzi
przy `ApplicationReadyEvent` **i** cronem, a squady to ~20 z ~22 zapytań na ligę — czyli każdy deploy
kosztował tyle, co cała dobowa synchronizacja referencyjna. Przy starcie pomijamy drużynę, która ma
już jakiegokolwiek zawodnika (`existsByTeam_ApiId`); świeże wdrożenie z pustą bazą pobiera wszystko
normalnie, a transfery i tak dociąga **codzienny** przebieg.
**Codzienny przebieg odświeża składy tylko drużyn, którym został mecz** (2026-10-15): mecz `UPCOMING`, `LIVE` albo
`PST` w tym sezonie (`SeasonProgress.teamsStillToPlay`). Drużyna bez składu w bazie dostaje go zawsze. Puchary
i zakończone turnieje miały ponad 300 drużyn, które już nie grają (165 klubów Ligi Konferencji razem
z eliminacjami, 72 reprezentacje z Mundialu i Euro), i każdej codziennie pobieraliśmy skład. Ręczne
`POST /api/admin/sync/squads` odświeża wszystkie, bez tego filtra.
Cron jest konfigurowalny jak jego rodzeństwo (`football.sync.reference-cron`) i musi zostać
**przed** 04:15/04:30, bo to on odświeża `covers_*` czytane przez późniejsze joby.

⚠️ **Hierarchia wyjątków klienta jest trójstopniowa i nie wolno jej spłaszczyć:**

```
ApiFootballException              — jednorazowa wpadka, pętla leci dalej
└─ ApiFootballBackoffException    — PRZERWIJ przebieg: kolejne żądania polegną tak samo
   ├─ ApiFootballRateLimitException  (429 albo errors.rateLimit / errors.requests)
   └─ ApiFootballAccessException     (errors.token / plan / subscription)
```

Wszystkie trzy dziedziczą po `ApiFootballException`, więc `catch (ApiFootballException |
RestClientException)` **połyka je wszystkie** i pętla leci dalej, dokładając zapytań ponad limit —
czyli robi dokładnie to, przed czym broni ten akapit. Każda pętla po meczach musi łapać
`ApiFootballBackoffException` **osobno i wcześniej** (albo przepuścić go do zewnętrznego handlera,
który kończy przebieg). **Łap nadtyp, nie `ApiFootballRateLimitException`** — inaczej martwy klucz
znów przeleci przez cały przebieg.
**Nowa pętla syncu bierze `SyncSteps`** (audyt 2026-11, E2), a nie własną drabinkę `catch`. `attempt` jest dla
pętli zewnętrznej: „zwolnij” loguje i zwraca `false`, czyli koniec przebiegu. `apply` jest dla kroku w środku paczki:
„zwolnij” przepuszcza wyżej, konflikt optymistyczny to WARN, inny wyjątek to ERROR, a pętla leci dalej. Obie metody
pominięty krok tylko logują. Wcześniej ta drabinka była skopiowana w 10 miejscach, więc poprawka A4 trafiła do jednej kopii.
Własną obsługę mają pętle z innym kontraktem: backfille z `writer.failed`, head-to-head i forma drużyn (unikalne
wiersze), terminarz sezonu (tylko konflikt).

⚠️ **Nie każdy błąd przychodzi błędnym kodem HTTP — i to jest sedno tego akapitu** (poprawione
2026-09-13). Przy nieważnym lub brakującym kluczu API-Football odpowiada **HTTP 200** z wypełnionym
`errors.token`; nasz własny mock odwzorowuje to jeden do jednego (`MOCK_REQUIRE_KEY`). Dotąd taka
odpowiedź stawała się gołym `ApiFootballException`, czyli „jednorazową wpadką" — a wygasły klucz
nie jest wpadką jednorazową. Skutek: co 5 minut `LineupSyncService` i `FixtureStatisticsSyncService`
przechodziły przez **wszystkie** mecze, paląc pulę na żądania, z których żadne nie miało prawa się
udać, i waląc w odrzucający endpoint tysiące razy dziennie — czyli prosto w blokadę firewallem
z akapitu niżej. Dlatego `ApiFootballClient` klasyfikuje **klucze mapy `errors`**, nie sam status.
Dokładając rozpoznanie nowego błędu, dopisz klucz do `QUOTA_ERROR_KEYS` albo `ACCESS_ERROR_KEYS`
i nigdzie indziej.

**Drugi limit, groźniejszy: na minutę.** Poza pulą dzienną (`x-ratelimit-requests-*`) API ma
limit minutowy (`X-RateLimit-Limit`/`X-RateLimit-Remaining`), a jego przekroczenie — ciągłe albo
skokiem ruchu — dokumentacja opisuje jako **blokadę przez firewall, czasową lub trwałą, bez
uprzedzenia**. Dzienne 100 nie chroni przed tym: sto requestów wystrzelonych w jednej minucie
mieści się w dziennej puli i może wywalić dostęp.
**Wywołanie `/status` nie zużywa puli dziennej** — i dlatego robimy nim **jedno** zapytanie przy
starcie (`ApiFootballAccountProbe`): loguje plan, `active` i zużycie doby, a **odrzucony klucz
krzyczy ERROR-em od razu**, zamiast objawić się dopiero o 04:00 serią nieudanych syncy.
⚠️ **Nigdy nie loguj `account` z tej odpowiedzi** — niesie imię, nazwisko i adres e-mail
właściciela konta, czyli PII z §8. Logujemy wyłącznie `subscription` i `requests`.

**Stan puli w `/actuator/health` bierze się z nagłówków, nie z dodatkowych zapytań.**
`ApiFootballRateLimitInterceptor` zapisuje ostatnio widziane `x-ratelimit-*` do `ApiFootballQuota`,
a `ApiFootballHealthIndicator` je tylko odczytuje. Odpytywanie `/status` przy każdym sprawdzeniu
zdrowia byłoby ruchem co 30 sekund po nic.
⚠️ **Ten wskaźnik jest ZAWSZE `UP`**, nawet przy zerowej puli — celowo. §7 opisuje, dlaczego compose
pyta o grupę `readiness`, a nie o agregat: wyczerpana pula u dostawcy **nie ma prawa restartować
aplikacji**, która poprawnie obsługuje ruch z bazy. Wskaźnik ma informować, nie ubijać.
Odpowiedź widać i tak tylko po autoryzacji (`show-details: when_authorized`).

**Rozkładania w czasie NIE pilnuje już autor nowego syncu — pilnuje go interceptor**
(2026-09-13). `ApiFootballRateLimitInterceptor` robi dwie rzeczy, obie przed pierwszym bajtem:

- **Rezerwuje slot.** Każde żądanie dostaje własny moment startu odległy o
  `apifootball.min-request-interval` (**250 ms**, czyli sufit ~240/min — pod limit planu PRO 300/min
  z zapasem; na ULTRA można zejść do 133 ms). Rezerwacja idzie pod blokadą, **sen już nie** — inaczej
  trzymalibyśmy lock przez cały round-trip do dostawcy.
- **Cofa się o minutę, gdy `X-RateLimit-Remaining` spadnie do 3.** Nie śpi na miejscu, tylko
  przesuwa wspólny „następny slot" na początek kolejnej minuty — więc ten sam mechanizm obsługuje
  oba przypadki i nie ma drugiej ścieżki usypiania do zepsucia.

Powód jest konkretny: blok cronów 04:00–04:30 strzelał sekwencyjnie ~52 zapytania **na ligę** bez
żadnej przerwy, a przy 10 ligach i 100 ms latencji dostawcy to ~600/min — **dwukrotność limitu PRO**.
Chroniła nas wyłącznie latencja API, czyli przypadek. Interceptor czytał `X-RateLimit-Remaining`
od początku i tylko go **logował**; teraz z niego korzysta.
**Polling na żywo ma własny scheduler** (2026-09-24). Przy wątkach wirtualnych Spring używa
`SimpleAsyncTaskScheduler`, który joby `fixedDelay` wykonuje **na jednym wątku**, jeden po drugim —
więc sprawdzanie wyników co 60 s czekało za statystykami, składami, tabelami i oknem meczów, a dławik
potrafi uśpić ten wątek nawet na 75 s. Push „GOL!" przychodził wtedy z opóźnieniem liczonym w minutach.
Dziś `syncLiveFixtures` idzie przez `@Scheduled(scheduler = "livePollScheduler")`: dalej `fixedDelay`,
więc dwa przebiegi pollingu nigdy się nie nakładają, ale kolejka pozostałych jobów go nie dotyczy.
Tempo zapytań trzyma dalej wyłącznie dławik, wspólny dla obu schedulerów.
⚠️ **Drugi bean `TaskScheduler` wyłącza domyślny scheduler Boota** (`@ConditionalOnMissingBean`),
a wtedy **wszystkie** joby przenoszą się na wątek pollingu. Dlatego `config/SchedulingConfig` buduje
`taskScheduler` jawnie tym samym builderem (z `spring.task.scheduling.*`), a
`LivePollSchedulerIntegrationTest` sprawdza, że oba istnieją osobno.

**Zdarzenia meczu (gole, kartki, zmiany) przychodzą na żywo z tego samego zapytania** (2026-10-13).
`/fixtures?ids=` (i `?id=`) zwraca przy każdym meczu blok `events`; listy po lidze i dacie go nie mają.
`FixtureDto.events` jest więc `null` dla list i wtedy `upsertFixture` nie rusza `fixture_events`, a pusta
lista z `ids` znaczy „jeszcze nic się nie wydarzyło”. Zapis podmienia zdarzenia meczu tylko wtedy, gdy różnią
się od zapisanych, i tylko do ogłoszenia wyniku. Przy `FINISHED` `applyFinished` nadpisuje całość: to ta lista
liczy się do rozliczenia. **Od 2026-11-11 (decyzja usera, D-11) bierze ją z odpowiedzi `ids=`**
(`FixtureApiClient.eventsOfFetchedById`: polling na żywo, backfill wyników). Osobne `/fixtures/events` idzie tylko,
gdy bloku brak albo lista jest pusta przy wyniku innym niż 0:0. Okno synchronizacji pobiera listy po lidze i dacie,
bez `events`, więc ono dalej woła `/fixtures/events` przy każdym `FINISHED`. Zero dodatkowych zapytań
w trakcie meczu. Wcześniej zdarzenia pojawiały się dopiero po gwizdku i karta „Przebieg meczu” była
w trakcie gry pusta (Lens – Sporting, 2026-10-13). Mock oddaje `events` przy `id`/`ids` tak samo.

**Składy i statystyki meczu też bierzemy z `/fixtures?ids=`, nie z `/fixtures/lineups` i `/fixtures/statistics`**
(2026-10-15). Od 3.9.2 `ids` niesie przy każdym meczu bloki `events`, `lineups`, `statistics` i `players`, do
20 meczów w jednym zapytaniu. Dotąd oba zasoby szły osobnym zapytaniem **na mecz**: statystyki na żywo co 5 minut
(~24 na mecz), składy co 5 minut w oknie ±1 h (~13 na mecz), a backfille po jednym albo dwa na mecz. Dziś:
- **Polling na żywo** zapisuje statystyki i skład z odpowiedzi, którą i tak pobiera co minutę (skład za każdym razem,
  patrz „Skład odświeżamy” niżej). Na żywo statystyki kosztują **zero** i są świeższe (co minutę, nie co 5).
  Polling nie jest bramkowany `covers_*`: dostawca bez danych oddaje puste listy, a puste nic nie zapisują.
- `findStatisticsCandidates` bierze już tylko dwa spojrzenia po gwizdku — mecz trwający obsługuje polling.
- `LineupSyncService`, `FixtureStatisticsSyncService`, `MatchDetailsBackfillService` i `CleanSheetBackfillService`
  pytają paczkami po 20 (`FixtureApiClient.inBatches`, `MAX_IDS_PER_REQUEST`), czyli jedno zapytanie zamiast do 20
  (albo 40 przy backfillu obu części). Mecz, którego w odpowiedzi brak, traktujemy jak pustą listę.
- Gatewaye `LineupApiClient` i `FixtureStatisticsApiClient` skasowane (bez wywołującego, §10). DTO zostały,
  bo są polami `FixtureDto`. Listy po lidze i dacie tych bloków nie mają, więc pola są tam `null` — jak `events`.
Mock oddaje `lineups` i `statistics` przy `id`/`ids` tymi samymi funkcjami co osobne endpointy.

**Kolory strojów zapisujemy ze składu** (2026-10-15). Blok `team.colors` w składzie niesie dwa zestawy —
`player` i `goalkeeper` — każdy z kolorem koszulki (`primary`), numeru i obwódki, jako hex bez `#`. Do tej pory
`LineupDto.Team` go nie czytał i `ignoreUnknown` cicho go wyrzucał. Dziś `fixture_lineups` ma sześć kolumn
`*_color` (`#RRGGBB`) i `kit_checked_at`; API oddaje je jako `TeamLineup.kit` (`outfield`, `goalkeeper`).
- **To strój z danego meczu**, nie barwy klubu: gość zwykle gra w wyjazdowym. `/teams` kolorów nie ma wcale.
- **Zestaw zapisujemy tylko kompletny** (`KitColors.fromProvider`): brak albo zły format choć jednego z trzech
  kolorów zeruje cały zestaw, żeby aplikacja nie dostawała połówek.
- **`kit_checked_at` stawiamy przy każdym zapisie składu, także bez kolorów** — inaczej dociąganie pytałoby
  w kółko o mecze, dla których dostawca kolorów nie prowadzi.
- **Skład sprzed meczu przychodzi bez kolorów** (prod, 2026-10-17: wszystkie składy meczów na żywo zapisane
  ~25 min przed startem miały puste kolory). Dlatego pętla na żywo (`LiveFixtureSyncService`), która i tak co
  minutę dostaje mecz razem ze składem z `/fixtures?ids=`, zapisuje go ponownie razem z kolorami — bez dodatkowych zapytań. To pomaga tylko tam, gdzie dostawca daje kolory od razu
  (Liga Konferencji: przed meczem). Reszta lig dostaje je **z opóźnieniem 20–46 h po meczu** (prod, 2026-10-17:
  po meczu i nawet po FT tego samego dnia `colors` = null; sprawdzenie po ~20 h — nic, po 46 h — są).
  Dlatego dociąganie bierze też zakończony mecz bez kolorów, którego ostatnie sprawdzenie było przed upływem
  **4 dni** od startu (co 6 h, ok. 16 prób, jedno zapytanie na 20 meczów); sprawdzenie po tym czasie bez kolorów
  zamyka sprawę.
- **Znanych kolorów nie zerujemy.** Odpowiedź bez kolorów (albo z niekompletnym zestawem) zostawia zestaw, który
  już mamy; zmienia go tylko nowy kompletny zestaw.
- **Mecz w odpowiedzi bez bloku `lineups` (`null`) zostaje na następny przebieg** z WARN-em, jak w pozostałych
  backfillach (184bc97): to brak danych, a nie odpowiedź „bez kolorów”. Mecz w ogóle nieobecny w odpowiedzi
  oznaczamy jako sprawdzony.
- **Historia: `LineupKitBackfillService`** (`kit-backfill-interval`, co 6 h) bierze mecze ze składem
  bez `kit_checked_at` (albo zakończone, jak wyżej), od najnowszych, najwyżej `kit-backfill-batch` (2000, czyli 100 zapytań `ids` — cała
  historia sezonu mieści się w jednym przebiegu), z tą samą rezerwą puli co pozostałe backfille. Pierwszy przebieg
  rusza 5 minut po starcie, więc historia dociąga się zaraz po wdrożeniu. Zapisuje **wyłącznie kolory** (`LineupSyncWriter.recordKits`), nie
  podmienia zawodników.

**Skład odświeżamy, dopóki mecz trwa, i trzymamy w nim zawodników bez ID** (2026-10-30, Le Havre – PSG).
- **Dostawca poprawia skład po publikacji.** Le Havre pobraliśmy 25 minut przed meczem jako 4-3-3; API zmieniło
  potem formację na 3-4-2-1 i pozycje (`grid`) ośmiu graczy. Dotąd skład zapisany raz już się nie zmieniał.
  Dziś `LineupSyncService` (okno ±1 h) i polling na żywo zapisują skład przy każdym przebiegu, także po gwizdku.
  `LineupSyncWriter` podmienia zawodników tylko wtedy, gdy coś się zmieniło, a po skasowaniu starych robi `flush()`:
  bez tego Hibernate wstawiłby nowe wiersze przed kasowaniem i zgłosiłby błąd `uq_fixture_lineup_players` (§13).
- **Drużyna bez zawodników w odpowiedzi nie nadpisuje zapisanego składu** — to brak danych, nie pusty skład.
- **API-Football podaje `player.id = null` dla graczy spoza swojej bazy** (juniorzy, świeże transfery: Le Havre
  i Espanyol stracili tak po jednym graczu z XI i z ławki). Odrzucaliśmy ich, więc aplikacja pokazywała 10 graczy
  w XI. Dziś `fixture_lineup_players.player_api_id` może być `NULL` (V34), a `LineupPlayer.apiId` w kontrakcie to
  `Long`, które może być `null`. Unikalność `(lineup_id, player_api_id)` zostaje, bo Postgres nie traktuje
  dwóch NULL-i jako kolizji. Graczy bez ID nie odsiewamy jako duplikatów.
- V34 skasowało składy zakończonych meczów z mniej niż 11 graczami w XI i wyzerowało `details_backfilled_at`,
  żeby backfille pobrały je od nowa.

**Gdy domyślne stroje się zlewają, backend zmienia strój** (2026-10-20, `KitContrast`, `TeamKits.matchKits`).
Aplikacja rysuje wykresy meczu (forma, statystyki, radar) w kolorach `outfield.shirt` obu drużyn, ale gdy po jej
korekcie (kontrast 3:1 do tła `#17171C`, odległość OKLab ≥ 0,1, z dala od szarego segmentu remisu `#C2C4CE`,
w razie kolizji obwódka gości) kolory są za blisko, wraca do czerwono-żółtego. Tak było z PSG–Barceloną przed
składami: domyślny granat PSG i czarny wyjazdowy Barcy po rozjaśnieniu są prawie tym samym kolorem.
- **Kolory od dostawcy zawsze wygrywają** (decyzja usera): drużyna, której skład ma zestaw `outfield`
  z API-Football, nosi go bez zmian, nawet gdy koliduje. Zmieniać wolno tylko strój domyślny.
- **Kolejność kandydatów: najpierw domowy z domowym** (decyzja usera 2026-11-15): (obaj w domowych) → gość
  w wyjazdowym → gospodarz w wyjazdowym z gościem w domowym → obaj w wyjazdowych. Gość nosi więc domowy, póki
  ten się nie zlewa.
- **Dwa przejścia po tej samej kolejności.** Najpierw `KitContrast.clearlyDistinct`: same koszulki, bez obwódki,
  odległość OKLab ≥ 0,2 po tej samej korekcie co wyżej. Dopiero gdy żadna para tego nie spełnia, test aplikacji
  (`distinct`, próg 0,1). Powód: Hiszpania–Anglia 15.11, ciemna czerwień `#C21522` i jaskrawa `#FE080A` dają
  0,11, czyli wykres je rozróżni, ale człowiek widzi dwie czerwone koszulki. Bez pary w żadnym przejściu zostaje
  pierwsza, a aplikacja zostaje przy czerwono-żółtym.
- **`distinct` jest portem `teamGraphicColours` z `fiply-app/lib/teamKit.ts` 1:1** (`KitContrastTest` trzyma przypadki
  policzone funkcją aplikacji). Zmiana progów albo tła w aplikacji wymaga tej samej zmiany tu.
- Dotyczy `TeamLineup.kit` i kadry meczu (`PlayerCandidate.kit` w `/players`), więc koszulki i wykresy się zgadzają.
  Picker i liderzy pokazują domowy strój jak dotąd.

**Dostawca potrafi wpisać zawodnika do składu dwa razy** (2026-10-15, `player_api_id` 57224 w meczu z 27.08),
np. w `startXI` i w `substitutes`. Unikat `uq_fixture_lineup_players` odrzucał wtedy cały skład, a że
backfill szczegółów idzie od najnowszych i padał na pierwszym wyjątku, każdy przebieg kończył się na tym
samym meczu i 665 pozostałych nigdy nie przyszła kolej. Dziś `LineupSyncWriter` zostawia pierwsze wystąpienie
(z podstawowego składu) z WARN-em, a `MatchDetailsBackfillService` łapie `DataAccessException` per mecz:
mecz zostaje na następny przebieg (bez znacznika), reszta idzie dalej.

**Joby syncu da się odpalić ręcznie** (2026-10-15, `AdminSyncController`, tylko `ROLE_ADMIN`):
`GET /api/admin/sync/quota` (pula z ostatniej odpowiedzi dostawcy, którą dostała **ta** instancja; wszystko
`null` przed pierwszym zapytaniem), `GET /api/admin/sync/jobs` (każdy job: `running`, `lastStartedAt`,
domyślne limity backfilli) i `POST /api/admin/sync/jobs/{job}/runs` → 202 albo 409, gdy job już chodzi.
- **Ręczny przebieg bierze tę samą blokadę ShedLock co harmonogram** (`SyncJob` trzyma nazwę i `lockAtMostFor`),
  więc nie zdubluje się z nocnym ani z drugą instancją. `SyncJobRunner` zajmuje blokadę przez
  `LockingTaskExecutor` i dopiero pod nią woła metodę z `@SchedulerLock` — ShedLock rozpoznaje, że wątek już
  ją trzyma, i wykonuje zamiast pominąć (`SyncJobRunnerIntegrationTest`). Ręczne `lockProvider.lock()` tego
  nie daje: zagnieżdżone wywołanie po cichu by się pominęło. `SyncJobTest` sprawdza, że każdy `@Scheduled`
  w `football` (poza pollingiem live) ma swój `SyncJob` z identyczną blokadą.
- **Odpowiedź przychodzi po zajęciu blokady**, nie po końcu joba — wynik jest w logach (`Sync job … started by
  an admin finished`) i w `lastStartedAt`/`running`. Przebiegi chodzą na wirtualnych wątkach własnego
  executora, nie na puli listenerów (`AsyncConfig`), bo godzinny backfill zablokowałby zdarzenia.
- **Backfille biorą `batch` i `reserve` na ten jeden przebieg** (`BackfillLimits`); harmonogram i `.env` się
  nie zmieniają. Przykład: `{"reserve": 1000}` dla `kit-backfill`, gdy pula stoi nisko, a zapasu jest dość.
  Inny job z limitami → 400.
- `lastStartedAt` i `running` to wiersz z tabeli `shedlock` (czas bazy w UTC, `usingDbTime`); `running`
  znaczy `lock_until` w przyszłości, czyli także blokadę po padniętej instancji, aż minie `lockAtMostFor`.

⚠️ **Dławik jest na kliencie, nie na jobie** — nie dokładaj `Thread.sleep` do pętli syncu, bo
opóźnienia się zsumują. Test sprawdza odstęp i arytmetykę granicy minuty
(`ApiFootballRateLimitInterceptorTest`), bez Dockera.

### Kopie obrazków u nas (`media-mirror`, 2026-10-26)

Herby, logo rozgrywek i flagi to adresy `media.api-sports.io` zapisane w bazie (`teams.logo`, `leagues.logo`,
`leagues.country_flag`, logo w `head_to_head_matches` i `team_form_matches`). Decyzja usera: **zbieramy ich
kopie na naszym serwerze**, żeby nie zależeć od API-Football. Od 2026-10-27 **serwujemy je sami**:
- Caddy wystawia wolumen pod `{API_ADDRESS}/media/*` (`deploy/Caddyfile`, `handle_path`, tylko odczyt, cache
  7 dni, CSP z `sandbox`, bo wśród flag są SVG).
- `MediaUrls` w `football` podmienia adres **tylko wtedy, gdy plik leży na dysku** — inaczej zostaje adres
  API-Football (decyzja usera: nowa liga albo drużyna przed nocnym zbieraniem dalej ma logo). Podmiana stoi
  w miejscach, gdzie powstają `TeamInfo`, `TeamCandidate`, `CandidateRef`, `CompetitionInfo` i
  `FixtureForm.RecentMatch`; nowy rekord publiczny z logo musi przejść przez `mediaUrls.resolve`.
  Encje trzymają zawsze adres źródłowy — po nim zbieracz rozpoznaje, czego jeszcze nie ma.
- Baza adresu to `FOOTBALL_MEDIA_PUBLIC_URL`, domyślnie `PUBLIC_URL` + `/media`. Lista plików odświeża się
  co 10 minut i po każdym przebiegu zbieracza; wpisy w cache katalogu (Redis) zmienią adres po swoim TTL.
- Dev: blok `dev-api` w `Caddyfile.edge` nie ma `/media`, ale dev bierze dane z mocka, więc nic nie zbiera
  i niczego nie podmienia.
- `MediaMirrorService` co noc (`FOOTBALL_MEDIA_CRON`, 05:20) i na żądanie admina (`SyncJob.MEDIA_MIRROR`)
  bierze adresy, których nie ma jeszcze w `media_files`, i zapisuje plik pod **ścieżką z adresu**
  (`football/teams/347.png`, `flags/pl.svg`) w `FOOTBALL_MEDIA_DIR` (`/data/media`, wolumen `media-data`).
  Przełączenie serwowania to wtedy tylko podmiana hosta w adresie.
- `media_files` trzyma adres źródłowy, ścieżkę, typ, rozmiar, SHA-256 i datę pobrania. Plik jest
  zapisywany atomowo (plik tymczasowy + `move`), wiersz dopiero po zapisie pliku.
- Bierze tylko host `FOOTBALL_MEDIA_SOURCE_HOST`, ścieżki ze zwykłych segmentów (bez `..`, bez query),
  odpowiedzi `image/*` do `FOOTBALL_MEDIA_MAX_BYTES`. 404 i inne błędy pomija (spróbuje następnej nocy),
  na 429 kończy przebieg. Pobrania obrazków **nie liczą się do dziennego limitu** API-Football, ale mają
  własny limit na sekundę — dławik `MediaRequestPacer` na kliencie (`FOOTBALL_MEDIA_MIN_REQUEST_INTERVAL`).
- Logo raz pobrane **nie jest odświeżane** (klub zmienia herb rzadko); gdy będzie trzeba, wystarczy
  skasować jego wiersz z `media_files`.

### Czego API-Football nie da — nie szukaj

| Czego brakuje | Co robimy |
|---|---|
| czyste konta per zawodnik | liczymy sami ze składów (start w wyjściowej XI + mecz bez straconego gola) |
| reguły tie-breaku tabeli | zostają tekstem we froncie |
| statystyka „big chances" | wiersz „Sytuacje bramkowe" **wypadł z projektu** — do naniesienia w Figmie |
| ~~podział statystyk na połowy~~ **JEST od 3.9.3** | `/fixtures/statistics?half=true` — **dane od sezonu 2024**. Dziś nie wołamy tego parametru; jeśli front poprosi o statystyki per połowa, to jest do zrobienia, nie do odrzucenia. |
| skład „przewidywany" vs „oficjalny" | jest tylko potwierdzony |
| `expected_goals` wszędzie | tylko część rozgrywek; mock go nie emituje → w dev zawsze `null` |

**Część danych budujemy sami i mamy je dopiero od teraz:** czyste konta liczymy ze składów
(zbieranych od 2026-07-28), forma z **naszych** `fixtures` (okno syncu −1/+7 dni). Pierwsze
tygodnie będą niepełne i **to jest oczekiwane, nie bug**. Nie „naprawiaj" tego wołaniem API
na odczycie.

**Dostawca mówi, czego dla danego sezonu NIE MA — `seasons.covers_*`** (2026-09-13).
`/leagues` oddaje przy każdym sezonie blok `coverage`; parsowaliśmy go od początku i **wyrzucali**,
więc sync dobijał się o składy i statystyki do rozgrywek, których dostawca dla nich nie prowadzi.
Pięć flag (`covers_lineups`, `covers_fixture_statistics`, `covers_players`, `covers_standings`,
`covers_predictions`) uzupełnia `SeasonMapper` przy okazji `ReferenceSyncService` — **zero dodatkowych
zapytań**, bo to ten sam payload.
⚠️ **Brak bloku `coverage` znaczy „pokryte", nie „niepokryte"** (`covered(...)` odrzuca wyłącznie
jawne `false`, kolumny mają `DEFAULT TRUE`). Fail-open jest tu celowy: kosztem pomyłki w jedną
stronę jest jedno zmarnowane zapytanie, a w drugą — **trwale nieodebrane dane**, których nikt nie
zauważy, dopóki nie rozstrzygnie się rynek sezonowy.

**Wszystkie pięć flag jest wpiętych** (decyzja usera 2026-09-13) i każda odcina całą kategorię
zapytań dla rozgrywki, o której dostawca sam mówi, że danych nie prowadzi:

| flaga | kto czyta | ile oszczędza |
|---|---|---|
| `covers_lineups` | `LineupSyncService` (oba przebiegi) | ~13 zapytań na paczkę do 20 meczów + dociąganie wstecz |
| `covers_fixture_statistics` | `findStatisticsCandidates` | 2 spojrzenia po gwizdku na paczkę do 20 meczów (na żywo statystyki niesie polling) |
| `covers_standings` | `StandingSyncService` | ~48 na ligę na dobę |
| `covers_players` | `PlayerStatisticsSyncService` | ~30 na ligę na dobę |
| `covers_predictions` | `findPredictionCandidates` | 1 na mecz |

Bramka stoi **w zapytaniu** tam, gdzie job bierze kandydatów listą `apiId` (statystyki, składy,
predykcje), i **w serwisie** tam, gdzie sezon i tak jest wczytany (tabela, statystyki zawodników).
Nie przenoś tego do pętli — filtr w SQL-u jest jedynym miejscem, w którym mecz nie zdąży wygenerować
żądania.

**Fałszywe `false` nie jest trwałe i dlatego to się opłaca.** Flagi odświeża `ReferenceSyncService`
**codziennie o 04:00 i przy każdym starcie aplikacji** — czyli zanim o 04:15 i 04:30 ruszą joby,
które je czytają. Dostawca dokładający pokrycie w trakcie sezonu jest podłapany następnego ranka,
bez wdrożenia. Gdy `/leagues` tego dnia nie przejdzie, zostają **stare** flagi, nie domyślne.
⚠️ **Widoczność jest w `ReferenceSyncWriter`, nie przy pominięciu** — jeden WARN na dobę na ligę,
wyliczający czego nie zbieramy. Kuszące jest logowanie przy każdym pominięciu, ale sama tabela
schodzi co 30 minut, więc byłoby to ~48 rutynowych WARN-ów dziennie na rozgrywkę i nauczyłoby
wszystkich ignorować ten poziom. Same miejsca pominięcia logują `DEBUG`.

**Korekty i tabele pytają dostawcę tylko wtedy, gdy mają o co** (2026-09-24). Dwa joby płaciły
z puli za nic:

- **Przemiatanie korekt** pobierało zdarzenia każdego meczu co 15 minut przez całe okno korekt
  (2 h), czyli ~8 zapytań na mecz. Dziś `FixtureWindowSyncService` dociąga je tylko, gdy wynik
  z okna (`goals`, `fulltime`, karne) **różni się od utrwalonego**, plus **raz w połowie okna** —
  to jedno spojrzenie łapie poprawki strzelców, asyst i kartek, których wynik nie zdradza. Połowę
  okna liczymy względem poprzedniego przebiegu (pole w jobie), więc przebieg opóźniony przez dławik
  niczego nie przeskoczy; restart najwyżej powtórzy jedno spojrzenie. Po P2-1 z `docs/prod-readiness.md`
  (zdarzenia z `/fixtures?ids=`) temat znika całkiem.
- **Tabela** schodziła co 30 minut także w dni bez meczów (~48 zapytań na ligę na dobę). Dziś
  `StandingSyncService` pyta o nią, gdy w sezonie trwa mecz **albo** jakiś skończył się w ciągu
  ostatnich **3 godzin** (dostawca przelicza tabelę z opóźnieniem, więc jedno zapytanie tuż po gwizdku
  mogłoby złapać stary stan), a poza tym **raz na dobę** i przy pierwszym przebiegu po starcie — na
  zmiany spoza boiska, jak odjęte punkty.
- **Okno meczów** (`FixtureWindowSyncService`, −1/+7 dni) pytało o każdą ligę co 15 minut przez całą dobę —
  1 056 zapytań dziennie przy 11 ligach, 63% stałego kosztu (audyt 2026-10, 3.1). Dziś co 15 minut idą tylko
  ligi z meczem w `[teraz − 6 h, teraz + 24 h]`, trwającym albo ogłoszonym w oknie korekt; reszta **raz na
  godzinę** (znacznik w pamięci joba, więc restart odpytuje wszystko raz). Przesunięcia dalszych meczów
  i tak łapie nocny `SeasonScheduleSyncService`.
- **Statystyki meczu po gwizdku** szły co 5 minut przez 2 h (~24 zapytania na mecz). Dziś dwa spojrzenia:
  w 10 minut po ogłoszeniu wyniku i w 10-minutowym oknie godzinę później (`FixtureStatisticsSyncService`,
  ~4 zapytania na mecz, od 2026-10-15 paczkami po 20). Na żywo statystyki niesie polling (`/fixtures?ids=`).

**Składy mają dociąganie wstecz i to nie jest luksus** (2026-09-13). `syncLineups` pyta wyłącznie
o okno **±1 h wokół gwizdka**, więc restart aplikacji w złej minucie albo skład opublikowany późno
zostawiał mecz **na zawsze** bez składu — a czyste konta liczymy właśnie z `fixture_lineup_players`,
czyli rynki `MOST_CLEAN_SHEETS_GK`/`_DEF` (po 10 pkt) dostawały trwałą dziurę, o której nic nie
krzyczało. Skład **zostaje dostępny po meczu** (blok `lineups` w `/fixtures?ids=`), więc `backfillMissedLineups` co 6 h
bierze mecze FINISHED bez ani jednego wiersza składu z ostatnich `lineup-backfill-window` (3 dni),
najwyżej `lineup-backfill-batch` (20) na przebieg. Trzy rzeczy trzymają koszt w ryzach:
okno jest krótkie, paczka mała, a kandydatów zawęża `covers_lineups` — bez tej flagi rozgrywka,
której dostawca nigdy nie da składów, kosztowałaby 12 zapytań **na każdy mecz**, w kółko.
Przy zdrowym syncu zapytanie nie zwraca nic i przebieg kosztuje **zero**.

**Poprzedni sezon pobieramy raz, dla pickera rynków sezonowych** (decyzja aplikacji 22, wdrożone 2026-10-05).
Rynki sezonowe zamykają się przed pierwszą kolejką, więc picker nie ma z czego liczyć kolejności ani podpisu
poza poprzednim sezonem albo poprzednią edycją („26 goli w sezonie 25/26”, „Beniaminek”, „Półfinał w 2022”).
`PreviousSeasonSyncService` (cron `previous-season-cron`, 04:40) bierze dla każdej ligi najnowszy sezon
starszy od bieżącego, który nie ma jeszcze historii, i pobiera cały terminarz (1 zapytanie), tabelę (1 zapytanie)
i statystyki zawodników (do ~35 stron). Z terminarza liczy etap, do którego doszła każda drużyna, i miejsca
1–4 z finału i meczu o 3. miejsce (`SeasonTeamResults` → `season_team_results`). Koniec ustawia
`seasons.history_synced_at`; odczyt (`PickerHistory`) traktuje sezon bez tego znacznika jak nieobecny.
**Terminarz idzie pierwszy** (2026-10-22): zapis meczów zakłada brakujące drużyny, a tabela i statystyki zawodników
pomijają wiersz drużyny spoza `teams`. Przy odwrotnej kolejności pierwszy sync z 12.10 zgubił spadkowiczów
i reprezentacje spoza bieżącej edycji (tabela PL miała 17 wierszy, WC 2022 — 29). Tabela i zawodnicy nadpisują
istniejące wiersze, więc **historię sezonu odświeża samo wyzerowanie `history_synced_at`** i uruchomienie joba
`previous-seasons` (ok. 40 zapytań na ligę), bez kasowania czegokolwiek.
**Od 2026-10-21 zakończone mecze poprzedniego sezonu trafiają też do `fixtures`** (decyzja usera, pierwszy krok
#41): forma, H2H i przyszłe drabinki poprzednich sezonów potrzebują ich w bazie. Sezon z historią, ale bez meczów,
dostaje jedno zapytanie o terminarz, i od tej pory sezon kosztuje **zero**. Zapis (`FixtureSyncWriter.recordPastFixture`)
jest **cichy**: tylko status `FINISHED` (reszta zostałaby jako `UPCOMING` i wpadła w polling), brakującą drużynę
(spadkowicz, klub z eliminacji) zakłada z nazwy i herbu meczu, a mecz od razu oznacza jako ogłoszony **z godziną
gwizdka** jako `finished_announced_at`, bez `FixtureFinishedEvent`. Stary znacznik trzyma mecz z dala od backfillu
nieogłoszonych wyników, okna statystyk i korekt oraz `findLeaguesInPlayAround` — znacznik „teraz” uznałby 11 lig
za grające i odpalił okna meczowe. Rozliczeń nie ma, bo nikt tych meczów nie typował. Przebieg, składy (z kolorami
strojów) i statystyki dociąga zwykły `match-details-backfill` paczkami po 20 (`/fixtures?ids=`, ok. 3 400 meczów
z turniejami = ok. 175 zapytań), który od tej zmiany zapisuje też **przebieg meczu, gdy go brakuje**. „Potencjału”
(`/predictions`) dla rozegranych meczów nie pobieramy (1 zapytanie na mecz, decyzja usera 2026-10-21). Skutek
uboczny: listy meczów po dacie (`fixtures(date)`, miesiąc) pokazują dla dni sprzed bieżącego sezonu mecze
poprzedniego, jak w każdej aplikacji z wynikami.
**Liga Narodów UEFA (id 5, dodana 2026-11-05)** to dla dostawcy `Cup` z grupami, jak mundial, ale rundy grupowe nazywa „League A - 1”…„League D - 6”, a baraże o awans i spadek między dywizjami „Play-offs A/B”, „B/C”, „C/D”. `KnockoutRound.namesGroupStage` liczy oba wzorce jako fazę grupową: inaczej cała faza grupowa wpadłaby do drabinki jako `OTHER`, a baraż międzydywizyjny (w tym samym oknie co ćwierćfinały) udawałby rundę przed ćwierćfinałem. Opis wiersza tabeli ze słowem „Relegation” (także „Relegation Playoffs”) daje w grupach `RELEGATION`; „Promotion” i „Promotion Playoffs” zostają `KNOCKOUT_DIRECT`, bo tak samo brzmią opisy wyjścia z grupy mundialu. Rynki sezonowe edycji 2026/27 zamknęły się startem sezonu (24.09), zanim ligę dodaliśmy.
**Przełącznik sezonu na ekranie rozgrywek** (need 244, 2026-10-22): `standings`, `bracket` i `leaders` biorą
opcjonalny `season` (rok), a `CompetitionInfo.previousSeasonYear`/`previousSeasonLabel` mówią, który sezon
zaproponować — najnowszy sprzed bieżącego **z historią** (`history_synced_at`), tak jak picker; sezon bez historii
nie ma jeszcze tabeli ani zawodników, więc przełącznik by nic nie pokazał. Sezon, którego rozgrywki nie mają, to
404 (jak `season` w arkuszu typów, K124). Klucz cache katalogu bez sezonu został sam `leagueApiId` (stare wpisy
dalej trafiają), z sezonem to `leagueApiId:rok`. Lider sezonu minionego stoi przy klubie, w którym miał w tym
sezonie najlepszy wynik, z numerem, w którym tam grał (składy tego sezonu mamy po backfillu) — reguła „klub, w którym
gra teraz” z bieżącego sezonu (PR #88) pokazałaby tam klub, którego w tamtym sezonie nie było.
**Czyste konta poprzedniego sezonu dociągamy ze składów, w paczkach** (decyzja usera 2026-10-05). Liczymy je
ze składów, a sezonu, którego nie śledziliśmy na żywo, składów nie mamy. Sync poprzedniego sezonu zapisuje
więc z terminarza kolejkę rozegranych meczów **bez naszego składu** (`clean_sheet_backlog`, tylko
`FT`/`AET`/`PEN`, bo walkower składów nie ma, a 3:0 na papierze to nie czyste konto). Kolejkuje się mecze,
nie sezony: liga wdrożona w lutym ma składy od lutego, a sierpień–styczeń trafia do kolejki — inaczej picker
pokazywałby pół sezonu jako cały. `CleanSheetBackfillService` (`clean-sheet-backfill-cron`, 04:50) bierze
co dzień najwyżej `clean-sheet-backfill-batch` (300) meczów, **ale nigdy nie schodzi poniżej
`clean-sheet-backfill-reserve` (5000) zapytań zostałych w dziennej puli** (`ApiFootballQuota`), żeby nie
zostawić pollingu na żywo bez zapytań. Pobiera składy paczkami po 20 meczów (`/fixtures?ids=`, jedno zapytanie
na paczkę; błąd dostawcy liczy nieudaną próbę każdemu meczowi paczki) i dopisuje +1 wyjściowej jedenastce drużyny, która nie
straciła gola. Cztery rzeczy trzymają to w ryzach:

- Mecz liczy się w jednej transakcji ze znacznikiem `counted_at`, więc powtórka niczego nie dubluje.
- **Mecz liczy się tylko wtedy, gdy przyszły wyjściowe jedenastki obu drużyn.** Pusta odpowiedź to brak
  danych, nie mecz, w którym nikt nie zachował czystego konta — inaczej brak wyglądałby jak zmierzone zero.
- Każda nieudana próba (brak składów, błąd dostawcy) zwiększa `attempts`; po 3 mecz jest pomijany (`skipped`)
  z WARN-em. Jeden zepsuty mecz nie może trzymać całej ligi w stanie „nieznane” na zawsze.
- Starter bez wiersza statystyk w tej drużynie (transfer w trakcie sezonu) traci to czyste konto — logujemy
  to na INFO, bo innego źródła nie ma.

**Mecz zakończony poza oknem nie zostaje bez przebiegu** (2026-10-15). Zdarzenia meczu i domknięcie
(`finished_announced_at` + `FixtureFinishedEvent`) daje tylko `applyFinished`, a woła je polling na żywo i okno
(`WINDOW_DAYS_BACK` = 1 dzień). Terminarz sezonu (`upsertSchedule`) ustawia status i wynik, ale zdarzeń nie
pobiera — więc mecz skończony przed startem bazy albo w czasie dłuższej przerwy backendu miał `FINISHED`, wynik
i zero zdarzeń (na prodzie 978 meczów sprzed 2026-10-12, karta „Przebieg meczu" pusta).
`UnannouncedResultBackfillService` (`result-backfill-interval`, co 6 h) bierze mecze `FINISHED` bez
`finished_announced_at` starsze niż 2 dni (młodsze to sprawa okna), najwyżej `result-backfill-batch` (300),
z tą samą rezerwą puli co czyste konta. Status dociąga po 20 `ids` naraz, potem zdarzenia po jednym zapytaniu na mecz.
**Domyka z datą kickoffu, nie „teraz"** — `finished_announced_at` z bieżącą datą wrzuciłby setki starych meczów
w okna statystyk, korekt, tabel i „lig w grze" i wypalił pulę. Rozliczenie idzie normalnie (idempotentne; przy
przerwie backendu to ono rozlicza typy). Mecz, który u dostawcy nie jest już `FT`, wychodzi z kolejki przez
`applyCancelled`/`upsertSchedule`. Składów i statystyk takich meczów to **nie** dociąga — robi to osobne zadanie niżej.

**Statystyki i składy starych meczów dociąga `MatchDetailsBackfillService`** (2026-10-15, ta sama przyczyna:
`syncStatistics` patrzy tylko na mecz trwający i świeżo domknięty, `backfillMissedLineups` 3 dni wstecz).
Co 6 h bierze mecze `FINISHED` starsze niż 2 dni, którym brakuje statystyk albo składu **objętego** `covers_*`,
najwyżej `match-details-backfill-batch` (300), licząc jedno zapytanie `ids` na 20 meczów ponad rezerwę puli, i zapisuje
tylko brakującą część. **Każda udana próba ustawia `fixtures.details_backfilled_at`, także gdy dostawca zwrócił pustą listę** —
niższe ligi mimo `covers_*` = true potrafią nie mieć statystyk danego meczu, a bez znacznika zadanie pytałoby o nie
co 6 h na zawsze, zawsze na czele kolejki (od najnowszych). Błąd dostawcy znacznika nie ustawia, mecz wraca w
następnym przebiegu. **Pusta lista ≠ brak bloku:** mecz w odpowiedzi `ids` bez potrzebnego bloku (`lineups`/`statistics`
= `null`) to zmiana kształtu po stronie dostawcy, nie „brak danych" — WARN, bez znacznika; tak samo czyste konta
nie liczą wtedy próby. Inaczej jedna zmiana w API oznaczyłaby całą kolejkę jako sprawdzoną bez danych.

Pusta odpowiedź dostawcy (tabela, statystyki, terminarz) **nie zamyka** pobierania poprzedniego sezonu:
przebieg kończy się WARN-em i wraca następnego dnia, bo `history_synced_at` jest jednorazowe. Etap drużyny
liczymy od daty: runda pucharowa rozegrana przed pierwszym meczem fazy tabeli to `QUALIFYING`, a finał
dwumeczowy rozstrzyga suma bramek. W lidze (bez finału) picker układa drużyny po miejscu w tabeli, nie po
etapie — inaczej baraż po sezonie zasadniczym wyprzedzałby mistrza.

Po opróżnieniu kolejki sezon dostaje `clean_sheets_counted_at` i dopiero wtedy `previousSeason.cleanSheets`
przestaje być `null` — liczba z połowy kolejki byłaby zaniżona, nie nieznana. Sezon, którego mecze mamy
wszystkie, dostaje znacznik od razu.

**Wyszukiwanie po nazwie ignoruje wielkość liter i znaki diakrytyczne** (2026-10-05). `players` i `teams`
mają generowaną kolumnę `search_name` (`translate(lower(name), …)` w `V3`), a `SearchText.fold` składa
wejście **tą samą tabelą znaków** — test czyta migrację i porównuje. Dokładając literę, dopisz ją w obu
miejscach naraz, inaczej każde nazwisko z nią przestanie się wyszukiwać.

---


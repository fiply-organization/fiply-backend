# TODO — co zostało do zrobienia

> **Jedyne miejsce ze statusami.** `CLAUDE.md` mówi **jak** budujemy (architektura, decyzje,
> pułapki), `api-widoki.md` i `api-widoki-profil.md` — **czego oczekuje front**, ekran po ekranie.
> Ten plik mówi **co zostało**. Nic tu nie kronikujemy: pozycja zamknięta znika stąd, a jeśli
> zostawiła regułę wartą pamiętania, ląduje w `CLAUDE.md`.

**Stan na 2026-08-29:** `509 testów, 0 nieprzeszłych` (z Dockerem, integracyjne włącznie).
Cały flow „Typy" z makiet, grupy, rankingi, rynki sezonowe, powiadomienia, konto, statystyki
profilu, historia typów i rangi — zrobione. Otwarte jest to, co niżej.

⚠️ **Migracje `V2`, `V3`, `V5`, `V6` i `V7` były edytowane w miejscu** → przed startem stacku
deweloperskiego `docker compose down -v`, inaczej Flyway wywali się na checksumie. Ostatnie takie
zmiany to `user_predictions.settled_at` i indeks `idx_fixtures_kickoff` — bez resetu bazy aplikacja
nie wstanie.

### Zanim zaczniesz

**Uzasadnienie każdej poprawki siedzi w wiadomościach commitów, nie tutaj.** Są długie i opisują
*dlaczego*, a nie *co* — `git log` jest szybszy niż odtwarzanie tego z kodu. Sprawdź `git status`:
jeśli `master` wyprzedza `origin/master`, robota z ostatniej sesji nie jest jeszcze nigdzie indziej.

**Mock ma teraz własne testy**, niezależne od Gradle'a i bez żadnych zależności — `npm test`
w `mock-api-football/` (wbudowany runner Node'a).

**Zanim odpalisz testy:** pełny zestaw wymaga **Dockera** (Testcontainers) — bez niego wywala się
76 testów integracyjnych i to nie jest błąd w kodzie (§13 `CLAUDE.md`). Liczbę przejść czytaj
z `build/test-results/test/*.xml`, bo Gradle drukuje podsumowanie tylko przy porażce.

**Jeśli mock zachowuje się „jak przed poprawką":** sprawdź, czy na jego porcie nie wisi osierocony
proces `node` z poprzedniej sesji. Zdarzyło się to raz i kosztowało pół godziny szukania błędu,
którego nie było — serwer nie wstawał na `EADDRINUSE`, a odpowiadała stara instancja.

**Co robić dalej:** przegląd stosu jest **domknięty** (§1), poprawki mocka z §3a naniesione poza
dwiema opisanymi tam pozycjami. Zakres jest **ustalony** (§4) — bierz stamtąd od góry, pozycje są
posortowane od najbardziej samodzielnych. Dług z §3 jest już przemielony do rzeczy, które albo
wymagają nowej decyzji, albo czekają na urządzenie.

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
| #12 | `rev/9-dev-tools` | ✅ lokalny `xhigh` — 15 znalezisk, 1 nieaktualne, 12 naniesionych, 2 otwarte (§3a) |

**Stos jest przejrzany w całości — nic tu już nie zostało.**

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

## 2. Stos przeglądowy

Wszystkie PR-y (#2–#12) **zamknięte bez merge'a** — `master` zawiera całość, a pusta baza `main`
jest celowa. **Dziewięć gałęzi `rev/*` zostaje na originie**: to jedyny sposób, żeby wrócić do
przeglądu danej warstwy (przepis w §1), a nic nie kosztują.

---

## 3. Do naprawy — znane, odłożone świadomie

Każda pozycja pochodzi z przeglądu i została zweryfikowana w kodzie. Odłożone, bo wymagają
decyzji albo zmiany schematu, a nie dopisania linijki.

- [ ] **Nieograniczone `IN` w historii typów i statystykach profilu.** `history()` oraz
  `ProfileStatsService.collectMatchBets` wrzucają **wszystkie** kiedykolwiek obstawione
  `fixture_api_id` do jednego `IN`, na każdej stronie. Przy tysiącach meczów to pełny skan
  i twardy limit 65 535 parametrów Postgresa. Poprawka to `EXISTS`/join, ale ten join przecina
  granicę modułów (`predictions` nie sięga do `fixtures`) — **wymaga decyzji**.
- [ ] **`CurrentUserPort` skopiowany w sześciu modułach** (`O-9`) — zostaje kopiowany czy ląduje
  w `shared`.
- [ ] **Publiczny katalog nie ma żadnego cache'u.** `fixtureSquads` schudł (agregaty sezonu są już
  zawężone do kadry meczu, patrz `git log`), ale `/api/fixtures/*/players` i `/lineups` nadal liczą
  wszystko od zera przy każdym żądaniu, bez tokenu i bez `@Cacheable` — a szczyt ruchu wypada godzinę
  przed gwizdkiem. W repo nie ma **ani jednej** adnotacji cache'ującej, więc to nie jest dopisanie
  linijki: trzeba wybrać nośnik (Redis jest, §3 go do tego przewiduje), TTL i to, czy cache ma być
  wyłączony w testach integracyjnych (`@IntegrationTest` to teraz jedno miejsce).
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

Znaleziska zweryfikowane w kodzie na `master`. **Większość naniesiona i sprawdzona na działającym
mocku**; zostało to, co niżej ma jeszcze otwarty checkbox. To narzędzia deweloperskie, więc nic
z tego nie boli użytkownika; boli nas, bo mock istnieje po to, żeby dało się w dev uruchomić
najtrudniejsze ścieżki aplikacji.

**Zostało — jedna pozycja, bo czeka na decyzję:**

- [ ] **Świat nie umie odwołać meczu ani cofnąć gola** — `schedule.js` `statusAt` emituje wyłącznie
  `NS/1H/HT/2H/FT`, a `scoreAt` liczy widoczne zdarzenia, więc rośnie monotonicznie i `score.fulltime`
  zawsze jest wypełnione. Martwe w dev zostają: `FixtureCancelledEvent` → VOID,
  `FixtureResultCorrectedEvent` z `result_signature`, FINISHED bez wyniku → VOID (to, po co
  `MatchResult` trzyma `Integer` zamiast `int`) i strażnik z §7c „gol tylko gdy suma **wzrosła**",
  dopisany po tym, jak cofnięcie VAR 2:1 → 1:1 wysyłało push „GOL!". **To rozbudowa mocka, nie
  naprawa — czeka na decyzję, patrz §4.**
Wszystkie pozostałe znaleziska z tego przeglądu zostały naniesione i **sprawdzone na uruchomionym
mocku**:
egzekwowane limity dzienny i minutowy z prawdziwym 429 i niezamrożonymi nagłówkami, `/status`
poza pulą, składy dopiero w oknie godziny przed gwizdkiem, `last`/`next` odrzucające śmieci zamiast
zwracać cały sezon, nieliczbowa konfiguracja z ostrzeżeniem zamiast `NaN`, walidacja sezonu
w `/teams/statistics`, zegar żądania w `/players/squads`, `weightedPick` nietrafiający już w wagę
zero, kontuzje z całej kadry i bez powtórek, klucz cache'u liczony w O(1) zamiast przez zbudowanie
sezonu, oba braki w `http/`, a także oba cache'e (dopasowań i agregatów), które zamiast czyścić się
w całości po przekroczeniu progu wyrzucają teraz najdawniej używany wpis.

---

## 4. Do zbudowania — zakres ustalony 2026-08-29

Wszystkie pytania odpowiedziane jednym przebiegiem; **uzasadnienia i reguły w `CLAUDE.md` §11,
sekcja „Rozstrzygnięte 2026-08-29"**. Poniżej to, co z nich wynika do napisania. Kolejność moja,
od rzeczy najbardziej samodzielnych.

- [ ] **`INVALID_ARGUMENT` wypada z kasowania tokenów push** — `FcmPushSender.forgetToken` zostaje
  przy samym `UNREGISTERED`. Najmniejsza pozycja na liście, a zamyka realne ryzyko masowego
  wyrejestrowania. Test `FcmPushSenderTest` przypina dziś stare zachowanie.
- [ ] **Log przy przejęciu urządzenia** — `DeviceRegistrationService.register`, gdy token zmienia
  właściciela. Bez PII: id usera i platforma, nigdy token (§8).
- [ ] **Filtr `RESOLVED` tylko na moich typach** — symetrycznie do `PLACED`. Test przypina dziś
  zachowanie odwrotne, więc trzeba go przepisać razem ze zmianą.
- [ ] **Węższy zestaw rynków dla rozgrywek grupowych** — jeśli `standings` mają etykiety grup,
  oferuj tylko 4 rynki zawodnicze (jak puchar bez tabeli). Dotyka `SeasonMarketService`
  i `finishedSeasonOutcome`.
- [ ] **`GET /api/scoring-rules`** — punkty czytane z domyślnego rulesetu. Publiczny czy chroniony:
  bezosobowy, więc **publiczny** (§7), plus `@SecurityRequirements` i wpis w `SecurityRulesTest`.
- [ ] **Flaga `MOCK_CHAOS`** w mocku, domyślnie wyłączona: odwołania meczów, FINISHED bez wyniku
  i korekty wyniku w dół. Odblokowuje w dev ścieżki VOID (§5) i strażnika „gol tylko gdy suma
  wzrosła" (§7c), które dziś są martwe.
- [ ] **Zestaw gotowych awatarów** — lista do wyboru + walidacja przy zapisie profilu.
  `users.avatar_url` już istnieje, więc bez migracji.
- [ ] **Kolumna języka w `users`** — używana **wyłącznie** przy wysyłce kodu logowania. Migracja
  `V2`, na razie edytowana w miejscu.
- [ ] **Porównanie dwóch graczy na sumie punktów** — rozszerzenie `compare/{userId}` poza jeden
  mecz, widoczność ograniczona do współczłonków moich grup.
- [ ] **Eksport RODO** — `GET /api/me/account/export`, synchroniczny JSON: konto, typy, punkty,
  członkostwa. Bez pliku na dysku i bez linku z terminem.
- [ ] **Krótki kod zaproszenia z rotacją** — największy kawałek na tej liście. Nowa kolumna
  z unikalnością, wejście do grupy po kodzie zamiast po UUID, rotacja na żądanie właściciela
  i przy usunięciu członka (to jedyna droga, żeby wyrzucony nie wracał tym samym linkiem).
  Dotyka `groups`, `SecurityConfig`, kolekcji `http/` i migracji `V4`.

**Wypadło z MVP — nie zaczynaj bez nowej decyzji:** odznaki i osiągnięcia (z nimi
`Achievement.rewardPoints`), CRUD rulesetów per grupa, upload awatara, zgłaszanie i wyciszanie
graczy. Powody w `CLAUDE.md` §11.

---

## 5. Operacyjne

- [ ] **Weryfikacja pusha na prawdziwym telefonie** — potwierdzone jest tylko uwierzytelnienie
  w FCM (400 na zły token, nie 401/403). Dostarczenie i kasowanie tokenów po `UNREGISTERED`
  wymaga urządzenia. Przy okazji: nowy klucz `push.settled.void.*` musi mieć napis w aplikacji.
- [ ] **Front: sprawdzić `/v3/api-docs`** — schemat ma deklarować `application/json` zamiast `*/*`,
  a katalog ma być bez kłódki.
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

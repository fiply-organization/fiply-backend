# TODO — co zostało do zrobienia

> **Jedyne miejsce ze statusami.** `CLAUDE.md` mówi **jak** budujemy (architektura, decyzje,
> pułapki), `api-widoki.md` i `api-widoki-profil.md` — **czego oczekuje front**, ekran po ekranie.
> Ten plik mówi **co zostało**. Nic tu nie kronikujemy: pozycja zamknięta znika stąd, a jeśli
> zostawiła regułę wartą pamiętania, ląduje w `CLAUDE.md`.

**Stan na 2026-08-30:** `524 testy, 0 nieprzeszłych` (z Dockerem, integracyjne włącznie).
Cały flow „Typy" z makiet, grupy, rankingi, rynki sezonowe, powiadomienia, konto, statystyki
profilu, historia typów, rangi, eksport RODO i kody zaproszeń — zrobione. **Przegląd całego kodu
domknięty**, zakres produktowy ustalony i zbudowany. Otwarte jest tylko to, co niżej.

⚠️ **Migracje `V2`–`V7` były edytowane w miejscu** → przed startem stacku deweloperskiego
**`docker compose down -v`**, inaczej Flyway wywali się na checksumie. Ostatnie zmiany:
`users.language`, `groups.invite_code`, `user_predictions.settled_at`, `idx_fixtures_kickoff`.

---

## Zanim zaczniesz

**Uzasadnienie każdej poprawki jest w wiadomościach commitów, nie tutaj.** Są długie i opisują
*dlaczego*, a nie *co* — `git log` jest szybszy niż odtwarzanie tego z kodu. Sprawdź `git status`:
jeśli `master` wyprzedza `origin/master`, robota z ostatniej sesji nie jest jeszcze nigdzie indziej.

**Testy.** Pełny zestaw wymaga **Dockera** (Testcontainers) — bez niego wywala się ~76 testów
integracyjnych i **to nie jest błąd w kodzie** (§13 `CLAUDE.md`). Liczbę przejść czytaj
z `build/test-results/test/*.xml`, bo Gradle drukuje podsumowanie tylko przy porażce.
Mock ma **własne** testy, bez zależności: `npm test` w `mock-api-football/`.

**Trzy pułapki, które kosztowały czas w tej sesji — nie powtarzaj ich:**

1. **Skryptowana podmiana w plikach musi mieć asercję.** Repo ma **CRLF**, więc wieloliniowy wzorzec
   z `\n` cicho nie trafia, a `str.replace` nie protestuje. Trzy razy zmiana „przeszła" bez efektu,
   raz zostawiając połowę klas nieprzerobionych przy zielonym buildzie. Używaj `\r?\n` i sprawdzaj,
   ile podmian faktycznie zaszło.
2. **Mock zachowuje się „jak przed poprawką"** → sprawdź, czy na jego porcie nie wisi osierocony
   proces `node` z poprzedniej sesji. Serwer nie wstaje na `EADDRINUSE`, a odpowiada stara instancja.
3. **Seedy `@Sql` są współdzielone i nie resetują się same** (`ON CONFLICT DO NOTHING`). Test, który
   modyfikuje zaseedowany wiersz, musi po sobie posprzątać w `@AfterEach` — inaczej wywróci
   **inne** testy w tej samej klasie.

**Co robić dalej.** Nie ma już listy „weź od góry": wszystko, co dało się zrobić bez pytania,
zostało zrobione. Zostały trzy kubełki i każdy wymaga czegoś z zewnątrz:

- **§2** — dług, który wymaga **decyzji użytkownika** (granica modułów, TTL cache'u, kontrakt widoku),
- **§3** — rzeczy czekające na **urządzenie albo front**,
- **§4** — co **świadomie wypadło z MVP**; nie zaczynaj bez nowej decyzji.

Jeśli użytkownik prosi „rób dalej" bez wskazania, najuczciwsza odpowiedź to pokazać mu §2 i zapytać
o te trzy decyzje — każda odblokowuje konkretną pozycję.

---

## 1. Stos przeglądowy — zamknięty

Cały kod przeszedł przegląd w **stosie dziewięciu PR-ów** (#4–#12) przeciw pustej gałęzi `main`,
każdy o warstwę wyżej. **Wszystkie PR-y (#2–#12) zamknięte bez merge'a** — `master` zawiera całość,
a pusta baza `main` jest celowa; merge wsypałby do historii pusty katalog. Zweryfikowane przed
zamknięciem: żaden plik nie istnieje w `rev/9-dev-tools`, a nie na `master`.

**Dziewięć gałęzi `rev/*` zostaje na originie.** To jedyny sposób, żeby wrócić do przeglądu jednej
warstwy, a nic nie kosztują.

### Jak odpalić przegląd, żeby czytał to, co trzeba

Poziom wysiłku (`low`/`medium`/`high`/`xhigh`/`max`) to **cały argument** lokalnego `/code-review` —
numer po nim nie jest żadnym parametrem. Lokalny przegląd czyta **working diff**: niezacommitowane
zmiany plus `@{upstream}...HEAD`. Numer PR-a bierze **wyłącznie `ultra`** (płatne).

Sposób bez kredytów — zrób z diffu PR-a swój working diff:

```
git checkout -b review-N <gałąź PR-a>
git branch --set-upstream-to=origin/<gałąź bazowa PR-a> review-N
/code-review xhigh          # bez numeru
```

Przed odpaleniem sprawdź, że `git diff --stat @{upstream}...HEAD` zgadza się z `gh pr diff <N>` co do
liczby plików. Potem `git checkout master` i `git branch -D review-N`; na gałęzi roboczej **niczego
nie buduj ani nie commituj**, bo to stary wycinek stosu.

⚠️ **Stos gubi pliki, które na `master` są.** `rebuild_prs.py` (w katalogu roboczym sesji) weryfikuje,
że ostatnia gałąź różni się od `master` „wyłącznie plikami dokumentacji" — i przez to sito przeszło
zgubione `mock-api-football/README.md`, przez co recenzent zgłosił jego brak jako błąd. Przebudowując
stos, sprawdź, czy warunek nie przepuszcza czegoś istotnego.

---

## 2. Dług — każda pozycja czeka na decyzję

Wszystkie zweryfikowane w kodzie. Odłożone nie dlatego, że są trudne, tylko dlatego, że **wybór
należy do użytkownika**. Przy każdej zaznaczone, o co konkretnie zapytać.

- [ ] **Nieograniczone `IN` w historii typów i statystykach profilu.** `history()` oraz
  `ProfileStatsService.collectMatchBets` wrzucają **wszystkie** kiedykolwiek obstawione
  `fixture_api_id` do jednego `IN`, na każdej stronie. Przy tysiącach meczów to pełny skan i twardy
  limit 65 535 parametrów Postgresa. Poprawka to `EXISTS`/join — ale **join przecina granicę modułów**
  (`predictions` nie sięga do `fixtures`). → **decyzja: łamiemy granicę, czy denormalizujemy?**
- [ ] **Publiczny katalog nie ma żadnego cache'u.** `/api/fixtures/*/players` i `/lineups` liczą
  wszystko od zera przy każdym żądaniu, bez tokenu, a szczyt ruchu wypada godzinę przed gwizdkiem.
  Agregaty są już zawężone do kadry meczu, więc to nie jest pilne — ale w repo nie ma **ani jednej**
  adnotacji cache'ującej. → **decyzja: Redis + TTL 60 s + wyłączony w testach (`@IntegrationTest`)?**
  Jedna zgoda wystarczy, reszta jest mechaniczna.
- [ ] **Król strzelców liczony z pojedynczego wiersza, nie z sumy sezonu** (przegląd PR #6).
  `PlayerStatisticsSyncWriter` zapisuje wiersz per `(sezon, klub, zawodnik)`, a `findSeasonTopScorer`,
  `findTopScorers` i `searchPlayers` sortują po `s.goals` **bez `group by s.player`**. Zawodnik, który
  zmienił klub w obrębie ligi, ma dorobek rozbity na dwa wiersze: 12 + 10 przegrywa z 15, więc rynek
  `TOP_SCORER` (5 pkt) rozstrzyga się **na złego zawodnika**, a `/leaders` pokazuje go dwa razy.
  Poprawka to samo zapytanie (`group by` + `sum`). → **decyzja: przy sumie sezonu który klub pokazać
  przy nazwisku?**
- [ ] **`form` i serie nie zgadzają się co do meczu bez wyniku.** `formString` pomija taki mecz,
  a `streak` traktuje go jako przerwanie — drużyna po dwóch wygranych do zera i jednym `AWD` pokazuje
  `form = "WW"` obok `winStreak = 0`. Obie liczby są uczciwe osobno. → **decyzja z frontem: własny
  znak w `form`, czy opis rozbieżności w `@Schema`?**

**Bez decyzji, ale drobne — można wziąć w każdej chwili:**

- [ ] **Wysyłka do FCM leci wewnątrz transakcji nasłuchiwacza gola.** `@ApplicationModuleListener`
  otwiera `REQUIRES_NEW`, a `NotificationsApi.send` robi w środku synchroniczne `sendEach` —
  połączenie z bazą jest trzymane przez cały round-trip do Firebase. Zapisy są już bezpieczne
  (wycofywanie tokenów wyszło do `REQUIRES_NEW`), więc zostaje samo wołanie dostawcy. Ścieżka
  rozliczenia (`AFTER_COMMIT`) tego problemu nie ma.
- [ ] **Żadne `FOOTBALL_SYNC_*` nie dociera do kontenera `app`.** `application.yaml` mapuje komplet
  pokręteł syncu na zmienne środowiskowe, ale jawna lista `environment:` w `docker-compose.yml` nie
  zawiera **ani jednego** — łącznie z `FOOTBALL_SYNC_LEAGUES`, które na produkcji trzeba ustawić.
- [ ] **`CANDIDATE_ORDER` rozpakowuje nullowalne `Integer`** (`FixtureController`,
  `comparingInt(seasonGoals + seasonAssists)`). Dziś nie wybucha, bo sortuje tylko listę
  z `fixtureSquads` z `getOrDefault(..., 0)` — ale bliźniaczy `FootballApiImpl.toCandidate` przepuszcza
  `row.getGoals()` wprost, a te kolumny są nullowalne. Mina czeka na pierwszego, kto posortuje tym
  komparatorem `competitionPlayers`.
- [ ] **`matchCache` w mocku** — LRU już jest, ale próg 20000 wpisów przy dwóch ligach × dwóch sezonach
  bywa ciasny; mapa per sezon porzucana przy zmianie sezonu byłaby tańsza.

---

## 3. Czeka na urządzenie albo na front

- [ ] **Weryfikacja pusha na prawdziwym telefonie.** Potwierdzone jest tylko uwierzytelnienie w FCM
  (400 na zły token, nie 401/403). Dostarczenie i kasowanie tokenów po `UNREGISTERED` wymaga
  urządzenia. Przy okazji: klucz `push.settled.void.*` musi mieć napis w aplikacji.
- [ ] **Front: sprawdzić `/v3/api-docs`** — schemat ma deklarować `application/json` zamiast `*/*`,
  a katalog ma być bez kłódki.
- [ ] **Materializacja punktów grupowych** — dziś liczone na odczyt (`CLAUDE.md` §5). Bez sensu,
  dopóki nie ma różnych rulesetów per grupa (§4).

---

## 4. Świadomie poza MVP — nie zaczynaj bez nowej decyzji

Wycięte 2026-08-29, powody i konsekwencje w **`CLAUDE.md` §11, „Rozstrzygnięte 2026-08-29"**:

- **Odznaki i osiągnięcia** (z nimi `Achievement.rewardPoints`) — osobny moduł karmiony zdarzeniami.
- **CRUD rulesetów per grupa** — mechanika liczenia już działa, brakuje tylko tworzenia własnych.
- **Upload awatara** — jest zestaw gotowych; upload wciąga moderację obrazków.
- **Zgłaszanie i wyciszanie graczy** — nie ma czatu ani treści od graczy poza nickiem i awatarem.

Nadal otwarte w `CLAUDE.md` §11, poza zakresem tej listy: shared-prediction per grupa, wygląd
rozstrzygniętego rynku, liga z zerem zdarzeń w danym dniu.

---

## 5. Historia

Etapy 0–7 zamknięte (decyzje, szlif kontraktu, fundament danych, pionowe ekranu meczu, warstwa
społeczna i leaderboardy, rynki sezonowe, powiadomienia i CRUD grup, profil), po nich pełny przegląd
kodu w dziewięciu warstwach i zakres produktowy z 2026-08-29. Dług przedprodukcyjny z `review.md`
również. Reguły, które z tego zostały, żyją w `CLAUDE.md`, kontrakty ekranów w `api-widoki.md`
i `api-widoki-profil.md`. **`review.md` i `architektura-przeglad.md` są archiwalne.**

# TODO — co zostało do zrobienia

> **Jedyne miejsce ze statusami.** `CLAUDE.md` mówi **jak** budujemy (architektura, decyzje,
> pułapki), `api-widoki.md` i `api-widoki-profil.md` — **czego oczekuje front**, ekran po ekranie.
> Ten plik mówi **co zostało**. Nic tu nie kronikujemy: pozycja zamknięta znika stąd, a jeśli
> zostawiła regułę wartą pamiętania, ląduje w `CLAUDE.md`.

**Stan na 2026-09-05:** `578 testów, 0 nieprzeszłych` (z Dockerem, integracyjne włącznie).
Cały flow „Typy" z makiet, grupy, rankingi, rynki sezonowe, powiadomienia, konto, statystyki
profilu, historia typów, rangi, eksport RODO i kody zaproszeń — zrobione. **Przegląd całego kodu
domknięty**, zakres produktowy ustalony i zbudowany. Otwarte jest tylko to, co niżej.

⚠️ **Migracje `V2`–`V7` były edytowane w miejscu** → przed startem stacku deweloperskiego
**`docker compose down -v`**, inaczej Flyway wywali się na checksumie. Ostatnie zmiany:
`notification_settings.achievements` i `user_predictions.kickoff_at` (kolumna, CHECK i indeks
historii) — wcześniej `user_predictions.fixture_league_api_id`, `users.language`,
`groups.invite_code`, `user_predictions.settled_at`, `idx_fixtures_kickoff`.
`V8` (odznaki) to nowy plik, więc jego nie dotyczy.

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
zostało zrobione, a dług czekający na decyzje domknęły odpowiedzi z 2026-08-30 (snapshot
`kickoff_at` ze zdarzeniem zamiast nieograniczonego `IN`, myślnik w `form`, `Cache-Control`
na katalogu). Zostały dwa kubełki i każdy wymaga czegoś z zewnątrz:

- **§2** — rzeczy czekające na **urządzenie albo front**,
- **§3** — co **świadomie wypadło z MVP**; nie zaczynaj bez nowej decyzji.

Jeśli użytkownik prosi „rób dalej" bez wskazania, najuczciwsza odpowiedź to pokazać mu §2:
nic poza tym nie czeka na wykonanie po naszej stronie.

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

## 2. Czeka na urządzenie albo na front

- [ ] **Weryfikacja pusha na prawdziwym telefonie.** Potwierdzone jest tylko uwierzytelnienie w FCM
  (400 na zły token, nie 401/403). Dostarczenie i kasowanie tokenów po `UNREGISTERED` wymaga
  urządzenia. Przy okazji: klucz `push.settled.void.*` musi mieć napis w aplikacji.
- [ ] **Front: wygenerować klienta z `/v3/api-docs`.** Sam schemat jest już **zabezpieczony testem**
  (`OpenApiContractTest`): katalog bez kłódki, `me/*` i `groups` z kłódką, ciała jako
  `application/json`, nie `*/*`. Zostaje to, czego my nie sprawdzimy — czy wygenerowany klient
  faktycznie odwzorowuje kontrakty ekranów z `api-widoki*.md`. Do naniesienia po drodze:
  `PUT /api/me/notification-settings` wymaga teraz **trzeciego** pola `achievements`, a ekran
  „Odznaki" (`GET /api/me/achievements`) i punktacja grupy
  (`GET|PUT|DELETE /api/groups/{id}/scoring-rules`) nie mają jeszcze makiet.
- [ ] **Typ na rynku, który znika z oferty, zostaje `PENDING` na zawsze.** Kształt sezonu przed
  pierwszą kolejką bierze się z typu rozgrywki u dostawcy, a `standings` koryguje go później
  (`CLAUDE.md` §11, „Rozstrzygnięte 2026-09-03"). Jedyny realny przypadek: Liga Mistrzów, którą
  dostawca nazywa `League` — do czasu opublikowania tabeli fazy ligowej oferuje spadkowicza, a potem
  przestaje. Licznik „x/6" już tego nie pokazuje (liczy wyłącznie rynki oferowane), ale sam wiersz
  w `user_predictions` zostaje nierozliczony. Do domknięcia, gdy wejdzie pierwsza taka rozgrywka:
  albo `VOID` przy zniknięciu rynku, albo kasowanie typu. **Nie zgadujemy dziś** — obie drogi zabierają
  graczowi typ, a nie ma na czym sprawdzić, która mniej boli.
- [ ] **Faza pucharowa: runda, dwumecz, karne, drabinka** (przegląd frontu 2026-09-05, jego §1.6).
  Największa pozycja z listy i jedyna, która jest **nową funkcją**, nie poprawką kontraktu.
  `fixtures.round` mamy w bazie od początku i wystawienie go w `CompetitionFixture` jest tanie;
  reszta nie: `Score` nie ma karnych (dostawca daje `score.penalty`, my nie mapujemy), nie ma
  pojęcia dwumeczu ani pary, a `GET /api/competitions/{id}/bracket` musiałby wyprowadzić drabinkę
  z samych meczów — u dostawcy nie ma pola „ta para zasila tamtą". **Nie zaczynaj bez decyzji,
  co dokładnie rysuje ekran**: sama runda + karne odblokowują większość, drabinka z krawędziami
  to osobny etap.
- [ ] **Pasma tabeli w fazie ligowej pucharów europejskich** (jego §2.7). `QualificationZone`
  ma `CHAMPIONS_LEAGUE`/`EUROPA_LEAGUE`/`CONFERENCE_LEAGUE`/`PROMOTION`/`RELEGATION`/`NONE`,
  więc trzy pasma LM (1–8 bezpośrednio, 9–24 baraże, 25–36 odpadnięcie) nie mają wartości i front
  koloruje je krajowymi jako nośnikami koloru. Brakuje **wejścia**, nie enuma: mapowanie idzie
  z `standings[].description` dostawcy, a nasz mock takich opisów nie emituje, więc nie ma na czym
  tego sprawdzić przed pierwszym prawdziwym sezonem europejskim.
- [ ] **Poprzednia pozycja w globalnym rankingu** (jego §2.5). `MatchRanking.Row.trend` istnieje
  i liczy się z punktów bez tego meczu, ale `Leaderboard.Row` nie ma `previousRank` — leaderboard
  to sorted set w Redisie, czyli **stan bieżący bez historii**. Wymaga drugiego klucza (snapshot
  z poprzedniej doby) albo kolumny, więc to decyzja o przechowywaniu, nie dopisanie pola.
- [ ] **Punkty „na razie" w trakcie meczu** (jego §5.3). Dziś `MatchRankingRow.points` sumuje
  `globalPoints`, a te są zerowe do rozliczenia (§5: liczymy tylko na `FINISHED`), więc w trakcie
  meczu ranking pokazuje same zera. Dane są: `FootballApi.resultSnapshot` mówi, co jest prawdą
  teraz, a `ScoringRulesView` niesie stawki. **Rekomendacja: liczyć po stronie serwera** — inaczej
  ten sam regulamin ma dwie implementacje i rozjedzie się przy pierwszej zmianie punktacji.
  Wymaga decyzji, bo to nowe pole i nowy odczyt na gorącej ścieżce.
- [ ] **„Ile prób zostało" przy kodzie logowania** (jego pytania końcowe). `Retry-After` przy 429
  jest do dodania bez wątpliwości, ale liczba pozostałych prób **koliduje z anty-enumeracją**
  (§7a): dla nieznanego adresu licznika nie ma, więc każda odpowiedź „zostały 3 próby" potwierdza,
  że konto istnieje. Albo godzimy się na ten wyciek, albo klient odlicza po swojej stronie.
  **Wymaga decyzji usera.**
- [ ] **Materializacja punktów grupowych** — dziś liczone na odczyt (`CLAUDE.md` §5). Odblokowane
  2026-08-30 razem z własną punktacją grupy: dopóki wszyscy grali domyślnym rulesetem, nie było
  czego materializować. Uwaga: materializacja **odbiera** dzisiejszą własność, że zmiana reguł
  przelicza też mecze już rozliczone — trzeba będzie zdecydować, co się dzieje ze starymi.

---

## 3. Świadomie poza MVP — nie zaczynaj bez nowej decyzji

Wycięte 2026-08-29, powody i konsekwencje w **`CLAUDE.md` §11, „Rozstrzygnięte 2026-08-29"**.
**Dwie z czterech wróciły do zakresu 2026-08-30** (decyzja usera) i **obie są zrobione**: własna
punktacja grupy i odznaki. Poza MVP zostają:

- **Upload awatara** — jest zestaw gotowych; upload wciąga moderację obrazków.
- **Zgłaszanie i wyciszanie graczy** — nie ma czatu ani treści od graczy poza nickiem i awatarem.

Nadal otwarte w `CLAUDE.md` §11, poza zakresem tej listy: shared-prediction per grupa, liga
z zerem zdarzeń w danym dniu.

---

## 4. Historia

Etapy 0–7 zamknięte (decyzje, szlif kontraktu, fundament danych, pionowe ekranu meczu, warstwa
społeczna i leaderboardy, rynki sezonowe, powiadomienia i CRUD grup, profil), po nich pełny przegląd
kodu w dziewięciu warstwach i zakres produktowy z 2026-08-29. Dług przedprodukcyjny z `review.md`
również. Reguły, które z tego zostały, żyją w `CLAUDE.md`, kontrakty ekranów w `api-widoki.md`
i `api-widoki-profil.md`. **`review.md` i `architektura-przeglad.md` są archiwalne.**

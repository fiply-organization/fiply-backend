# TODO — co zostało do zrobienia

> **Statusy otwartych zadań żyją od 2026-10-15 w [projekcie Fiply na GitHubie](https://github.com/orgs/fiply-organization/projects/1).** Punkt z linkiem do ticketu zamyka się w tickecie (`Fixes #nr` w PR), nie tutaj; tutaj zostaje kontekst.

> **Poza ticketami jedyne miejsce ze statusami.** `CLAUDE.md` mówi **jak** budujemy (architektura, decyzje,
> pułapki), `BACKEND-NEEDS.md` w `fiply-app` — **czego oczekuje front**, ekran po ekranie.
> Ten plik mówi **co zostało**. Nic tu nie kronikujemy: pozycja zamknięta znika stąd, a jeśli
> zostawiła regułę wartą pamiętania, ląduje w `CLAUDE.md`.

**Stan na 2026-10-05:** `933 testy, 0 nieprzeszłych` (z Dockerem, integracyjne włącznie). Serwerowa część
`BACKEND-NEEDS.md` z 2026-10-05 jest zrobiona; co zostało po stronie człowieka i aplikacji — `docs/DO-USTAWIENIA.md`.
Cały flow „Typy" z makiet, grupy, rankingi, rynki sezonowe, powiadomienia, konto, statystyki
profilu, historia typów, rangi, eksport RODO i kody zaproszeń — zrobione. **Przegląd całego kodu
domknięty**, zakres produktowy ustalony i zbudowany. Otwarte jest tylko to, co niżej.

⚠️ **Migracje `V2`–`V7` były edytowane w miejscu** → przed startem stacku deweloperskiego
**`docker compose down -v`**, inaczej Flyway wywali się na checksumie. Ostatnie zmiany:
`V2` (`login_generated` domyślnie `FALSE`), `V3` (`search_name`, `history_synced_at`, `season_team_results`, `clean_sheet_backlog`, `elapsed_extra`), `V5` (`held_at`) i `V6` (`groups` zamiast
`achievements`) (2026-10-05),
`V7` napisane od nowa pod sezony rang (`rank_seasons`, `player_rank_seasons`, `rank_days`; 2026-09-29), przełączniki `match_start` i `friends` w `V6`, `user_predictions.max_points` i `fixture_season_year`
w `V5`, sezony grupy (`group_leagues.season_year`, `finished_at`, `group_season_members`) w `V4` oraz nowa
`V9` (znajomi) (2026-09-28),
zniknięcie `groups.ruleset_id` z `V4` i unikat `season_market_results` na zwycięzcę w `V5` (2026-09-28),
nowa punktacja w seedzie `V4` i zniknięcie `point_rulesets.season_market_points` (2026-09-25),
unikat `users.email`, `users.login` i tożsamości `EMAIL` na `lower(...)` oraz `users.login_changed_at` (2026-09-24),
wcześniej
`fixtures.penalty_home`/`penalty_away` (2026-09-05) i `fixtures.winner_side` — wcześniej
`notification_settings.achievements`, `user_predictions.kickoff_at` (kolumna, CHECK i indeks
historii), `user_predictions.fixture_league_api_id`, `users.language`,
`groups.invite_code`, `user_predictions.settled_at`, `idx_fixtures_kickoff`.
`V8` (odznaki) to nowy plik, więc jego nie dotyczy.

---

## Na następną sesję (zapisane 2026-10-16)

Stan: `master` = `9e752d9`, wszystko na **dev i prod**, 1043 testy zielone. Blue/green z obrazu
`ghcr.io/fiply-organization/fiply-backend:<sha>`; prod wdraża user ręcznie („Run workflow” → `prod`).
Zrobione 2026-10-15/16 (szczegóły w PR #32–#34, #54, #55, #57):
- kolory strojów ze składów (`TeamLineup.kit`), zdjęcia osób wyłączone flagą `FOOTBALL_PERSON_PHOTOS`;
- **API admina do jobów syncu** (`/api/admin/sync/quota`, `/jobs`, `POST /jobs/{job}/runs` z `batch`/`reserve` tylko
  dla backfilli — inny job z body → 400) i wszystkie zmienne `application.yaml` w `docker-compose.yml`;
- backfill szczegółów nie staje na zdublowanym zawodniku w składzie; prod: 1058/1058 zakończonych meczów ma przebieg,
  statystyki i skład, 968 ma kolory (90 bez kolorów to brak u dostawcy, sprawdzone);
- **koszt API-Football** policzony (`docs/agent/api-football.md`, akapit „Dzienny koszt”): sobota ~2 500–2 800
  z 7 500; `max-pages` 200 (puchary były ucinane na 60 stronach: LK 1 200 → 1 917 zawodników, LM 1 276 → 1 789),
  nocne składy tylko drużyn z meczem do rozegrania, zakończone sezony (Mundial 2026, Euro 2024) nie są odpytywane.

Do sprawdzenia od razu:
- [ ] Wieczorem 2026-10-16 i po nocy: `GET /api/admin/sync/quota` na prodzie — zużycie dnia = 7 500 − `dayRemaining`;
      porównać z szacunkiem. Po nocnym bloku 04:00–04:50 `~/fiply-api-koszt.sql` (u usera w katalogu domowym):
      LK/LM nie mogą wrócić do 1 200, Mundial/Euro bez zmian.
- [ ] Logowanie kodem w Postmanie (prod) — user dostawał 401 „Invalid or expired code”; przyczyna po stronie
      środowiska/zmiennej `code`, nie serwera. Jeśli wróci po wybraniu środowiska fiply-prod i wpisaniu kodu wprost
      w body, sprawdzić logi `EmailCodeService`.

- [app#9](https://github.com/fiply-organization/fiply-app/issues/9) **Odpowiedź do Patryka** po jego odpowiedziach z 2026-10-14 — wysłać nowe `openapi.json` i kolekcję Postmana
      (stare z 18:00 mają jeszcze usunięte endpointy).
- [#40](https://github.com/fiply-organization/fiply-backend/issues/40) **B1 (wymagalność pól w OpenAPI)** — Patryk się zgodził, osobnym krokiem i z zapowiedzią, bo zmienia wiele typów.
- [#39](https://github.com/fiply-organization/fiply-backend/issues/39) **Pushe** — osobny krok z Patrykiem (rejestracja urządzenia, 18 kluczy tekstów).
- [#42](https://github.com/fiply-organization/fiply-backend/issues/42) **Następne z obciążenia:** dwa pozostałe zapytania drabinki (strona i pozycja oglądającego, ~74 s ze 175 s);
      C5–C7 w `docs/raporty/obciazenie-2026-10.md`.
- [#35](https://github.com/fiply-organization/fiply-backend/issues/35), [#36](https://github.com/fiply-organization/fiply-backend/issues/36) **Serwer:** kopia bazy poza Hetznerem (`docs/DO-USTAWIENIA.md` §2, punkty 1–5) — najważniejsze przed użytkownikami;
      potem monitoring/alerty i podstawy systemu (łatki, firewall, fail2ban — najpierw sprawdzić stan).
- [x] [#43](https://github.com/fiply-organization/fiply-backend/issues/43) **Sekrety w menedżerze haseł** (zrobione 2026-10-15) — user przenosi `.env` dev i prod (polecany Bitwarden), `docs/DO-USTAWIENIA.md` §2.
- [#52](https://github.com/fiply-organization/fiply-backend/issues/52) Zmierzyć czas wdrożenia dev z cache przy pierwszym pushu zmieniającym `src` (pierwszy build bez cache: 461 s).

- [x] **CI/CD krok 3 (bezpieczniki):** automatyczny `deploy/deploy.sh rollback`, gdy smoke test w `deploy.yml` padnie;
      kopia bazy (`deploy/backup-postgres.sh`) przed każdym wdrożeniem **prod**, zanim wejdą migracje.
- [#44](https://github.com/fiply-organization/fiply-backend/issues/44) **Po 2026-10-19 sprawdzić pierwszy przebieg `Deploy`** — `ubuntu-latest` przechodzi na Ubuntu 26 (adnotacja GitHuba).
- [x] **Zdjęcia piłkarzy z DiceBear na dev** — wchodzą przy nocnym syncu 04:30; sprawdzić, że `players.photo` się podmieniło
      (herby i logo rozgrywek są już nowe).
- [x] **Rozliczenie dzisiejszych typów na dev** (mecz `2488662` Meteor Star – Obsidian Club, konta Karol i Essa) — czy dostały
      punkty i czy aplikacja je pokazuje.
- [x] **Wiadomość do Patryka** (wysłana 2026-10-13): zgłoszenia `POST /api/users/{userId}/report`, `RankView.longestPointsStreak`,
      `bets`/`viewerBets` w historii, `?started=true`, `GET /api/me/compare/{userId}/fixtures`, `LineupPlayer.photo` (zdjęcia w składach — `lineupRows` w `typy/[matchId].tsx` musi je przekazać do `PlayerSummary`); odświeżyć `api/openapi.json` (na dev docs są wyłączone — eksport z testów: `build/openapi.json`).
- [#45](https://github.com/fiply-organization/fiply-backend/issues/45) **K33/K34** z Patrykiem: kto obsługuje zgłoszenia i jakie są kary; dziś zgłoszenia widać tylko w `GET /api/admin/reports`
      (rolę ADMIN nadać sobie ręcznie w bazie).
- [app#10](https://github.com/fiply-organization/fiply-app/issues/10) **Expo Go na iPhonie** — nie wiadomo, czy aplikacja w nim wstała; logowanie Apple tam nie zadziała. Dev build na telefon
      dopiero po zatwierdzeniu konta Apple Developer.
- [x] Stałe nazwy `backend-blue`/`backend-green` zamiast numerów kontenerów — zrobione 2026-10-14.

---

## Zanim zaczniesz

**Uzasadnienie każdej poprawki jest w wiadomościach commitów, nie tutaj.** Są długie i opisują
*dlaczego*, a nie *co* — `git log` jest szybszy niż odtwarzanie tego z kodu. Sprawdź `git status`:
jeśli `master` wyprzedza `origin/master`, robota z ostatniej sesji nie jest jeszcze nigdzie indziej.

**Testy.** Pełny zestaw wymaga **Dockera** (Testcontainers) — bez niego wywala się ~76 testów
integracyjnych i **to nie jest błąd w kodzie** (§13 `CLAUDE.md`). Liczbę przejść czytaj
z `build/test-results/test/*.xml`, bo Gradle drukuje podsumowanie tylko przy porażce.
Mock ma **własne** testy, bez zależności: `npm test` w `mock-api-football/`.
Oba zestawy odpala lokalny hook `pre-push` na czystym checkoucie wypychanego commita i **blokuje push
przy wyłączonym Dockerze**. W Actions (`ci.yml`) chodzą tylko na żądanie, jako zapasowa droga do statusu
`tests`, bez którego `deploy.yml` nie wdraża (`docs/agent/infra.md`).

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

⚠️ **Przed pierwszym wdrożeniem pierwszeństwo ma `docs/prod-readiness.md`** (przegląd z 2026-09-24):
blokery startu, które wyszły poza mockiem — m.in. `page=1` odrzucane przez `/fixtures` prawdziwego API
i utrata punktów przy równoległym rozliczaniu. Dopóki ma nieodhaczone pozycje, akapit niżej go nie dotyczy.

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

**Gałęzie `rev/*` i pusta `main` zostały usunięte 2026-09-24** (decyzja usera: na originie zostaje
wyłącznie `master`). Nic nie przepadło: końcówki `rev/1`…`rev/9` są identyczne z `refs/pull/4/head`…
`refs/pull/12/head`, a GitHub trzyma te refy dla zamkniętych PR-ów. Warstwę przywraca się
`git fetch origin pull/<N>/head:review-<N>` albo przyciskiem „Restore branch" na stronie PR-a.

### Jak odpalić przegląd, żeby czytał to, co trzeba

Poziom wysiłku (`low`/`medium`/`high`/`xhigh`/`max`) to **cały argument** lokalnego `/code-review` —
numer po nim nie jest żadnym parametrem. Lokalny przegląd czyta **working diff**: niezacommitowane
zmiany plus `@{upstream}...HEAD`. Numer PR-a bierze **wyłącznie `ultra`** (płatne).

Sposób bez kredytów — zrób z diffu PR-a swój working diff:

```
git fetch origin pull/<N>/head:review-N pull/<N-1>/head:review-base
git checkout review-N
git branch --set-upstream-to=review-base review-N
/code-review xhigh          # bez numeru
```

Przed odpaleniem sprawdź, że `git diff --stat @{upstream}...HEAD` zgadza się z `gh pr diff <N>` co do
liczby plików. Dla PR-a #4 (pierwsza warstwa) bazą jest pusta `main`, której już nie ma — jej jedyny commit to rodzic
`refs/pull/4/head`, więc upstreamem jest `review-N~1`. Potem `git checkout master` i
`git branch -D review-N review-base`; na gałęzi roboczej **niczego
nie buduj ani nie commituj**, bo to stary wycinek stosu.

⚠️ **Stos gubi pliki, które na `master` są.** `rebuild_prs.py` (w katalogu roboczym sesji) weryfikuje,
że ostatnia gałąź różni się od `master` „wyłącznie plikami dokumentacji" — i przez to sito przeszło
zgubione `mock-api-football/README.md`, przez co recenzent zgłosił jego brak jako błąd. Przebudowując
stos, sprawdź, czy warunek nie przepuszcza czegoś istotnego.

---

## 2. Czeka na urządzenie albo na front

- [#39](https://github.com/fiply-organization/fiply-backend/issues/39) **Weryfikacja pusha na prawdziwym telefonie.** Potwierdzone jest tylko uwierzytelnienie w FCM
  (400 na zły token, nie 401/403). Dostarczenie i kasowanie tokenów po `UNREGISTERED` wymaga
  urządzenia. Przy okazji: klucz `push.settled.void.*` musi mieć napis w aplikacji.
- [app#9](https://github.com/fiply-organization/fiply-app/issues/9) **Front: wygenerować klienta z `/v3/api-docs`.** Sam schemat jest już **zabezpieczony testem**
  (`OpenApiContractTest`): katalog bez kłódki, `me/*` i `groups` z kłódką, ciała jako
  `application/json`, nie `*/*`. Zostaje to, czego my nie sprawdzimy — czy wygenerowany klient
  faktycznie odwzorowuje kontrakty ekranów z `BACKEND-NEEDS.md` aplikacji. Do naniesienia po drodze:
  `PUT /api/me/notification-settings` wymaga teraz **trzeciego** pola `achievements`, a ekran
  „Odznaki" (`GET /api/me/achievements`) nie ma jeszcze makiety. Punktacji grupy **nie ma** od
  2026-09-28: `/api/groups/{id}/scoring-rules` i `pointsPerGroup` zniknęły, a zasady aplikacja czyta
  z publicznego `GET /api/scoring-rules`. Przy „Przerwij" na kroku nazwy aplikacja woła
  `DELETE /api/me/account/sign-up` (konto kasowane twardo, `CLAUDE.md` §7e).
- [#47](https://github.com/fiply-organization/fiply-backend/issues/47) **Typ na rynku, który znika z oferty, zostaje `PENDING` na zawsze.** Kształt sezonu przed
  pierwszą kolejką bierze się z typu rozgrywki u dostawcy, a `standings` koryguje go później
  (`CLAUDE.md` §11, „Rozstrzygnięte 2026-09-03"). Liga Mistrzów, LE i LK **tego już nie mają**
  (2026-09-29): spadkowicza nie dostaje żadna rozgrywka z `decidedByFinal`, bo to wiemy z konfiguracji
  od pierwszego dnia, a najgorszą drużynę fazy ligowej obstawia się `LEAGUE_PHASE_LAST`. Zostaje liga
  bez spadków, którą dostawca nazywa `League` (np. MLS): do pierwszej tabeli oferuje spadkowicza, potem
  przestaje, a wiersz w `user_predictions` zostaje nierozliczony. Do domknięcia: albo `VOID` przy
  zniknięciu rynku, albo kasowanie typu — obie drogi zabierają graczowi typ.
- [x] ~~**Drabinka pucharowa: dwumecz i krawędzie par**~~ — **weszła 2026-09-06** razem z makietą
  „Faza pucharowa". Mój wcześniejszy wniosek („krawędzi nie da się zbudować, bo dostawca nie ma pola
  ta-para-zasila-tamtą") był **za mocny**: ekran nie potrzebuje pozycji z losowania, tylko linii do
  pary, która już się rozegrała, a to wynika z drużyn. Szczegóły w `CLAUDE.md` §11 (2026-09-06).
  Warunkiem był dzienny sync całego sezonu — okno −1/+7 dni nie zawiera ani przyszłych rund, ani
  finału.
- [x] ~~**Pasma tabeli w fazie ligowej pucharów europejskich**~~ — **weszło 2026-09-06.**
  `KNOCKOUT_DIRECT`/`KNOCKOUT_PLAYOFF`/`ELIMINATED` liczy `FootballApiImpl.standings`, ale **tylko
  dla rozgrywek z `app.football.knockout-league-ids`**: w tabeli krajowej opis „Promotion - Champions
  League" znaczy awans **do** LM, a w tabeli LM to samo zdanie znaczy etap w niej samej, więc pasmo
  wybiera rozgrywka, nie tekst. ⚠️ Zostaje **jedna niesprawdzona rzecz**: dokładne brzmienie opisów
  dostawcy. Mock ich nie emituje, więc mapowanie fraz („knockout", „play-off") to najlepsze odczytanie
  dokumentacji, nie zweryfikowany fakt. Nierozpoznane brzmienie schodzi na `ELIMINATED`, czyli psuje
  się widocznie i naprawia jedną linią — **sprawdź przy pierwszym prawdziwym sezonie europejskim**.
- [x] ~~**Lista grup nie ma czym wypełnić karty**~~ — **weszło 2026-09-07.** `GroupInfo` niesie
  `memberCount`, `memberPreview` (≤3, najstarsi stażem) i `myRank`; wcześniej narysowanie ekranu
  z pięcioma grupami kosztowało jedenaście żądań. `myRank` liczy `leaderboard` przez interfejs
  `GroupRankProvider` **publikowany przez `groups`** — odwrotna strzałka domykałaby cykl (`CLAUDE.md`
  §11, 2026-09-07). Pozycja bierze się z **punktów globalnych**, tak samo jak
  `GET /api/leaderboard?groupId=` — czyli liczy się **cały dorobek gracza, także sprzed dołączenia
  do grupy** (decyzja usera 2026-09-13, `CLAUDE.md` §11).
- [#50](https://github.com/fiply-organization/fiply-backend/issues/50) **Strzelec, asysta i kartki nie liczą się do `livePoints`** (2026-09-05). Nie jest to dług
  w kodzie, tylko konsekwencja limitu dostawcy: `fixture_events` dociągamy przy `FINISHED`, bo na
  żywo kosztowałyby zapytania z puli 100/dzień (`CLAUDE.md` §7c). Gdyby kiedyś wszedł płatny plan
  albo webhook, te trzy rynki dołączą do `livePoints` **bez zmiany kontraktu** — pole już jest.

---

## 2a. Potrzeby aplikacji mobilnej — `API-GAPS.md` i `BACKEND-NEEDS.md` (od 2026-09-24)

Dwa dokumenty od autora aplikacji (leżą w katalogu repo). **Ich kontrakt to migawka z 2026-09-06**,
więc część luk była zamknięta, zanim do nas dotarły: 21, 22, 23, 24, 25, 27, 39, 40, 44, 45, 16
i pasma LM z 17, 63, połowa 67, K54, K59. Zrobione 2026-09-24 (po commicie na pozycję): kod
zaproszenia bez myślnika (K60), typowane odpowiedzi tworzenia i dołączania do grupy z `alreadyMember`
(luki 28, 30), nick unikalny bez względu na wielkość liter (K5), termin rynków = pierwszy gwizdek
(K56), pominięty rynek nie kasuje typu (K57), `ProfileStats.predictions` tylko rozliczone (K69),
minuta między kodami (K4), nick raz na 30 dni (decyzja 65), zmiana e-maila wylogowuje inne urządzenia
(K71), okres gry i seria karnych na osi czasu (luka 65), forma sprzed meczu (K11).

- [#48](https://github.com/fiply-organization/fiply-backend/issues/48), [#49](https://github.com/fiply-organization/fiply-backend/issues/49) **Zdecydowane 2026-09-24 (druga tura, `CLAUDE.md` §11), do zrobienia — duże:** z rangi nic.
  **Zrobione 2026-09-29:** ranga z paska skuteczności w sezonach rang, per sport, model analityka przyjęty
  bez zmian (K43, K44–K46, K23, K68, K77, luki 48, 50, 52, 53, 61 i sezony z luki 49; `CLAUDE.md` §11
  „Rozstrzygnięte 2026-09-29”), tabela graczy według rangi (`/api/leaderboard/ladder`, luki 57–59)
  i najdłuższa seria meczów z punktami (`ProfileStats.longestPointsStreak`, reszta luki 49).
  ⚠️ `V7` napisane od nowa → `docker compose down -v`. Przełącznik per rodzaj pusha (K74 —
  decyzja usera 2026-09-28: przełącznik wchodzi razem ze swoim pushem; start meczu **zrobiony 2026-09-28**
  (`push.kickoff.*`, przełącznik `matchStart`); zostały kartka — czeka na P2-1 —
  i dodanie do grupy — czeka na zaproszenia do grupy, potrzeba 192 aplikacji). **Zrobione 2026-09-28:** grup
  nie da się rozwiązać, ostatni wychodzący zabiera grupę, usunięcie konta dopiero po przekazaniu grup (K65,
  K72); znajomi jako zaakceptowana relacja z osobistym linkiem, zakładka „Znajomi" w rankingu, push
  i przełącznik `friends` (K66, luki 56, 60); ranking grupy z aktywnych sezonów, grupa śledzi sezony,
  zamrożone tabele końcowe zakończonych, filtr sezonu, skuteczność w wierszu i remis po skuteczności
  (K61, K63, K64, luki 35, 62, 64), razem z cudzymi typami z jednego sezonu
  (`/api/users/{userId}/predictions?leagueApiId=&season=`, punkt 4 luki 62).
- [x] ~~**Zdecydowane 2026-09-24 — mniejsze**~~ — **zrobione 2026-09-28:** mecz przełożony = `VOID`,
  a po nowym terminie typy znikają i gracz typuje od nowa (K8, decyzja usera; `CLAUDE.md` §5); kartki
  0 / 1–4 / 5+ (K49) i eksport mailem jako link (K41, `CLAUDE.md` §7f; na serwerze trzeba ustawić
  `PUBLIC_URL`). Aplikacja potrzebuje napisu dla `push.settled.postponed.*`. Skuteczność jako punkty ÷
  maksimum możliwe (K70) — też zrobione 2026-09-28, a w kafelku rangi razem z nowym modelem 2026-09-29.
- [x] ~~Punktacja~~ — **zrobione 2026-09-25** (decyzja usera): 4 / 2 / 2 / 2 / 1 i tabela rynków sezonowych
  (`CLAUDE.md` §5); 2026-09-28 zniknęła całkiem punktacja per grupa (K62). Otwarte u autora aplikacji:
  K15, K17, K18, K29, K30, K33, K34. Push o odznace zostaje ze swoim przełącznikiem (decyzja usera 2026-09-28).
- [x] ~~Każdy spadkowicz i remis liderów trafiają (K24, K25)~~ — **zrobione 2026-09-28**: rynek ma zbiór
  zwycięzców, barażowicz nie trafia (decyzja usera), `SeasonMarketView.result` → `results` (`CLAUDE.md` §5).
  ⚠️ Zmiana `V5` (unikat `season_market_results`) → `docker compose down -v`.
- [x] ~~Przerwana rejestracja (K1, K2, K53)~~ — **zrobione 2026-09-28** (decyzja usera):
  `DELETE /api/me/account/sign-up` kasuje konto twardo, póki gracz nie wybrał nicku i nie ma typu ani
  grupy (`CLAUDE.md` §7e).
- [ ] **Średnie, zgodne z modelem:** ranga innego gracza — **zrobione 2026-09-29** (`/api/users/{userId}/rank/**`,
  reszta luki 52); **zrobione 2026-09-28:** rozliczone typy innego gracza (36), punkty per rozgrywki (51) i statystyki
  innego gracza (52), pod `/api/users/{userId}/…`, oraz postęp sezonu (32, `CompetitionInfo.progress`);
  odmowa usunięcia członka i rozgrywek w trakcie sezonu (55, K35, K36) — **zrobione 2026-09-28**; strefy fazy grupowej, reguły tie-breaku per rozgrywki
  (17 — przeczy §10, więc też decyzja). Zrobione 2026-09-28: strefa czasowa w endpointach z datą (K55),
  kandydaci pod rynek czystych kont (K13), etykieta turnieju „25/26" (K75) oraz rynki LM/LE/LK — status
  `UPCOMING` do końca baraży, finał do 1/8, faza ligowa od jej pierwszego gwizdka (26, K51, K58, K76).
  Pusha o otwarciu rynku nie będzie (decyzja usera 2026-09-28).
- [ ] **Brak źródła danych:** ranking FIFA i UEFA (K19, K52), liczby zawodników turnieju z sezonu
  klubowego (K20), liczby z poprzedniego sezonu przy kandydatach (K13–K18).
- [#41](https://github.com/fiply-organization/fiply-backend/issues/41), [#51](https://github.com/fiply-organization/fiply-backend/issues/51) **Prośby frontu z 2026-10-12, otwarte** (zrobione tego dnia: rozbite przerwy `LivePeriod`, minuta w
  `BracketLeg`, pełna lista sprzecznych typów, liczby z poprzedniego sezonu w `myPick`, znacznik `national`,
  strefy w grupach turniejów sprawdzone na mundialach 2022/2026 i Euro 2024, `logo` reprezentacji to flaga,
  wartości VAR zebrane z obu mundiali):
  - [#41](https://github.com/fiply-organization/fiply-backend/issues/41) **Poprzednie sezony tabeli, drabinki i liderów (need 244).** Duże: sync poprzedniego sezonu pobiera mecze,
    ale ich nie zapisuje (`PreviousSeasonSyncService` liczy z nich tylko wyniki drużyn), więc drabinki z bazy
    nie zbudujesz. Zapis przez zwykły `FixtureSyncWriter` odpaliłby zdarzenia rozliczeń dla starych meczów —
    najpierw projekt. Do tego lista sezonów z etykietą i parametr sezonu (klucz cache katalogu!).
  - [x] ~~Zgłaszanie gracza (potrzeba 136)~~ — **zrobione 2026-10-12**: moduł `moderation`, `POST /api/users/{userId}/report`
    (`{reason}`, 204; siebie 422, nieaktywny 404; powtórka nadpisuje powód), lista `GET /api/admin/reports` dla ADMIN-a,
    RODO (eksport własnych zgłoszeń, kasowanie obu stron przy usunięciu konta). Otwarte dalej: K33, K34 (obsługa i kary).
  - [x] ~~„Zdobyte punkty” na ekranie rangi (potrzeba 245)~~ — **zrobione 2026-10-13**: `RankView.windowPoints`,
    suma punktów z rozliczonych typów meczowych w oknie rangi, liczona przy odczycie z tych samych typów co
    `accuracy`. Opisy `accuracy` w kontrakcie mówią o oknie z konfiguracji, nie o „last 50”.
  - [x] ~~Seria meczów z punktami w sezonie rangi~~ — **zrobione 2026-10-12**: `RankView.longestPointsStreak` (okno
    sezonu rangi po kickoffie, liczone przy odczycie); `ProfileStats.longestPointsStreak` zostaje za cały czas.
  - [x] ~~Wynik typu w historii i filtr trwających~~ — **zrobione 2026-10-12**: wiersze `/api/me/predictions` i
    `/api/users/{userId}/predictions` niosą `bets` (rynki z `outcome` i punktami, jak `/prediction/result`), a cudza
    historia też `viewerBets` (typy pytającego do porównania); `?started=true` w mojej historii odcina mecze przed
    kickoffem (SQL po `kickoff_at`, który podąża za przełożeniem). Imiona piłkarzy jednym zbiorczym `playerNames`.
  - [x] ~~Porównanie typów w grupie po całym sezonie~~ — **zrobione 2026-10-12**: `GET /api/me/compare/{userId}/fixtures?leagueApiId=&season=`
    — wszystkie zakończone mecze rozgrywek i sezonu (od najnowszych, kursor), także bez typów, z `bets` drugiej osoby
    i `viewerBets` pytającego; mecze bierze z `football` (`finishedFixtures`), więc sezon jest tylko taki, jaki zsynchronizowaliśmy,
    póki był bieżący (stare sprzed startu — razem z need 244).
  - [x] ~~Typy członka grupy od rozpoczęcia, po dniach i sezonowe (potrzeby 251–253, K116–K118)~~ — **zrobione 2026-10-16**:
    porównanie sezonu bierze mecze rozpoczęte (`startedFixtures`), `BetResult.points` jest `null` do rozliczenia;
    `GET /api/users/{userId}/fixtures?date=&groupId=` i `/fixtures/days?month=&groupId=` (mecze grupy, które obstawił
    choć jeden z nas, `viewerBets` wypełnione), `GET /api/users/{userId}/season-markets?groupId=` i
    `/api/competitions/{id}/users/{userId}/season-markets?groupId=` (wybór po zamknięciu rynku, tylko sezony bieżące).
  - [#51](https://github.com/fiply-organization/fiply-backend/issues/51) **Polskie nazwy rund (stage `OTHER`, rundy pucharów krajowych).** Tekst to sprawa klienta; serwer nie ma
    lepszego źródła niż słownik aplikacji. Ewentualnie numer rundy — do decyzji.
- [x] ~~H2H z historii dostawcy~~ — **zrobione 2026-10-14** (wariant A; decyzje usera: sparingi pomijamy,
  5 meczów, forma drużyny bez zmian). `HeadToHeadSyncService` + `V14__football_head_to_head.sql`, opis w
  `docs/agent/api-football.md` §10. Dwie zmiany względem planu: para odświeża się **po 7 dniach**, a nie „gdy
  zagrała” (nasze własne mecze pary i tak dochodzą przy odczycie, więc chodzi tylko o mecze spoza bazy), i nie
  zapisujemy nazw ani herbów drużyn, bo przeciwnikiem jest zawsze druga drużyna pary, którą mamy w `teams`.
  Kontrakt `FixtureForm.HeadToHead` bez zmian. Okno poszerzone tego samego dnia z 48 h do 7 dni. Mecz dalej
  niż tydzień od teraz, którego para nie była jeszcze pobierana, pokazuje tylko nasze mecze.

## 3. Świadomie poza MVP — nie zaczynaj bez nowej decyzji

Wycięte 2026-08-29, powody i konsekwencje w **`CLAUDE.md` §11, „Rozstrzygnięte 2026-08-29"**.
**Dwie z czterech wróciły do zakresu 2026-08-30** (decyzja usera) i **obie są zrobione**: własna
punktacja grupy i odznaki — przy czym punktację grupy 2026-09-28 usunięto z powrotem, tym razem
całkowicie (`CLAUDE.md` §5). Poza MVP zostają:

- **Upload awatara** — jest zestaw gotowych; upload wciąga moderację obrazków.
- **Zgłaszanie i wyciszanie graczy** — nie ma czatu ani treści od graczy poza nickiem i awatarem.

Nadal otwarte w `CLAUDE.md` §11, poza zakresem tej listy: shared-prediction per grupa, liga
z zerem zdarzeń w danym dniu.

---

## 4. Historia

Etapy 0–7 zamknięte (decyzje, szlif kontraktu, fundament danych, pionowe ekranu meczu, warstwa
społeczna i leaderboardy, rynki sezonowe, powiadomienia i CRUD grup, profil), po nich pełny przegląd
kodu w dziewięciu warstwach i zakres produktowy z 2026-08-29. Dług przedprodukcyjny z przeglądu kodu
również. Reguły, które z tego zostały, żyją w `CLAUDE.md`, kontrakty ekranów w `BACKEND-NEEDS.md`
aplikacji. Archiwalne `review.md` i `architektura-przeglad.md` usunięto 2026-10-17; są w historii gita.

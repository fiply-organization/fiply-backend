# Do ustawienia — czego kod nie zrobi sam

Stan na 2026-09-29. Lista dla człowieka: konfiguracja, reset bazy, zmiany po stronie aplikacji
i decyzje, na które czeka praca. Po wykonaniu punktu odhacz go albo usuń.

Szczegóły techniczne są w `CLAUDE.md`, lista pracy w `todo.md`. Sprawy sprzed wdrożenia, które nie
wynikają z ostatnich zmian (plan API-Football, SES, kopie zapasowe, monitoring, CI), są w
`prod-readiness.md`, sekcja **O**. Tutaj ich nie powtarzam.

---

## 1. Lokalnie, na komputerze deweloperskim

- [ ] **`docker compose down -v`** przed najbliższym `docker compose up`. Zmieniły się migracje
      `V4` (zniknęło `groups.ruleset_id`, grupa śledzi sezony), `V5` (unikat `season_market_results`,
      `user_predictions.max_points` i `fixture_season_year`), `V6` (przełączniki
      `match_start` i `friends`) i `V7` (ranga napisana od nowa pod sezony rang), a doszła `V9` (znajomi),
      więc Flyway odrzuci starą bazę. Do tego stare typy kartek (`UNDER_3`, `OVER_3`) nie dadzą się odczytać.
      Uwaga: to kasuje lokalne dane, łącznie z kontami testowymi.
- [ ] W `.env` możesz dopisać `PUBLIC_URL=http://localhost:8080`. To wartość domyślna, więc
      bez wpisu też działa. Mail z linkiem do eksportu danych zobaczysz w Mailpicie
      (`http://localhost:8025`).

## 2. Serwer produkcyjny

- [ ] **`PUBLIC_URL=https://<twoja-domena>`** w `.env` serwera. To ta sama domena co
      `SITE_ADDRESS`, z przedrostkiem `https://`. Bez tego profil `prod` **nie wystartuje**
      (`ProductionConfigurationCheck`), bo mail z eksportem danych niósłby martwy link.
- [ ] Plik `.env` na serwer twórz ze wzoru **`.env.production.example`**, nie z `.env.example`.
      Pozostałe wymagane zmienne są we wzorze, a walidator przy starcie wypisze, czego brakuje.
- [ ] Przed deployem: sekcja **O** w `prod-readiness.md`.

## 3. Aplikacja mobilna — do przekazania autorowi aplikacji

Pełny opis w `ODPOWIEDZI-BACKEND.md`, sekcja 0. Ten plik **nie jest w repo**, więc trzeba go
wysłać albo dodać do repozytorium.

- [ ] Wygenerować typy od nowa z `/v3/api-docs`. Zmiany, które łamią dzisiejszą aplikację:
  - `cardsBucket`: wartości `NONE`, `ONE_TO_FOUR`, `FIVE_OR_MORE` zamiast `UNDER_3` i `OVER_3`;
    etykiety „Brak kartek”, „1–4 kartki”, „5 i więcej”.
  - `SeasonMarketView.result` zamieniło się w listę **`results`**, bo rynek może mieć kilku
    zwycięzców (każdy spadkowicz, remis liderów).
  - Eksport danych: **`POST /api/me/account/export`** (202, link przychodzi mailem).
    `GET /api/me/account/export` zniknął.
  - `SeasonMarketView.status` ma nową wartość **`UPCOMING`** (rynki finału LM/LE/LK przed końcem baraży):
    karta zablokowana, bez pickera.
  - `/api/groups/{id}/scoring-rules` zniknęło w całości. Zasady punktacji tylko z
    `GET /api/scoring-rules`. Z wyniku typu zniknęło `pointsPerGroup`.
  - `DELETE /api/groups/{id}` zniknął: grupy nie da się rozwiązać. Ostatni członek wychodzi zwykłym
    „Opuść grupę” i grupa znika. `DELETE /api/me/account` odpowiada 409 `GROUPS_TO_HAND_OVER` z listą
    `groups`, dopóki gracz prowadzi grupę z innymi osobami.
- [ ] Lista meczów rozgrywek, liczniki i kalendarz przyjmują parametr **`zone`** (strefa IANA z
      telefonu, np. `Europe/London`). Aplikacja powinna go wysyłać zawsze; bez niego dzień liczy
      się po polsku. Nie łamie to dzisiejszej aplikacji.
- [ ] Picker zawodników na rynku sezonowym powinien wysyłać **`market`**
      (`GET /api/competitions/{id}/players?market=MOST_CLEAN_SHEETS_GK`). Wtedy na rynkach czystych kont
      dostaje wyłącznie bramkarzy albo obrońców. Bez parametru działa jak dotąd.
- [ ] Nowe, do podpięcia zamiast mocków: **`GET /api/users/{userId}/predictions`** (rozliczone typy
      członka wspólnej grupy, luka 36), **`GET /api/users/{userId}/stats`** i **`/stats/competitions`**
      (profil innego gracza, luka 52), pole **`points`** w wierszu rozgrywek (luka 51) i
      **`CompetitionInfo.progress`** na karcie „Rozgrywki” w grupie (luka 32), a także
      **`GroupDetail.membersRemovable`** i **`leaguesInPlay`** do wyłączenia usuwania członków i rozgrywek
      w trakcie sezonu (luka 55).
- [ ] **Znajomi:** podpiąć `/api/me/friends` (wiersz na profilu, lista, zaproszenia, osobisty link) i zakładkę
      „Znajomi” na `GET /api/leaderboard?scope=FRIENDS`, która **zmieniła znaczenie**: to znajomi i gracz, nie
      członkowie jego grup. Napisy dla pushy `push.friend.invited.*` i `push.friend.accepted.*` (argument: nick).
      Do potwierdzenia przez autora aplikacji: otwarcie osobistego linku robi znajomych od razu, bez akceptacji.
- [ ] **Ustawienia powiadomień:** `PUT /api/me/notification-settings` wymaga nowych pól **`matchStart`**
      i **`friends`**. Stara aplikacja wysyłająca trzy pola dostanie 400. Napisy dla nowego pusha o starcie
      meczu `push.kickoff.*` (argumenty: gospodarz, gość).
- [ ] **Ranking grupy z sezonów** (K63): arkusz „Widok rankingu grupy” z `GroupDetail.seasons`, filtr
      `leagueApiId` + `season` na `/api/leaderboard?groupId=`, `finished` dla tabeli końcowej,
      `LeaderboardRow.accuracy` w wierszu. `leagueApiIds` w grupie to już tylko rozgrywki aktywne.
- [ ] **Skuteczność zmieniła znaczenie** (K70): `accuracy` to punkty ÷ maksimum możliwe, nie odsetek trafień.
      Kształt się nie zmienia (0..1), ale opisy w aplikacji („X% trafionych”) trzeba dopasować.
- [ ] **Ranga po nowemu** (2026-09-29): `RankView.rating` to pasek 0–100 w dywizji, nie punkty; do rangi
      trzeba **15** rozliczonych typów meczowych (było 10). Nowe pola `sport`, `peakTier`, `season`,
      `nextSeasonStartsOn`, a w historii `seasonKey`. Nowe endpointy do podpięcia zamiast mocków:
      `/api/me/rank/form` (wykres 7 dni), `/api/me/rank/seasons` (poprzednie sezony) i `/api/users/{userId}/rank/**`.
      Szczegóły i odpowiedzi na K43–K46, K23, K77 w `ODPOWIEDZI-BACKEND.md`, sekcja 3.
- [ ] **Odpowiedź na plik kolegi z 2026-09-28** jest w `ODPOWIEDZI-BACKEND.md`, sekcja 5a: `codeExpired`
      i `attemptsLeft` już są w kontrakcie (wystarczy odświeżyć `openapi.json`), a do odliczania doszły
      `RankView.season.endsAt` i `RankView.nextSeasonStartsAt`. Poprosić o aktualny `BACKEND-NEEDS.md` —
      w naszej kopii nie ma K78 i K79.
- [ ] **Zakładka „Ranking”:** tabela graczy według rangi z `GET /api/leaderboard/ladder` (`around=ME`, kursory
      w obie strony, `scope=FRIENDS` dla „Znajomych”) zamiast mocka, a na ekranie rangi **najdłuższa seria**
      z `ProfileStats.longestPointsStreak`. Ostatnim kryterium kolejności jest stały identyfikator gracza,
      nie nazwa — opisane w `ODPOWIEDZI-BACKEND.md`.
- [ ] Napisy dla nowego pusha **`push.settled.postponed.title`** i **`.body`** (mecz przełożony, typy
      unieważnione, obstawisz ponownie po nowym terminie). Bez nich telefon pokaże surowy klucz.
- [ ] „Przerwij” na kroku nazwy ma wołać **`DELETE /api/me/account/sign-up`**. Konto jest wtedy
      kasowane całkowicie, więc tekst „Twoje dane nie zostaną zapisane” staje się prawdą.

## 4. Do sprawdzenia na prawdziwym API

Uzupełnienie listy „Dry-run” z `prod-readiness.md`:

- [ ] **Opisy baraży o utrzymanie w tabeli** (`standings.description`). Rynek spadkowicza zakłada,
      że baraż jest opisany inaczej niż bezpośredni spadek (spadkowcami są wiersze z tym samym
      opisem co ostatnie miejsce). Jeśli dostawca opisuje je tak samo, barażowicz dostanie
      punkty. Sprawdź przy pierwszym sezonie z barażem (np. Bundesliga, 16. miejsce).
- [ ] **Nazwy rund w Lidze Mistrzów** (`fixtures.round`): kod zakłada „League Stage - N”,
      „Knockout Round Play-offs” i „Round of 16”. Od nich zależy, kiedy zamykają się rynki fazy ligowej
      i kiedy otwierają się rynki finału. Sprawdź przy pierwszym sezonie europejskim na prawdziwym API.

## 5. Decyzje, na które czeka praca

Tego nie zbuduję bez odpowiedzi:

Rozstrzygnięte 2026-09-28: K8 (typy przełożonego meczu gracz ustawia od nowa), K65/K72 (ostatni wychodzi
i grupa znika), K74 (przełącznik razem ze swoim pushem), K66 (do znajomych można zaprosić każdego: linkiem,
z grupy albo z rankingu), push o odznace zostaje ze swoim przełącznikiem, push o otwarciu rynku wypada.
Rozstrzygnięte 2026-09-29: model rangi (K43, K44, K45, K46, K23, K77) zaprojektował agent-analityk na polecenie usera i jest wdrożony bez zmian. Liczby siedzą w `app.rank.*` w `application.yaml` (zmienne `RANK_*`), więc da się je stroić bez nowego kodu.
- [ ] **Otwarte po stronie aplikacji:** K15, K17, K18 (liczby przy kandydatach), K29, K30 (limity),
      K33, K34 (zgłoszenia).
- [ ] **Brak źródła danych:** ranking FIFA i UEFA (K19, K52), liczby zawodników turnieju
      z sezonu klubowego (K20). Ręczna tabela czy inne źródło?

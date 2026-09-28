# Do ustawienia — czego kod nie zrobi sam

Stan na 2026-09-28. Lista dla człowieka: konfiguracja, reset bazy, zmiany po stronie aplikacji
i decyzje, na które czeka praca. Po wykonaniu punktu odhacz go albo usuń.

Szczegóły techniczne są w `CLAUDE.md`, lista pracy w `todo.md`. Sprawy sprzed wdrożenia, które nie
wynikają z ostatnich zmian (plan API-Football, SES, kopie zapasowe, monitoring, CI), są w
`prod-readiness.md`, sekcja **O**. Tutaj ich nie powtarzam.

---

## 1. Lokalnie, na komputerze deweloperskim

- [ ] **`docker compose down -v`** przed najbliższym `docker compose up`. Zmieniły się migracje
      `V4` (zniknęło `groups.ruleset_id`) i `V5` (unikat `season_market_results`), więc Flyway
      odrzuci starą bazę. Do tego stare typy kartek (`UNDER_3`, `OVER_3`) nie dadzą się odczytać.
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
- [ ] **`git push`** — commity z 2026-09-28 są na razie tylko lokalnie, na `master`.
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

- [ ] **K8, mecz przełożony = `VOID`.** Co z typami, gdy mecz dostanie nową datę pod tym samym
      id: skasować unieważnione typy i otworzyć typowanie od nowa (propozycja z odpowiedzi),
      czy zostawić `VOID` na zawsze?
- [ ] **K65/K72, grup nie da się rozwiązać.** Czy ostatni członek może wyjść, a grupa znika
      razem z nim (propozycja)? Od tego zależy też usuwanie konta.
- [ ] **K43/K77, K44/K45, ranga ze skuteczności.** Progi rang i dywizji, wartość paska po spadku,
      zachowanie w czasie mundialu.
- [ ] **K74, przełączniki pushy.** Cztery z sześciu rodzajów (start meczu, kartka, dodanie do
      grupy, znajomi) jeszcze nie istnieją. Czy budować przełączniki od razu, czy razem z pushami?
- [ ] **K66, znajomi.** Relacja z zaproszeniem i akceptacją jest zdecydowana, ale nie wiadomo, **kogo
      można zaprosić** (decyzja aplikacji 82): tylko kogoś ze wspólnej grupy, każdego z rankingu globalnego,
      czy przez osobisty link?
- [ ] **Otwarte po stronie aplikacji:** K15, K17, K18 (liczby przy kandydatach), K29, K30 (limity),
      K33, K34 (zgłoszenia), push o odznace.
- [ ] **Brak źródła danych:** ranking FIFA i UEFA (K19, K52), liczby zawodników turnieju
      z sezonu klubowego (K20). Ręczna tabela czy inne źródło?

# Decyzje — otwarte i rozstrzygnięte (§11)

Wydzielone z `CLAUDE.md` 2026-10-11 bez zmian treści. Numery paragrafów (§) zostały, więc odwołania między plikami dalej działają — mapa w `CLAUDE.md`.

## 11. OTWARTE DECYZJE (dopytaj usera przed implementacją)

- **Shared-prediction**: przyjęto, że typ jest jeden i wspólny dla wszystkich grup.
  Jeśli user chce typy niezależne per grupa — wraca `groupId` na `UserPrediction`
  i temat farmingu do osobnego rozwiązania.
- **Liga z 0 zdarzeń w danym dniu** — wyszarzyć czy ukryć? Backend już nie zwraca takiej rozgrywki
  (`/api/competitions/counts`, decyzja 2026-07-28), więc zostaje wyłącznie wybór graficzny.

Pytanie „**rynek rozstrzygnięty** — pokazywać punkty i faktycznego zwycięzcę jak przy meczach?"
**zamknął kod**: `SeasonMarketView` niesie `status = RESOLVED`, `result`, `outcome` i `points`.

### Rozstrzygnięte: osiągnięcia z poziomami (2027-01-01, ustalone z Patrykiem)

Zastępują 12 dawnych osiągnięć z 2026-08-30 (niżej), których aplikacja nigdy nie pokazywała. Bez punktów i bez pusha.

- Na start pięć: `SCORERS`, `EXACT_SCORES`, `ASSISTS`, `CARDS`, `MATCHES`. Następne dochodzą jako nowy `AchievementKey`;
  „Stały bywalec” razem z serią tygodni, bo liczą to samo.
- Progi są w `app.achievements.thresholds` (`ACHIEVEMENT_<KLUCZ>_THRESHOLDS`), wyliczone z danych produkcji dla kogoś,
  kto typuje ok. 5 meczów tygodniowo: poziom 3 po ok. 10 miesiącach, poziom 7 po ponad 5 latach.
- Trafione „brak strzelca” i „brak asystenta” się nie liczą, tylko trafiony zawodnik. Liczą się wszystkie rozliczone
  typy meczowe od początku; VOID i rynki sezonowe nie.
- Poziomu nie odbiera ani korekta wyniku, ani podniesienie progu. Zaległe poziomy nadaje pierwszy odczyt, także
  cudzego profilu, więc te GET-y zapisują i nie trzeba było niczego przeliczać przy wdrożeniu.
- Cudzy profil (`/api/users/{id}/achievements` i `/badges`) widzi każdy zalogowany, jak rangę: tylko zdobyte, bez licznika.
  Odczyt cudzych odznak niczego nie nadaje, bo nadanie odznaki wysyła push.

### Rozstrzygnięte: odznaka miesiąca (2026-12-31, prośba Patryka)

Jedno wyzwanie na miesiąc, wspólne dla wszystkich, osobne od `/api/me/achievements`. Bez punktów.

- Wyzwania są w `app.badges.challenges` (`application.yaml`); cele zmieniają `BADGE_2027_01_TARGET` i `BADGE_2027_02_TARGET`.
  Celu nie zmieniamy w trakcie miesiąca. Nowy rodzaj to wartość `BadgeChallengeType` z własnym licznikiem.
- **Luty 2027: `SCORERS_HIT`, cel 5** (2027-01-01, ustalone z Patrykiem na danych z grudnia). Liczy się tylko trafiony
  zawodnik; trafione „brak strzelca” daje punkty jak dotąd, ale nie posuwa odznaki.
- Miesiąc wyznacza `kickoff_at` w `app.display-zone`, więc odznaka może wpaść już po jego końcu.
- Przyszłego miesiąca `GET /api/me/badges` nie zwraca; bez wyzwania `current` to `null`.
- Odznakę nadaje listener rozliczenia, a gdy ktoś doszedł do celu przed wdrożeniem, pierwszy odczyt (`mine()`),
  dlatego ten GET zapisuje. Zdobytej nie odbiera korekta wyniku, a pasek zostaje pełny.
- **Push o zdobyciu** (prośba Patryka, zmienia decyzję aplikacji 71 tylko dla odznaki miesiąca): raz, gdy powstaje
  wiersz w `player_badges`, więc odznaki sprzed wdrożenia go nie dostają. Tekst idzie kluczami
  `push_v2_announcement_*`, bo build 1.0.1 już je ma; stąd `pushTexts >= 4`. Przełącznik `badges`.
- **Testowy push:** `POST /api/admin/users/{userId}/test-pushes/badges`, z odznaką bieżącego miesiąca; niczego nie nadaje.

### Rozstrzygnięte: Fiply Elite jako pula z dziennym top 100 (2026-12-18, K172, decyzja usera i Patryka) — nie podważaj

Zastępuje „`MASTER` to sufit z paskiem najwyżej 100” z 2026-09-29 (niżej). Model jak Master/Challenger w LoL-u.

- **Pula.** Kto zapełni pasek Diamentu V, nie awansuje od razu: wchodzi do puli (`player_rank_seasons.elite_points`,
  V64; `null` = poza pulą). Pasek stoi na 100, a te same kroki co dotąd idą na **wynik Elite bez limitu**, od 0.
  Krok w puli liczy się z oczekiwaną formą `MASTER` (`w_25`), także przed wejściem do Elite, żeby cała pula
  ścigała się po tych samych zasadach. Wejście do puli daje tarczę 8 typów.
- **Codziennie o 10:00 czasu Warszawy** (`app.rank.elite-cron`, job `ranks.elite-cut`) najlepsze `elite-size` (100)
  osób z puli jednego sportu to `MASTER`, reszta puli to Diament V. Kolejność: wynik (zaokrąglony w dół), skuteczność,
  `user_id`. W przerwie między aktami cięcia nie ma. Każde przejście przez granicę to wiersz `rank_elite_cuts`
  (decyzja + chwila), a przeliczenie od zera odtwarza go w kolejności z typami (`RankEngine.EliteCut`), więc stan
  dalej jest wynikiem replayu. Cięcie, które trafia gracza poza pulą (np. po korekcie typu), jest ignorowane.
- **Wypadnięcie z setki** (ktoś przegonił) = `DEMOTED` + push `rank_down`, ale wynik zostaje i gracz zostaje w puli;
  wraca, gdy przy następnym cięciu znowu jest w setce. Wejście = `PROMOTED` + `rank_up` („Diament V” → „Fiply Elite”).
  Wejście do Elite też daje tarczę 8 typów.
- **Wynik poniżej 0** (słabe typy) wyrzuca z puli od razu, nie czekając na 10:00: Diament V z paskiem 75, a z Elite
  dodatkowo `DEMOTED`. Tarcza trzyma wynik na 0.
- **Akty:** pula i wynik **nie przechodzą** z aktu I do aktu II. Nowy akt zaczyna się bez puli, a ranga spada
  o dwa szczeble jak każda inna (z `MASTER` do Diamentu IV), więc każdy akt to nowy wyścig o top 100.
- **Kontrakt:** `RankView` dostał `position` (miejsce w swojej dywizji wśród wszystkich graczy sportu, jak `placeInTier`;
  w `MASTER` miejsce w Elite), `eliteScore` (w puli i w `MASTER`), `aboveScore` (`MASTER`: wynik osoby o miejsce wyżej,
  `null` dla 1.), `leadOverSecond` (1. miejsce: przewaga nad 2.) i `eliteCutScore` (Diament V w puli: wynik ostatniego
  w pełnej Elite, `null`, gdy jest wolne miejsce). Wiersz drabinki dostał `eliteScore`. W drabince i w `position`
  wynik Elite porządkuje `MASTER` i Diament V z pełnym paskiem. `legend-bar-cap` usunięty.

### Rozstrzygnięte: sezon rang w dwóch aktach (2026-12-10, decyzja usera i Patryka) — nie podważaj

Zastępuje „jesień/wiosna z lipcową przerwą” z 2026-09-29 (niżej) od roku 2027; jesień 2026 kończy się po staremu 31.12.

- **Sezon = rok kalendarzowy w dwóch aktach.** Akt I: 1.01–13.06. Akt II: od dnia pierwszego meczu nowego sezonu
  Ekstraklasy (`seasons.start_date` ligi 106 z API-Football, rok sezonu = rok aktu) do 20.12; gdy terminarza
  jeszcze nie ma albo data wypada w akcie I — zapasowo 17.07. Między aktami i przed nowym sezonem jest przerwa
  (ok. 5 tygodni latem, ok. 10 dni w grudniu). Daty i liga są w `app.rank.season.*` (`RANK_ACT_*`), więc zmienia
  się je bez wdrożenia; data startu aktu II w przerwie może raz drgnąć, gdy pojawi się terminarz (akceptowane).
- **Akty to dotychczasowe wiersze sezonów:** akt I = klucz `RRRR-SPRING`, akt II = `RRRR-AUTUMN`, bez migracji.
  `RankSeasonView` dostał `act` (1/2) obok `year`; `kind` zostaje tylko dla starszych buildów (SPRING ↔ akt I).
  Jesień 2026 idzie do aplikacji jako akt II roku 2026. Nazwę („Sezon 2027 · Akt I”) składa aplikacja.
  `nextSeasonStartsOn/At` to start następnego **aktu**.
- **Resety:** akt II zaczyna się miękkim resetem (2 szczeble niżej od rangi z końca aktu I, od pierwszego typu,
  pasek 50, dno Brąz 1, `carry-over-divisions` = 2). Zanim w akcie II rozliczy się pierwszy typ, gracz z rangą
  z aktu I ma UNRANKED z `progress` 0/**1**, nie 0/15 (`RankPlacement`; także dni formy i jego wiersz w tabeli rangi),
  żeby karta nie wyglądała jak twardy reset; `firstRankThreshold` zostaje 15. **Nowy sezon (akt I) to twardy reset** — wszyscy od zera,
  ranga po 15 typach, najwyżej Złoto 5 (zamyka K43). Także 1.01.2027 po jesieni 2026.
- **Wydłużanie wiosny pod mundial usunięte** (`extending-league-ids`) — przerwa w środku sezonu i tak wypada latem.
- **Typy z przerwy** liczą się w punktach i rankingach grup, nie w randze (bez zmian).
- **Odznaka sezonu** to ranga końcowa aktu z `/api/me/rank/seasons` (i `/api/users/{id}/rank/seasons`), trzymana
  przy rangach, nie w osiągnięciach. Podsumowanie aktu/sezonu na start bez miejsca w tabeli.
- **Jesień 2026 to sezon testowy.** Backend zwraca ją w `/seasons` jak każdy inny sezon, a chowa ją aplikacja
  (klucz `2026-AUTUMN`; decyzja usera). Zdarzeń i pushy rang dla niej nie ma: działają od sezonu 2027.

### Rozstrzygnięte: zdarzenia i pushe rang (2026-12-10, decyzja usera i Patryka) — nie podważaj

- **Przełącznik `ranks` („Rangi i sezony”)** w `notification_settings` (V53, domyślnie włączony, w `PUT` opcjonalny
  jak `groupInvites`), kategoria `PushCategory.RANKS`. `ranks` zależy od `notifications`.
- **Zdarzenia (`rank_events`, V54)** od sezonu 2027: `FIRST_RANK` (ranga po 15 typach; nie przy przeniesieniu
  rangi do aktu II), `PROMOTED`/`DEMOTED` (tylko zmiana **koloru**, nie szczebla), `ACT_ENDED`, `SEASON_ENDED`.
  `GET /api/me/rank/events` daje niewidziane (najstarsze pierwsze), `POST /api/me/rank/events/seen {upTo}` je
  odhacza. Działa niezależnie od pushy (modal w aplikacji).
- **Zdarzenia z przeliczenia porównujemy po kolorach, nie po szczegółach** (`RankMilestones`): przeliczenie od
  zera zostawia zdarzenia, których rodzaj i kolory się nie zmieniły (dopisuje tylko nowy szczebel i czas), a
  usuwa te, które korekta wyniku cofnęła. Nowe zdarzenie starsze niż doba zapisuje się jako już widziane i bez
  pusha (np. po ponownym przeliczeniu całego sezonu). Z jednego przeliczenia idzie najwyżej jeden push (ostatnie
  zdarzenie), po commicie.
- **Ogłoszenia aktów** robi codzienny job (`RankAnnouncementJob`, 10:00, `RANK_ANNOUNCEMENTS_CRON`); każde
  ogłoszenie raz na akt dzięki `rank_announcements` (`INSERT … ON CONFLICT DO NOTHING`), z kilkudniowym
  nadrabianiem, gdy job nie ruszył. Start aktu dostają gracze, którzy mieli rozliczony typ w ostatnich 30 dniach
  poprzedniego aktu (`RANK_ACT_START_AUDIENCE_DAYS`; 1.01.2027 to grudzień 2026); przypomnienie
  (`RANK_ACT_REMINDER_DAYS` = 3 dni przed końcem) i koniec dostają gracze z typem w tym akcie.
- **Teksty składa aplikacja** (pushTexts v2, `push_v2_rank_*`, `push_v2_act_*`, `push_v2_season_ended`,
  tabela w `docs/agent/bezpieczenstwo.md`). Ranga w argumencie to gotowa polska nazwa, dokładnie taka jak w aplikacji („Srebro III”, „Fiply Elite”,
  „Bez rangi”; dywizje cyframi rzymskimi od 2026-12-16, prośba Patryka przed buildem 1.0.1), akt to „I”/„II”, data „dd.MM”. Przy wersji EN wracamy do tematu.
- **Pushe rang tylko na `pushTexts >= 3`.** Teksty są natywnie w buildzie; obecne buildy (iOS 4, Android 9) pokazałyby
  surowy klucz, więc nie dostają nic (ani starych kluczy). Nowy build wysyła `pushTexts: 3`. Modal (`/rank/events`) działa wszędzie.
- **Testowe pushe rang** (2026-12-16): `POST /api/admin/users/{userId}/test-pushes/ranks` wysyła graczowi po jednym
  pushu każdego rodzaju (pierwsza ranga, awans, spadek, start, przypomnienie, koniec aktu, koniec sezonu) ze zmyślonymi
  rangami; niczego nie zapisuje w rangach, więc pushe nie mają `eventId`. Ślad zostaje w dzienniku admina.

### Rozstrzygnięte: blokowanie (2026-12-06, wymóg Apple 1.2, decyzja usera) — nie podważaj

- **Osobny moduł `blocks`** (`shared`, `users`; od `users` tylko `isActive`, nick i awatar do listy). Tabela
  `player_blocks` (V52): jeden wiersz na parę blokujący–zablokowany, `UNIQUE (blocker_id, blocked_id)`, `CHECK`
  przeciw blokowaniu siebie, indeks na `blocked_id`, bez FK. Zapis `INSERT … ON CONFLICT DO NOTHING`.
  `friends` i `groups` pytają przez własne `BlockListPort` (adaptery na `BlocksApi`: `blockedEitherWay`,
  `hasBlocked`) — kierunek jest potrzebny, bo obie strony dostają inną odpowiedź.
- **API (zalogowany):** `GET /api/me/blocks` → `[{ userId, login?, avatar?, blockedAt }]`, najnowsze pierwsze,
  tylko blokady ustawione przez wołającego. `PUT /api/me/blocks/{userId}` → 204, idempotentne: powtórka zostawia
  pierwsze `blockedAt`, ale zdarzenie publikuje ponownie (listenery są idempotentne, a powtórka dosprząta, gdyby
  coś się prześlizgnęło). Siebie → 422, nieznany albo usunięty → 404, **limit 500 blokad** → 409
  `reason: BLOCK_LIMIT_REACHED`, `limit: 500` (powtórka istniejącej blokady limitu nie liczy). Nick niewymagany.
  `DELETE /api/me/blocks/{userId}` → 204, idempotentne; odblokowanie **nie przywraca** znajomości.
- **Blokada działa w obie strony.** Zaproszenie do znajomych (`befriend`, `by-login`, link: odczyt właściciela
  i otwarcie) oraz zaproszenie do grupy (`POST /api/groups/{id}/invitations`) i `group-invite-options`:
  blokujący dostaje 409 `reason: PLAYER_BLOCKED`, zablokowany dostaje 404 **nieodróżnialne** od „nie ma takiego
  gracza / nicku / linku”. Sprawdzenie stoi zaraz po sprawdzeniu istnienia drugiej osoby, więc kolejność
  pozostałych błędów jest taka sama jak przy nieznanym id i blokady nie zdradza.
- **Sprzątanie zdarzeniem `PlayerBlockedEvent(blockerId, blockedId, at)`** (w `shared`): `friends` kasuje
  znajomość i oczekujące zaproszenie pary, `groups` kasuje zaproszenia do grup wysłane między nimi w obie strony
  (`MemberInvitationRepository.deleteBetween`). Zaproszenia od osób trzecich zostają.
- **Bez zmian:** `joinByCode`, wspólna grupa, ranking, typy, profil, tabela rang, `FriendshipState`
  (`GET /api/me/friends/{userId}` dalej mówi NONE). Zablokowany nie dostaje pusha ani żadnej informacji.
- **RODO:** sekcja eksportu `blocks` (tylko blokady ustawione przez gracza: `blockedUserId`, `blockedAt`),
  `UserDeletedEvent` kasuje wiersze z obu stron. `PlayerActivity` celowo nie ma — blokada nie jest śladem gry,
  który miałby wstrzymać sprzątanie porzuconej rejestracji.

### Rozstrzygnięte 2026-11-13 (skład meczowy zamiast kadry, push o składach) — nie podważaj

- **Po ogłoszeniu składu kandydatami na strzelca i asystenta drużyny jest wyłącznie jej skład meczowy** (wyjściowa
  jedenastka i ławka, decyzja usera). Wcześniej `fixtureSquads` czytało tylko kadrę z `/players/squads`, a ta
  u reprezentacji bywa starym powołaniem: Niemcy 2026-11-13 mieli w bazie 23 graczy, z czego w meczowej
  dwudziestce trójce było 10, a w jedenastce brakowało 6 (m.in. Wirtza), więc nie dało się ich zatypować.
  Gracz spoza składu i tak nie zagra. Drużyna bez składu dalej pokazuje kadrę. Walidacja zapisu typu
  (`squadPlayerApiIds`) czyta tę samą listę. Tabeli `squad_members` składem nie nadpisujemy, bo kadra jest per
  drużyna, a skład per mecz.
- **Typ na gracza, którego nie ma w składzie, zostaje** i da się go odesłać bez zmian razem z resztą typów
  (walidacja sprawdza tylko zmienione wybory). Zmiana na gracza spoza listy dalej daje 400.
- **Zawodnika znanego tylko ze składu zapisujemy w `players`** (`LineupSyncWriter`, drużyna ze składu, pozycja
  z `G/D/M/F`), żeby jego nazwisko czytało się w typach i wynikach. Do `squad_members` nie trafia.
- **Push C o składach:** gdy mecz `UPCOMING` dostaje pierwszy skład z graczami, `football` publikuje
  `FixtureLineupsAnnouncedEvent`, a `predictions` (`LineupNotifier`) wysyła push wszystkim, którzy obstawili ten mecz,
  o ile typy są jeszcze otwarte. Idzie **tylko na urządzenia z `pushTexts >= 2`** (prośba aplikacji 2026-11-14:
  stare buildy nie mają tekstów i pokazałyby surowy klucz), teksty `push_v2_lineups_title` / `_body` (drużyny w tytule
  i w treści); kluczy `push_lineups_*` nie ma,
  `data.type = LINEUPS_ANNOUNCED` z `fixtureId`. Kategoria `MATCH_LINEUPS`, własny przełącznik `matchLineups`
  (kolumna `match_lineups`, V50), w `PUT` opcjonalny jak `groupInvites`.

### Rozstrzygnięte 2026-11-12 (zaproszenie konkretnego gracza do grupy, K162, potrzeba 192) — nie podważaj

- **Zaprasza każdy członek grupy, nie tylko właściciel** (decyzja Patryka). `POST /api/groups/{groupId}/invitations`
  z `{ userId }`, odpowiedź 204. Zaproszony dostaje push B i przyjmuje albo odrzuca je sam
  (`GET /api/me/groups/invitations`, `POST` / `DELETE /api/me/groups/invitations/{groupId}`). Kod grupy dalej
  działa obok, bez zmian.
- **Jedno zaproszenie na parę (grupa, gracz), bez względu na to, kto je wysłał** (`group_invitations`, V48,
  unikalne `(group_id, invitee_id)`). Drugi członek dostaje 409 `ALREADY_INVITED`. Wejście do grupy inną drogą
  (kod, admin) kasuje zaproszenie, zniknięcie grupy też (`ON DELETE CASCADE`). Wyjście, usunięcie przez właściciela
  i przez admina kasują też zaproszenia, które ten członek **wysłał** do tej grupy (audyt 2026-12, N3), bo inaczej
  wyrzucony wracał przez nie z drugiego konta, a właściciel nie mógł ich cofnąć.
- **Czekające zaproszenie nie trzyma miejsca.** Limit 10 graczy sprawdzamy przy zaproszeniu i jeszcze raz przy
  przyjęciu. Pełna grupa przy przyjęciu daje 409 `GROUP_FULL`, a zaproszenie zostaje, więc da się je przyjąć,
  gdy ktoś wyjdzie. Limit 20 grup zaproszonego: przy zaproszeniu `INVITEE_GROUP_LIMIT_REACHED` (inny powód niż
  `GROUP_LIMIT_REACHED` pytającego, bo aplikacja pokazuje inny tekst), przy przyjęciu zwykłe `GROUP_LIMIT_REACHED`.
- **Odmowy:** 404 brak grupy pytającego albo gracza (konto usunięte i nazwa niewybrana też, jak u znajomych);
  409 `NICKNAME_REQUIRED`, `ALREADY_MEMBER`, `ALREADY_INVITED`, `GROUP_FULL`, `INVITEE_GROUP_LIMIT_REACHED`.
- **Limit dzienny: 20 zaproszeń do grup na dobę UTC na gracza** (`GroupInviteBudget`, Redis
  `groups:invites:{id}:{data}`, fail-open), tak samo jak u znajomych (D-18). 429 `GROUP_INVITE_LIMIT_REACHED`
  z `limit`, `retryAfterSeconds` i `Retry-After`. Odmowa z innego powodu limitu nie zużywa.
- **„Cofnij” usuwa wyłącznie zaproszenie wysłane przez pytającego** (`DELETE /api/groups/{groupId}/invitations/{userId}`),
  jednym warunkowym `DELETE`. Gdy nie ma czego cofnąć, odpowiada 204. Gdy gracz zdążył przyjąć, odpowiada
  409 `ALREADY_MEMBER` (jak `ALREADY_FRIENDS` w K130).
- **Odczyt dla arkusza profilu:** `GET /api/users/{userId}/group-invite-options` zwraca wszystkie grupy pytającego
  (po nazwie) z `memberCount`, `memberLimit`, `full` i `state` (`MEMBER` / `INVITED` / `INVITABLE`). Filtrowanie
  zostaje po stronie aplikacji.
- **Przyjęcie zaproszenia ogłasza się właścicielowi jak dołączenie kodem** (push A, przełącznik `groups`).
  Odrzucenie jest ciche.
- **Push B ma własny przełącznik `groupInvites`** (decyzja aplikacji 131, kolumna `group_invites`, V49). W `PUT
  /api/me/notification-settings` jest **opcjonalny**: brak pola zostawia obecną wartość. To wyjątek od zasady
  „wszystkie pola wymagane”, bo wymagane pole wywróciłoby zapis ustawień w wydanej aplikacji, która go jeszcze
  nie zna.

### Rozstrzygnięte 2026-11-11 (bogatsze pushe, kontrakt uzgodniony z Patrykiem) — nie podważaj

- **Klucz pushy wybieramy per urządzenie, nie per gracz ani po wersji aplikacji.** `PUT /api/me/devices`
  przyjmuje opcjonalne `pushTexts` (liczba). Build z nowymi tekstami wysyła `2` i dostaje klucze `push_v2_*`
  z argumentami tytułu. Brak pola albo `1` oznacza stare klucze. Wartość nadpisuje się przy każdej
  rejestracji. Liczba zamiast numeru wersji, bo nie trzeba jej parsować i nie wiąże się z numeracją wydań.
  Stare klucze zostają, nie podmieniamy ich treści. Szczegóły i lista kluczy: `docs/agent/bezpieczenstwo.md` §7c.

### Rozstrzygnięte 2026-11-11 (decyzje usera po audycie 2026-11, trzecia tura) — nie podważaj

- **D-3: mecz przełożony już po starcie zostaje, jak jest.** Wstrzymane typy są kasowane, a typowanie otwiera
  się od nowa (decyzja 9 aplikacji), choć rozkład typów był już widoczny. Przypadek rzadki, mecz zaczyna się od 0:0.
- **D-18: gracz jest członkiem najwyżej 20 grup** (`GroupLimits.JOINED_GROUPS`; dołączenie kodem albo założenie
  21. grupy to 409 `GROUP_LIMIT_REACHED`, `GroupLimitsView.joinedGroupLimit`). Admin dodaje z pominięciem limitu,
  tak jak przy `GROUP_FULL`. **Gracz wysyła najwyżej 20 zaproszeń do znajomych na dobę UTC**
  (`FriendInviteBudget`, licznik w Redisie, bo wycofane zaproszenie znika z bazy i licznik z bazy dałoby się
  obejść; 429 `FRIEND_INVITE_LIMIT_REACHED` z `Retry-After` do północy UTC; przy awarii Redisa przepuszcza).
  Przyjęcie zaproszenia się nie liczy.
- **D-22: limit zapytań liczy klienta IPv6 po sieci /64** (`docs/agent/bezpieczenstwo.md`).
- **D-20: #42 zawężony do C6, a C6 zrobione tego samego dnia** (odczyty bez zewnętrznej transakcji, raport
  obciążeniowy). Reszta wpisu była już zrobiona.
- **D-14: nieaktualne.** 2026-11-11 na produkcji było 0 zakończonych meczów z golami i bez zdarzeń.

### Rozstrzygnięte 2026-11-11 (decyzje usera po audycie 2026-11, druga tura) — nie podważaj

Wdrożone w paczce 5:
- **D-19: `idx_rank_days_latest` usunięty** (V43). Żadne zapytanie z niego nie korzystało.
- **D-21: na profilu `prod` FCM jest wymagany.** `ProductionConfigurationCheck` nie wpuści startu bez
  `FCM_CREDENTIALS_PATH` ani `FCM_CREDENTIALS_B64`.
- **D-16: ponowne dodanie rozgrywek, których sezon grupa już skończyła, to 409 `SEASON_FINISHED`**, a nie ciche 204.
  Dotyczy też `PUT /api/admin/groups/{id}`.
- **D-25: konto recenzenckie (`AUTH_REVIEW_EMAIL`) nigdy nie jest adminem.** Nadanie roli daje 409
  `REVIEW_ACCOUNT`, a `AdminRoleFilter` nie wpuszcza go do `/api/admin/**`, nawet z rolą wpisaną w bazie.
- **D-26: gracz zgłasza najwyżej 10 innych graczy na dobę.** Ponad limit jest 429 `REPORT_LIMIT_REACHED`
  z `Retry-After`. Kolejny powód zgłoszenia tego samego gracza do limitu się nie liczy.
- **D-11: zdarzenia zakończonego meczu bierzemy z odpowiedzi `ids=`** (polling, backfill wyników). Osobne
  `/fixtures/events` idzie tylko przy braku bloku albo pustej liście przy wyniku innym niż 0:0. Okno synchronizacji
  (listy po lidze i dacie, bez `events`) dalej woła `/fixtures/events`.
- **D-8: lista meczów jednej ligi na dzień może się spóźniać o TTL listy dnia** (`app.cache.fixture-list-ttl`,
  15 s). Jest wycinana z listy całego dnia, która ma cache.

Wdrożone w paczce 6:
- **D-4: rozkład typów zostaje globalny.** `groupId` na `/distribution` jest oznaczony jako przestarzały
  i ignorowany. Zliczenia typów meczu (`FixturePickTallies`) mają cache `predictions-pick-tallies`
  (`app.cache.pick-tally-ttl`, 60 s). Po starcie meczu typów zmienić się nie da, więc zliczenia się nie starzeją.
- **D-9: `players.team_id` nie jest czytany.** `playerRefs(leagueApiId, …)` bierze klub (strój, numer) z wierszy
  `player_statistics` bieżącego sezonu tych rozgrywek, jak picker. Kolumna zostaje, usunięcie później osobno.
- **D-2: typ sezonowy bez zwycięzcy idzie na VOID** 30 dni po dniu ostatniego meczu zakończonego sezonu
  (`docs/agent/scoring.md`).

Sprawdzone, bez zmian w kodzie:
- **D-13: odłożone.** 2026-11-11 na produkcji było 0 meczów `UPCOMING`/`LIVE` ponad dobę po starcie.
  Wracamy, gdy to zapytanie coś pokaże.
- **D-27: SES jest poza sandboksem** (50 000 maili na dobę, 14 na sekundę). Kolejka maili (4 wątki, połączenie SMTP
  na mail) tego limitu nie dotyka, więc osobna kolejka na kody logowania (B5) nie jest pilna.

- **D-28: przegląd `pg_stat_user_indexes` na produkcji (2026-11-11).** 25 indeksów z `idx_scan = 0`. Usunięte tylko
  `idx_player_statistics_season_goals` (V44, dubluje prefiks `season_id` indeksów asystentów i czystych kont)
  i `idx_user_identities_email` (V45, żadne zapytanie nie filtruje po `email`). Klucze główne i unikalne zostają,
  bo pilnują danych. Indeksy na małych tabelach (`idx_users_demo`, `idx_groups_created_by`, `ix_player_reports_open`,
  `idx_player_rank_seasons_standing`) też zostają: zero użyć wynika z tego, że Postgres czyta małą tabelę w całości.
  Pod każdym z nich jest zapytanie w kodzie.

- **D-1: korekta wyniku dalej wysyła push, ale z osobną treścią.** Zrobione razem z bogatszymi pushami
  (niżej): urządzenie z `pushTexts: 2` dostaje `push_v2_corrected_*`, starsze buildy dostają ten sam push co
  przy pierwszym rozliczeniu.

### Rozstrzygnięte 2026-11-10 (decyzje usera po audycie 2026-11) — nie podważaj

- **D-24: kod z maila działa raz.** Dwa równoległe „zweryfikuj” z poprawnym kodem to jeden sukces i jedno 401
  (`docs/agent/bezpieczenstwo.md`, limit prób).
- **D-6: sezon jest zakończony dla rynków sezonowych dopiero bez otwartych meczów.** `end_date` od dostawcy
  nie wystarcza: mecz `UPCOMING`, `LIVE` albo `PST` (te same statusy co `SeasonProgress.STILL_TO_PLAY`)
  trzyma rozliczenie. Rozliczenie rynków rusza o 05:30, po nocnych syncach statystyk (04:30–04:50).
- **D-17: grupa nie może zostać bez właściciela.** Każda zmiana członkostwa bierze `PESSIMISTIC_WRITE` na
  wierszu grupy (`GroupRepository.lockById`, przy usunięciu konta `lockGroupsOfMember` w kolejności id).
- **D-12: podwójnego pusha o golu/starcie nie akceptujemy.** Okno meczów nie nadpisuje meczu, który obsługuje
  polling na żywo (`LIVE` albo `UPCOMING` po godzinie startu, w oknie `live-poll-window`).
- **D-7: gdy Redis nie odpowiada, katalog czyta z Postgresa.** `CacheConfig` ma `LoggingCacheErrorHandler`:
  błąd cache'a to WARN i chybienie, nie 500.

### Rozstrzygnięte 2026-11-09 (decyzja usera: punkty grupy od dodania sezonu) — nie podważaj

- **Ranking grupy liczy sezon od chwili, w której grupa zaczęła go śledzić** (`group_leagues.counted_from`, V42),
  a nie od startu sezonu. Zastępuje decyzję 77 aplikacji („od startu sezonu”) i resztkę zapisu z 2026-09-24
  niżej. Powód: nowa grupa startowała z przewagą starszych graczy (74:0 w dniu założenia).
  - **Data jest per sezon, nie per grupa.** Rozgrywki dodane później liczą się od dodania, a istniejące wiersze
    dostały w migracji `groups.created_at`. Dołączenie członka niczego nie przesuwa: kto wejdzie tydzień później,
    ma punkty od tej samej daty co reszta, więc „od dnia dołączenia” dalej nie istnieje.
  - **Mecz liczy się, gdy `kickoff_at >= counted_from`.** Typ sezonowy liczy się, gdy jego rynek był jeszcze
    otwarty w tej chwili (termin z `SeasonMarketAvailability.deadlineFor` później niż `counted_from`, a brak
    terminu traktujemy jak otwarty). Wtedy każdy członek mógł postawić ten sam typ.
  - Odcięcie liczy `PlayerTallyApiImpl` w jednym zapytaniu (sezony jako `VALUES`). `GroupRanking` rozróżnia
    ten sam sezon w dwóch grupach po `CountedSeason`. `GroupDetail.seasons[].countedFrom` pokazuje datę
    aplikacji. Profil i ranga liczą dalej wszystko.

### Rozstrzygnięte 2026-11-05 (decyzja usera: role w panelu) — nie podważaj

- **Rolę ADMIN nadaje i odbiera admin w panelu**, zmieniając wcześniejsze „wyłącznie ręcznie w bazie”. Każda zmiana
  wymaga 6-cyfrowego kodu z maila **nadającego** (cel `ADMIN_ROLE`, migracja V38). Odebranie działa od razu
  (`AdminRoleFilter` sprawdza rolę w bazie dla `/api/admin/**`). Zmieniony dostaje maila (nadano / odebrano).
  Ról jest dalej dwie: `USER` i `ADMIN`; moderatora nie ma.

### Rozstrzygnięte 2026-11-05 (decyzja usera: panel admina) — nie podważaj

- **Panel admina to strona `/admin` w fiply-web**, logowanie kodem z maila; dostęp odcina backend (`/api/admin/**`
  tylko `ROLE_ADMIN`). Panel pokazuje e-maile i szuka po nich, a każde otwarcie konta loguje, kto zajrzał.
- **Blokada konta (`SUSPENDED`) jest do odwołania i widoczna**: gracz zostaje w grupach i rankingach z danymi,
  ale traci wszystkie sesje od razu. Logowanie i refresh dostają 403 `ACCOUNT_SUSPENDED` (`TokenService`), a już
  wydany access token zatrzymuje `SuspendedAccountFilter` po znaczniku `users:suspended:{id}` w Redisie (fail-open,
  bo status w bazie i tak blokuje refresh, więc najgorszy przypadek to 15 min). Powód widzi tylko admin.
- **Usunięcie konta przez admina = samodzielne usunięcie** (`UserDeletedEvent`, RODO), bez maila, z jedną różnicą:
  nie odmawia, gdy gracz prowadzi grupy, tylko oddaje je najdłużej obecnemu członkowi. Admin nie blokuje ani nie
  usuwa siebie ani innego admina (409 `OWN_ACCOUNT` / `ADMIN_ACCOUNT`) — to się robi w bazie.
- **Admin w grupie obchodzi zabezpieczenia właściciela**: limity 10/3, usuwanie członka i odpinanie rozgrywki
  w trakcie sezonu (ranking odpiętej rozgrywki znika). Dodanie gracza działa jak dołączenie kodem (nick wymagany,
  właściciel dostaje push), usunięcie rotuje kod. Usunięcie właściciela oddaje grupę dalej, ostatniego — kasuje ją.
- **Zgłoszenia mają status**: admin zamyka je z notatką, a ponowne zgłoszenie tego samego (ten sam zgłaszający,
  gracz, powód) otwiera je znowu.
- **Nowe zgłoszenie przychodzi mailem** (2026-12-06, K33 częściowo): wiersz nowy albo otwarty na nowo z zamkniętego
  wysyła po commicie mail na `app.moderation.report-alert-email` (`MODERATION_REPORT_ALERT_EMAIL`, domyślnie
  `contact@fiply.app`; puste wyłącza). Powtórka otwartego zgłoszenia nie wysyła nic. W treści tylko powód, id
  zgłoszenia, id zgłoszonego i link do `/admin#reports` — bez nicków i bez zgłaszającego, bo mail ląduje w
  skrzynce poza bazą i jej retencją. Osobnego budżetu nie ma: liczbę zgłoszeń trzyma D-26 (10 graczy na dobę
  na zgłaszającego, razy pięć powodów). Kto obsługuje skrzynkę i kary (K34) — dalej otwarte.

### Rozstrzygnięte 2026-11-05 (decyzja usera, K29) — nie podważaj

- **Limity grupy standardowej: 10 graczy (z właścicielem) i 3 rozgrywki naraz, bez względu na sport.**
  Liczą się tylko aktywne sezony; zakończony zostaje w historii grupy i zwalnia miejsce. Stałe w
  `groups.internal.GroupLimits`, nie w konfiguracji. Odmowa to 409 z `reason` `GROUP_FULL` /
  `COMPETITION_LIMIT_REACHED` i `limit`; `GroupDetail` niesie `memberLimit`/`competitionLimit`, podgląd
  `by-code` flagę `full`.
- **Grupa już ponad limitem zostaje, jak jest** — nikogo nie usuwamy i niczego nie odpinamy, blokujemy tylko
  wzrost: `PUT` przechodzi, gdy lista nie jest dłuższa od limitu **albo** od obecnie aktywnej.
- **Dołączenie blokuje wiersz grupy** (`lockByInviteCode`, `PESSIMISTIC_WRITE`) — bez tego dwóch graczy
  walczących o ostatnie miejsce wchodzi obu (test wyścigu w `GroupLimitsIntegrationTest`).
- **Premium (bez limitów) — na przyszłość, nie zbudowane.** Kontrakt jest gotowy: `null` w limicie znaczy
  „bez limitu”. Otwarty z K30 zostaje los grupy po wygaśnięciu planu (odłożony).
- **Gracz zakłada 1 grupę** (`GroupLimits.CREATED_GROUPS`). Liczy się każda założona, póki istnieje
  (`groups.created_by`, V37) — **także po przekazaniu roli**, inaczej „załóż → przekaż → załóż” obchodzi limit.
  Prowadzenie kilku grup po przejęciu roli zostaje dozwolone; miejsce zwalnia tylko zniknięcie grupy (ostatni
  wychodzi, admin kasuje). Istniejące grupy dostały `created_by` = obecny właściciel; nadmiar zostaje jak jest.
  Odmowa: 409 `GROUP_CREATION_LIMIT_REACHED`. Równoległe tworzenie blokuje `pg_advisory_xact_lock` per gracz.
  Usunięcie konta zeruje `created_by`.
- **10 błędnych kodów z rzędu → 15 min blokady** (join i podgląd `by-code` liczą się razem, per gracz, Redis
  `groups:wrong-invite-codes:{id}`, fail-open). Każdy błędny kod przedłuża blokadę do 15 min od siebie, trafiony
  kod zeruje licznik; w trakcie blokady nawet dobry kod dostaje 429 `TOO_MANY_WRONG_CODES` z `Retry-After`.
  To hamulec, nie zabezpieczenie — kod (8 znaków z 31) i tak jest nie do zgadnięcia.
- **Wartości limitów dla aplikacji: `GET /api/me/groups/limits`** (per gracz, bo płatne limity będą per gracz).
- **Admin nadaje grupie własne limity** (decyzja usera 2026-12-13): `PUT /api/admin/groups/{id}/limits`, kolumny
  `groups.member_limit` / `competition_limit` (V57, `null` = standard z `GroupLimits`). Efektywny limit liczy
  `GroupLimits.membersOf/competitionsOf(group)` i to on jest w `GroupDetail`, zaproszeniach, `by-code` i odmowach 409.
  Obniżenie poniżej stanu działa jak wyżej: nikogo nie usuwa, blokuje wzrost. `/api/me/groups/limits` zostaje
  standardowe (to limity nowej grupy).
- **Narzędzia admina obok limitów (2026-12-13):** `PUT /api/admin/groups/{id}/owner` (przekazanie bez właściciela,
  stary zostaje członkiem), `POST /api/admin/groups/{id}/invite-code` (nowy kod), `PUT /api/admin/users/{id}/login`
  (zmiana nicku: te same reguły i unikalność, **bez** 30-dniowej karencji i bez jej startu; wygenerowany nick nadal
  liczy się jako niewybrany; nie na kontach ADMIN-ów ani własnym).
- **Pełny panel admina (decyzje usera 2026-12-13):**
  - **Korekta wyniku meczu** = nadpisanie + ponowne rozliczenie: `PUT/DELETE /api/admin/fixtures/{id}/result`
    (V61). Nadpisanie wpada w `fulltime_*` (źródło rozliczenia) i w `goals_*`, gdy mecz skończył się w 90 min;
    wartości od dostawcy trzymamy w `reported_*`, sync dalej je aktualizuje, ale nadpisania nie rusza. Zmiana
    podpisu wyniku publikuje `FixtureResultCorrectedEvent`, więc `scoring` liczy jak przy korekcie z API.
    Tylko mecz `FINISHED` po pierwszym rozliczeniu (inaczej 409). Strzelcy, asysty i kartki zostają z API.
  - **Kary (K34)**: ostrzeżenie (`POST /api/admin/users/{id}/warnings`, gracz: `GET /api/me/warnings` +
    potwierdzenie) i blokada czasowa (`until` w `PUT …/suspension`). Push ani mail o ostrzeżeniu nie idzie.
  - **Zmiana e-maila gracza** (`PUT /api/admin/users/{id}/email`) potwierdzana kodem z `POST
    /api/admin/role-changes/code` (ten sam kod co przy roli), mail na stary i nowy adres, wszystkie sesje
    unieważnione; tylko konta z tożsamością EMAIL (adres Apple/Google należy do dostawcy).
  - **Komunikat push** do wszystkich (`POST /api/admin/announcements`) albo jednej grupy (`POST
    /api/admin/groups/{id}/announcement`): kategoria `ANNOUNCEMENT` bez przełącznika, klucze
    `push_v2_announcement_title/_body` z jednym argumentem, tylko dla `pushTexts >= 4` — **aplikacja musi
    dodać te klucze i wysyłać `pushTexts: 4`**, inaczej push nie dojdzie do nikogo.
  - Wylogowanie wszędzie (`POST …/sign-out`), podgląd typów (`/api/admin/users/{id}/predictions`,
    `…/season-markets`), znajomych i blokad (w obie strony), petycje (lista + CSV z ochroną przed formułami),
    dziennik akcji (`GET /api/admin/audit`, moduł `audit`).

### Rozstrzygnięte 2026-10-19 (decyzja usera) — nie podważaj

- **Łączenie kont przez podpięcie Apple/Google** (`POST /api/me/account/identities`). Ukryty adres Apple
  (`…@privaterelay.appleid.com`) nie pasuje do żadnego konta, więc logowanie Apple zakłada drugie. Zalogowany gracz
  podpina wtedy Apple albo Google do bieżącego konta; dowodem jest sam `id_token`, adres nie musi się zgadzać.
  Gdy ta tożsamość ma już własne konto, **zostaje jedno**: dostaje tożsamości Apple/Google drugiego, a drugie jest
  usuwane jak `DELETE /api/me/account` (z danymi). Które zostaje, rozstrzyga `keep` (`CURRENT`/`OTHER`); bez niego
  serwer zostawia to z aktywnością (`PlayerActivity`: typy albo grupy), a gdy oba ją mają — 409
  `BOTH_ACCOUNTS_IN_USE` i wybiera gracz (przełącznik w aplikacji). **Danych nie scalamy** (typy, punkty, grupy) —
  odrzucone jako dotykające każdego modułu. Tożsamość `EMAIL` nigdy się nie przenosi: jej `subject` jest adresem
  własnego konta (§7a „Tożsamość idzie za adresem”). Gdy zostaje konto inne niż zalogowane, odpowiedź niesie nowe
  tokeny, bo stara sesja należała do usuniętego konta.

### Rozstrzygnięte 2026-10-22 (K135, potrzeba 269 aplikacji) — nie podważaj

- **Awatar to zestaw części rysowany w aplikacji**, nie obraz. Katalog części żyje w aplikacji; serwer
  przechowuje 12 identyfikatorów (`com.fiply.users.Avatar`: `head`, `torso`, `eyes`, `nose`, `mouth`, `brows`,
  `beard`, `hair`, `skin`, `hairColor`, `eyeColor`, `shirt`) w kolumnach `users.avatar_*` i **nie sprawdza ich
  wobec katalogu** — tylko obecność i długość (≤ 32). Nieznany identyfikator aplikacja zamienia na domyślny w jego
  polu, więc zmiana katalogu nie wymaga migracji. Brak awatara to `null` (wszystkie kolumny puste), nie pusty obiekt.
- `PUT /api/me/account/avatar` przyjmuje sam obiekt, wolno go wołać przy wygenerowanym nicku (to ustawienie
  własnego konta, nie stawia gracza przed innymi — `NICKNAME_REQUIRED` tu nie działa). Każdy wiersz, który niósł
  `avatar`/`avatarUrl` (adres), niesie teraz ten obiekt pod nazwą `avatar`; `UserRef.avatar` i `PlayerProfile.avatar`
  w portach czterech modułów są typu `Avatar` (zależność od `users` dalej wyłącznie prezentacyjna).
- `GET /api/avatars` i `AvatarCatalog` zniknęły (aplikacja nigdy ich nie użyła: „Zmień awatar” było nieaktywne).
  Kolumna `users.avatar_url` zostaje do następnego wydania (zgodność wstecz przy blue/green), potem osobna migracja.
- **Profil z linku**: `GET /api/users/{userId}` w `users` (nick i awatar, 404 dla usuniętego jak `/rank`), a nie pole
  w `/api/users/{userId}/rank` — `ranks` nie zależy od `users` i nie powinno.
- **Poprawki nazwy w onboardingu nie uruchamiają 30 dni**: zmiana nicku nie ustawia `login_changed_at`, dopóki konto
  nie ma awatara **i** ma mniej niż `app.account.onboarding-window` (24 h). Awatar kończy onboarding; okno czasowe
  zamyka furtkę kontom sprzed awatarów, które inaczej zmieniałyby nick bez limitu.

### Rozstrzygnięte 2026-10-15 (decyzja usera) — nie podważaj

- **Bez zdjęć prawdziwych ludzi w aplikacji.** Zdjęcia zawodników i trenerów są u dostawcy cudzą własnością
  (fotograf albo agencja), a wizerunek piłkarza w grze z reklamami wymaga zgody (art. 81 pr. aut.); sklepy
  (Apple 5.2.1, Google Play) odrzucają za to aplikacje. Zamiast zdjęcia aplikacja rysuje **koszulkę z numerem
  w barwach z meczu** (`TeamLineup.kit`, `shirtNumber`).
- **Link zostaje w bazie, nie wychodzi z API.** `players.photo` i `fixture_lineups.coach_photo` dalej się
  zapisują (przychodzą w tych samych odpowiedziach, zero zapytań), bo trzymanie adresu nie jest
  rozpowszechnianiem. Wszystkie pola zdjęć osób (`photo` w składach, kandydatach, liderach, `PickedPlayer`,
  `imageUrl` kandydata-zawodnika) są `null`, dopóki `app.football.person-photos` = `false` (domyślnie).
  Pola zostają w kontrakcie, żeby po licencji wróciły bez zmiany aplikacji.
- **Herby i logo lig zostają** — użycie informacyjne (herb przy nazwie drużyny), ryzyko niskie.

### Rozstrzygnięte 2026-08-22 — nie podważaj

- **Zakres „Grupy"**: CRUD grup **wszedł i jest kompletny** — tworzenie, edycja, wejście po kodzie,
  przekazanie własności, usunięcie członka, wyjście i rotacja kodu. Pytanie zamknięte
  przez kod, nie przez decyzję. Rozwiązania grupy **już nie ma** (2026-09-28, niżej).
- **Model rang** — drabinka z tego dnia zostaje (`UNRANKED`, Brąz/Srebro/Złoto/Platyna/Diament po
  5 dywizji, `MASTER` — **27 progów**), a z reszty zostały dwie rzeczy: rangę napędza **okno ostatnich
  50 rozliczonych typów**, więc **można spaść**, i **historia zapisuje wyłącznie zmiany progu**.
  Rating jako suma punktów z okna i progi z krzywej **zniknęły** — model z paskiem jest w
  „Rozstrzygnięte 2026-09-29” niżej.

### Rozstrzygnięte 2026-08-29 (decyzja usera) — nie podważaj

Siedemnaście pytań odpowiedzianych jednym przebiegiem. **Cztery rzeczy wypadły z MVP** i to nie jest
odłożenie „na potem bez terminu", tylko świadome cięcie zakresu:

- **Odznaki i osiągnięcia (`O-3`) wypadają.** Były wielkości osobnego etapu (`D-7`: **własny moduł**
  karmiony zdarzeniami), a nic od nich nie zależy. Razem z nimi odpada `Achievement.rewardPoints`
  — bez listy osiągnięć nie ma czego nagradzać, a waluty w projekcie nie ma.
- **Różne rulesety per grupa nie wchodzą.** Cofnięte 2026-08-30, a 2026-09-28 (decyzja usera)
  usunięte na dobre — punktacja jest jedna dla wszystkich i zmienia ją tylko migracja (§5).
- **Awatar to nie upload** (od 2026-10-22 zestaw części rysowany w aplikacji, wyżej) — upload wciągałby
  moderację obrazków, której nie ma nigdzie indziej.
- **Zgłaszanie i wyciszanie graczy wypada.** Nie ma czatu ani żadnej treści od innych graczy poza
  nickiem i awatarem, więc nie ma czego moderować ani kto by to robił.

Reguły, które z pozostałych odpowiedzi zostają:

- ~~**Eksport RODO to synchroniczny JSON**~~ — **nieaktualne od 2026-09-24/28**: eksport idzie mailem
  jako link (§7f). Dawny zapis: z chronionego endpointu — bez pliku na dysku, bez linku
  z terminem ważności. Dane jednego gracza to kilkadziesiąt kilobajtów. Z makiety **znika obietnica
  „wiadomości"**, bo wiadomości w produkcie nie istnieją.
- **Zaproszenie do grupy to krótki kod z rotacją**, nie UUID grupy. To jednocześnie jedyna
  odpowiedź na „wyrzucony wraca tym samym linkiem": usunięcie członka może unieważnić kod. Listy
  wykluczonych **nie budujemy**.
- **Przejęcie urządzenia zostaje** — `PUT /api/me/devices` dalej przepina token na wołającego, bo
  po tym, jak token przestał wychodzić query stringiem, atak wymaga wycieku, którego nie ma gdzie
  podejrzeć, a wspólny telefon jest realny. Przepięcie **zostawia log**.
- **Rozgrywka grupowa dostaje węższy zestaw rynków.** Jeśli tabela ma etykiety grup, oferujemy
  tylko 4 rynki zawodnicze. „Spadkowicz" w fazie grupowej nic nie znaczy. ⚠️ Część o pucharze
  (**„tak samo jak puchar bez tabeli"**) **jest nieaktualna** — patrz „Rozstrzygnięte 2026-09-03".
- **Filtr `RESOLVED` pokazuje wyłącznie moje typy**, symetrycznie do `PLACED`. To zakładka „Typy";
  filtr z cudzymi meczami czyta się jak błąd.
- **Porównanie graczy na sumie punktów tylko wśród współczłonków moich grup** — ta sama reguła
  widoczności, która obowiązuje na poziomie meczu.
- **Zasady punktacji oddaje `GET /api/scoring-rules`** czytane z rulesetu, nie tekst w aplikacji —
  zostaje prawdziwe, gdy punktacja się zmieni.
- **Język to kolumna w `users`**, używana **wyłącznie do maili z kodem logowania**. To jedyny tekst,
  jaki serwer wysyła do człowieka; bez niej zawsze poszedłby po angielsku.
- **„Zgłoś błąd" to link**, nie endpoint — endpoint znaczy tabelę, spam i kogoś, kto to czyta.
- **Chaos w mocku za flagą `MOCK_CHAOS`, domyślnie wyłączony.** Demo zostaje spokojne, a ścieżki
  VOID (§5) i strażnik „gol tylko gdy suma wzrosła" (§7c) dają się włączyć jednym przełącznikiem.
- **`CurrentUserPort` zostaje kopiowany w każdym module** (`O-9`). To nie zaniedbanie: §2a.3 mówi,
  że port definiuje **moduł wołający**, właśnie po to, żeby dało się go wydzielić bez ruszania
  cudzego kodu. Sześć kopii sześciolinijkowego interfejsu to cena tej własności, a `shared` ma być
  bez logiki (§2). **Nie konsoliduj go.**

### Rozstrzygnięte 2026-08-30 (decyzja usera) — nie podważaj

Dwie pozycje wycięte 2026-08-29 **wracają do zakresu**: własna punktacja grupy i odznaki.
Pozostałe dwie (upload awatara, zgłaszanie graczy) zostają poza MVP.

⚠️ **Własna punktacja grupy została usunięta 2026-09-28** (decyzja usera, §5) — endpointy
`/api/groups/{id}/scoring-rules`, `groups.ruleset_id` i punkty per grupa zniknęły całkowicie.
Zostaje z tego akapitu tylko to, że `/api/scoring-rules` jest publiczne i nie zależy od tego, kto pyta.

**Odznaki nic nie dają i to jest ich definicja.** `Achievement.rewardPoints` z pierwotnego modelu
nie wraca — waluty w projekcie nie ma, a odznaka przyznająca punkty przestałaby być wyróżnieniem
i stałaby się drugą, równoległą punktacją do zbalansowania. Odznaka jest **progiem na jednym
liczniku** (od 2027-01-01 `AchievementKey`, na górze pliku),
dzięki czemu postęp zawsze da się policzyć i pokazać paskiem, a lista nie potrzebuje żadnej logiki
poza porównaniem.

Cztery rzeczy, które o nim trzeba wiedzieć:

- **Karmi go jedno zdarzenie.** `UserPointsRecalculatedEvent` leci po każdym rozliczeniu, więc moduł
  budzi się dokładnie wtedy, gdy liczniki mogły się zmienić — i **dociąga bieżący stan portem**,
  zamiast wierzyć treści zdarzenia. Stąd bierze się odporność na duplikat i zmienioną kolejność.
- **Odznak związanych z grupami i rangą świadomie nie ma.** Nie istnieje zdarzenie „dołączyłem do
  grupy" ani „awansowałem", więc taka odznaka odpalałaby się dopiero przy najbliższym rozliczeniu —
  wyglądałaby na zepsutą. Wejdą wtedy, gdy wejdą zdarzenia; nie wcześniej.
- **Zapis to `INSERT … ON CONFLICT DO NOTHING`**, nie „sprawdź i wstaw". Listener jest `@Async`,
  więc dwie dostawy tego samego zdarzenia potrafią się minąć między odczytem a zapisem; jedna
  instrukcja zamyka to bez łapania wyjątku (ta sama zasada co w §13 o wartowniku kolejności).
- **Zdobytej odznaki nie odbieramy.** `unlocked_at` zostaje, nawet gdy licznik później spadnie —
  inaczej korekta VAR potrafiłaby zabrać komuś odznakę sprzed roku.

~~**Push przy zdobyciu odznaki**~~ — **usunięty 2026-10-05** (decyzja aplikacji 71): odznaki się nadaje,
ale nie ogłasza, a moduł nie zależy już od `notifications`.

### Rozstrzygnięte 2026-09-03 (decyzja usera) — nie podważaj

**Puchar wyłania zwycięzcę finałem, nie tabelą; spadkowicza nie dostaje, bo nikogo nie degraduje.**
Aplikacja **nie może** mapować drugiego miejsca na `WORST_RELEGATED`: w pucharze ten rynek nie
przychodzi, a gdyby przyszedł, rozstrzygnąłby się jako ostatnia drużyna tabeli.
⚠️ Liczba rynków w tym akapicie (5) **jest nieaktualna** i sam rynek drugiego miejsca też —
patrz „Rozstrzygnięte 2026-09-05" niżej.

Trzy rzeczy trzymają to razem:

- **Zwycięzca finału to flaga dostawcy (`fixtures.winner_side`), nie bramki.** Finał częściej niż
  jakikolwiek inny mecz kończy się remisem i karnymi, a `goals`/`fulltime` pokazują wtedy 1:1.
  Finałem jest mecz, którego runda zawiera słowo **`Final`** — dokładnie to słowo, więc `Semi-finals`
  i `Quarter-finals` (u dostawcy zawsze w liczbie mnogiej) nie łapią się przypadkiem. Gdy finał jest,
  ale nie mówi, kto wygrał, rynek **zostaje nierozstrzygnięty i leci WARN** — nie schodzimy po cichu
  na szczyt tabeli, bo dla Ligi Mistrzów byłby to zwycięzca fazy ligowej, czyli zły zespół.
- **Kształt sezonu liczy RÓŻNE etykiety grup, nie ich brak.** Dostawca podpisuje grupą **każdą**
  tabelę, łącznie ze zwykłą ligą (`"group": "Premier League"` — i tak samo robi nasz mock), więc
  warunek „tabela bez etykiet" nie był spełniony **nigdzie**: `singleTable` było fałszywe dla
  wszystkiego, a `COMPETITION_WINNER` i `WORST_RELEGATED` nie trafiały do żadnej rozgrywki.
  Testy tego nie widziały, bo seed zerował `group_label` SQL-em zamiast przejść ścieżką syncu
  (`StandingShapeIntegrationTest` pilnuje dziś jednego i drugiego).
- **Przed pierwszą kolejką tabeli NIE MA**, a to jest dokładnie okno, w którym typuje się rynki
  sezonowe (deadline = pierwszy gwizdek). Dlatego dopóki nie ma wierszy, kształt bierzemy z typu
  rozgrywki u dostawcy (`leagues.type`), a `standings` tylko go koryguje, gdy już są.
  Rozgrywki z `knockout-league-ids` (LM/LE/LK) spadkowicza nie dostają w ogóle, także przed tabelą
  (2026-09-29) — inaczej rynek znikał z pierwszą tabelą fazy ligowej i typ zostawał nierozliczony.

**Rozkład typów sezonowych wchodzi do `R2`, nie do osobnego endpointu**, i jest `null` dopóki rynek
jest `OPEN` — przed deadlinem pasek popularności to pomoc w kopiowaniu cudzego typu (ta sama reguła
co przy meczach, §11 „cudze typy po locku"). `myPick`/`result` niosą też `imageUrl`, bo picker jest
ucięty do 50 wierszy i typ sprzed miesiąca nie ma jak się w nim odnaleźć.

### Rozstrzygnięte 2026-09-05 (decyzja usera) — nie podważaj

⚠️ **Akapit niżej o ofercie „liga 7" i o drugim miejscu w lidze jest NIEAKTUALNY** — zawężone
2026-09-06 (decyzja usera), patrz niżej. `RUNNER_UP` zostaje, ale wyłącznie tam, gdzie decyduje finał.

**Drugie miejsce wchodzi jako `RUNNER_UP` — siódmy rynek sezonowy.** To cofa cięcie z 2026-09-03,
i cofa je czysto, bo rynek nazywa się **drugim miejscem, nie przegranym finalistą**. Poprzedni
zarzut brzmiał „nie ma jak się rozstrzygać poza finałem" i właśnie dlatego upada: `RUNNER_UP`
rozstrzyga się **wszędzie tam, gdzie rozstrzyga się zwycięzca** — w pucharze to przegrany finalista
(`Fixture.loserTeamApiId()`, ta sama flaga dostawcy co przy zwycięzcy, więc karne liczą się
poprawnie), w lidze drugi wiersz tabeli. Oferta: **liga 7, puchar 6, faza grupowa 4** — rynek idzie
dokładnie tam, gdzie `COMPETITION_WINNER`, bo drugie miejsce w grupie nie jest drugim miejscem
w niczym.

**Rozkład typów zawsze pokazuje zwycięzcę i mój własny typ**, nawet gdy wypadły z pierwszej trójki.
Bez tego karta po rozstrzygnięciu potrafiła nie pokazać, kto wygrał (jeśli mało kto go obstawił),
a stopka tej samej karty pokazywała typ gracza, którego pasek nad nią przemilczał — dwa miejsca
na jednym ekranie przeczyły sobie. Zwycięzca bez ani jednego typu wchodzi z `count = 0`: **zero to
zmierzona wartość, nie powód, żeby pominąć wiersz** (ta sama zasada co przy `clean_sheets`, §6).
Stąd `winner` i `me` na `SeasonMarketOption` — pozycję na liście wybiera klient, my mówimy fakty.
Lista to trójka plus mój typ plus **każdy** zwycięzca spoza trójki (od 2026-09-28 może ich być kilku,
§5), a `totalCount` dalej pozwala policzyć „Inne".

*(Nieaktualne od 2026-10-14: ranking meczu `/api/fixtures/{id}/ranking` usunięty razem z `livePoints`.)*
**Punkty w trakcie meczu liczy serwer (`MatchRankingRow.livePoints`) — ale tylko z zakładu na wynik.**
Klient nie ma ich składać z `ScoringRulesView`, bo regulamin miałby wtedy dwie implementacje i
rozjechałby się przy pierwszej zmianie stawek. Ograniczenie jest z danych, nie z lenistwa:
`fixture_events` w trakcie meczu są **niepełne** (od 2026-10-13 spływają na żywo z live-polla dla karty
„Przebieg meczu”, a pełną listę nadpisujemy przy `FINISHED`, `docs/agent/api-football.md`). Strzelec,
asysta i kartki dają więc zero — i to zero jest **uczciwe**, bo „pudło"
i „jeszcze nie wiadomo" i tak punktują tak samo. Czego **nie wolno** zrobić: policzyć kartek
z niepełnych `fixture_events`, bo `CardsBucket.fromTotalCards(0)` to `NONE` i każdy, kto obstawił brak
kartek, dostałby punkt w 5. minucie, a stracił go po gwizdku.
`points` zostaje liczbą po rozliczeniu i **nie zmienia znaczenia**; `livePoints` jest `null`, gdy
mecz jest rozliczony, więc zawsze dokładnie jedna z nich jest prawdziwa.

**Regułę dokładnego wyniku trzyma `predictions.ExactScoreRule` i woła ją także `scoring`.**
Kierunek zależności na to pozwala (`scoring` → `predictions`), więc nie ma dwóch kopii tego samego
zdania o `EXACT_HIT`/`WINNER_HIT`. **Nie kopiuj jej z powrotem do `scoring`** i nie przenoś do
`shared` — tam nie ma logiki domenowej (§2).

**Licznik prób kodu jest w Redisie, osobny od tego w bazie, i istnieje dla KAŻDEGO adresu.**
`email_login_codes.attempts` dalej **egzekwuje** limit (§7a, `REQUIRES_NEW`); redisowy tylko
**raportuje** `attemptsLeft` w `ProblemDetail`. Dlaczego osobny: gdyby liczba szła z wiersza kodu,
adres, dla którego kodu świadomie nie wysłaliśmy (zajęty adres przy zmianie e-maila) nie miałby
czego pokazać — a sama obecność pola zdradzałaby, że adres jest wolny. Redisowy licznik odlicza
tak samo w obu przypadkach. Dlatego też reguła „zajęty adres nie dostaje kodu" **przeniosła się
do `EmailCodeService`**: musi stać w tym samym miejscu co odświeżenie licznika, inaczej wcześniejszy
`return` w `AccountUpdateService` znów rozjechałby oba przypadki.

⚠️ **`Retry-After` przy 429 idzie NAGŁÓWKIEM, nie polem w ciele.** `ProblemDetail.setProperty`
spłaszcza się do JSON-a tylko wtedy, gdy mapper ma miksin Springa; `AuthRateLimitFilter` serializuje
własnym `ObjectMapper`em **poza** łańcuchem `@RestControllerAdvice`, więc pole albo znikało, albo
lądowało zagnieżdżone pod `properties`. Rozszerzenia `ProblemDetail` dokładaj wyłącznie tam, gdzie
odpowiedź idzie przez konwerter Springa (`AuthExceptionHandler`, `GlobalExceptionHandler`).

**`CompetitionInfo.hasTable`/`hasKnockout` liczą się z danych, nie z `leagues.type`.** Dostawca
nazywa Ligę Mistrzów `Cup`, więc typ nie mówi nic o tym, czy jest tabela albo drabinka.
`hasTable` = są wiersze `standings`, `hasKnockout` = istnieje mecz z rundą pucharową
(`%final%`/`%knockout%`/`%round of%`). Przed losowaniem drabinki `hasKnockout` jest `false` i to
jest poprawna odpowiedź — rund uczymy się z meczów.

**Ruchu w rankingach nie liczymy od 2026-10-29** (prośba Patryka: aplikacja przestała pokazywać strzałki
i kreskę). `LeaderboardRow.previousRank` i `RankLadderRow.previousPosition` **zostają w kontrakcie, zawsze
`null`** (`deprecated` w OpenAPI), żeby nie zmieniać typów po stronie aplikacji. Zniknęły: cron
`app.leaderboard.snapshot-cron` z `MovementSnapshot` (klucz `leaderboard:global:previous:at`),
`PreviousPositions` (hashe `ranks:previous:*`), zapytania „wczorajszej pozycji” po `rank_days`
i `PlayerTallyApi.inSeasonsSettledBefore`. Sam `rank_days` zostaje — karmi wykres formy.
Gdyby ruch wracał: wcześniej grupa liczyła pozycję z punktów rozliczonych przed chwilą dziennej migawki
(04:00), a tabela rangi z ostatniego dnia `rank_days` sprzed dziś (historia w gicie).

**Login jest nazwą wyświetlaną, nie uchwytem.** Wzorzec `[a-zA-Z0-9_]{3,20}` odrzucał „Paweł",
„Michał" i „Anna-Maria" na pierwszym ekranie po rejestracji, czyli przy wpisaniu własnego imienia.
Dopuszczamy litery **dowolnego alfabetu**, cyfry, spację, myślnik, kropkę i podkreślenie, 3–20
znaków, bez spacji na brzegach. Osobnego `displayName` **nie ma i nie potrzeba**: nick nie jest
identyfikatorem nigdzie — zaproszenia idą kodem (2026-08-02), a wyszukiwanie graczy po nicku nie
istnieje. Rozróżnialność błędów była już w kodzie i zostaje: **400** to złe znaki (z listą `errors`
w `ProblemDetail`), **409** to nick zajęty.
**Zajętość nicku nie zależy od wielkości liter** (decyzja produktowa z 2026-09-24): `Paweł` i `PAWEŁ`
to ten sam nick, bo w rankingu wyglądałyby jak podszywanie się. Unikat w bazie to indeks na
`lower(login)`, a `existsByLogin` porównuje `lower` po obu stronach. Zapis, który zmienia **tylko
wielkość liter własnego** nicku, przechodzi — inaczej gracz zderzałby się sam ze sobą.
**Nick zmienia się najwyżej raz na 30 dni** (`app.account.login-change-interval`, decyzja produktowa
2026-09-24). Pierwszy własny nick, który zastępuje wygenerowany, **zegara nie uruchamia** — inaczej
gracz po onboardingu nie mógłby poprawić literówki przez miesiąc (u nich to jeszcze otwarte pytanie K39;
odwrócenie to jedna linia w `User.changeLogin`). Odmowa to 409 z `reason: LOGIN_CHANGE_TOO_SOON`
i `changeableFrom`, a `AccountView.loginChangeableFrom` mówi to z góry, żeby przycisk był wyłączony.
⚠️ Nick **generowany** przy zakładaniu konta musi przechodzić przez ten sam wzorzec — patrz
2026-09-06 niżej.

### Rozstrzygnięte 2026-09-06 (decyzja usera) — nie podważaj

**`RUNNER_UP` znika ze zwykłej ligi.** Rynek pyta o **przegranego finalistę**, a liga finału nie gra —
„wicemistrz" to tylko drugi wiersz tabeli i jako pytanie brzmi jak nagroda pocieszenia. Oferowany
jest wyłącznie tam, gdzie `decidedByFinal`: w pucharze i w LM/LE/LK. Oferta po zmianie: **liga 6,
puchar 6, faza grupowa 4, rozgrywka z fazą ligową 8.**
⚠️ To zamyka też pułapkę w rozliczaniu: `seasonRunnerUp` schodził przy braku finału na `table.get(1)`,
czyli **drugi wiersz fazy ligowej Ligi Mistrzów** — zły zespół, dokładnie ten sam błąd, przed którym
broni akapit z 2026-09-03 przy zwycięzcy. Dziś rozgrywka rozstrzygana finałem **nie ma fallbacku na
tabelę** dla żadnego z tych dwóch rynków: brak finału to `null` i WARN, nie zmyślony wynik.

**Puchar europejski gra dwie rozgrywki w jednym sezonie i dostaje dwa komplety rynków.**
`LEAGUE_PHASE_WINNER` i `LEAGUE_PHASE_LAST` (pierwszy i ostatni wiersz tabeli fazy ligowej) wchodzą
obok istniejących. Oferowane są dokładnie tam, gdzie sezon ma **tabelę i finał naraz**
(`SeasonInfo.leaguePhase()`), czyli w LM/LE/LK — w lidze krajowej byłyby duplikatem
`COMPETITION_WINNER`, w pucharze bez tabeli nie miałyby się z czego rozstrzygnąć. Rozliczają się
pierwszym i ostatnim wierszem tabeli, więc nie potrzebują ani jednej nowej danej.

**Deadline zszedł z rozgrywki na pojedynczy rynek** i to jest cała treść zmiany, nie kosmetyka
kontraktu. Do tej pory wszystko zamykało się startem sezonu, więc w sierpniu pytaliśmy o finalistę
Ligi Mistrzów, zanim ktokolwiek wiedział, kto wyjdzie z fazy ligowej, a przez kolejne pół roku nie
mieliśmy o co zapytać w rozgrywce, która właśnie trwała. Wiersz rozgrywki niesie **najbliższy otwarty**
termin, a `null` terminu znaczy **otwarty**, nie zamknięty.
⚠️ **W rozgrywce z fazą ligową (LM/LE/LK) terminy liczą się od rund, nie od startu sezonu** (decyzja
aplikacji 87, K51/K58/K76, wdrożone 2026-09-28). Sezon u dostawcy zaczyna się eliminacjami w lipcu, więc
dawne „startem sezonu" zamykało rynki, zanim ktokolwiek wiedział, kto zagra w fazie ligowej:
- rynki fazy ligowej i zawodnicze zamykają się **pierwszym gwizdkiem rundy „League Stage”**
  (`SeasonInfo.leaguePhaseStartsAt`, `null` do losowania fazy ligowej);
- dwa rynki finału są **`UPCOMING`**, dopóki nie skończą się baraże fazy pucharowej (`playOffsOver`),
  potem `OPEN` do **pierwszego gwizdka 1/8** (`bracketStartsAt`). Rynek `UPCOMING` nie przyjmuje typu
  (409) i nie wlicza się do `betsTotal`, więc licznik czyta „x/6" do baraży i „x/8" po nich;
- baraż fazy pucharowej odróżniamy od barażu eliminacji **tylko datą**: oba dostawca nazywa „Play-offs”,
  więc liczy się wyłącznie baraż **po** pierwszym meczu fazy ligowej (`LeaguePhaseSchedule`).
Poza fazą ligową wszystko zostaje po staremu: rynki zamykają się startem sezonu.
**Baraż fazy pucharowej dostawca nazywa „Round of 32”** (sprawdzone na prod 2026-10-23, LM/LE/LKE 25/26;
dokumentacja obiecywała „Knockout Round Play-offs”). Ta sama nazwa w mundialu 2026 to prawdziwa 1/16,
więc kod rundy zależy od kontekstu: `KnockoutRound.of(round, afterLeaguePhase)` zamienia `ROUND_OF_32`
na `PLAY_OFF`, gdy sezon ma rundy „League Stage”. Wykrywamy to **z danych sezonu**, nie z listy
`knockout-league-api-ids`, i tak samo robią drabinka, `SeasonProgress.stage`, `LeaguePhaseSchedule`
oraz etap drużyny z poprzedniego sezonu (`SeasonTeamResults`; stare wiersze poprawia `V26`). Do
2026-10-23 `playOffsOver` nie widział więc baraży wcale i rynki finału czekały na pierwszy mecz 1/8. Pusha
o otwarciu rynku (decyzja aplikacji 74) **nie ma i nie będzie** — decyzja usera 2026-09-28.
**Start sezonu to pierwszy gwizdek, nie północ** (poprawione 2026-09-24): termin to najwcześniejszy mecz
sezonu, **o ile wypada w dniu startu z `/leagues`**; w przeciwnym razie północ tego dnia. Warunek dnia
jest celowy: mecz z innego dnia znaczy, że sync zaczął się w trakcie sezonu albo pierwszego meczu jeszcze
nie mamy, i wtedy „najstarszy znany mecz" otworzyłby rynki sezonu, który już trwa.

**Przełącznik admina odblokowuje typy sezonowe po terminie** (decyzja usera 2026-11-28): `PUT /api/admin/season-markets/unlock`
(panel admina, karta „Typy i rozliczenia”). Włączony otwiera każdy rynek **bieżącego** sezonu, który zamknął termin:
status `OPEN`, `deadline` `null` (więc `deadlineUnknown`), cudze wybory i rozkład znowu ukryte. Nie rusza rynków
rozstrzygniętych (wynik albo VOID), `UPCOMING` ani sezonu po ostatnim meczu: zapis i widok sprawdzają
`FootballApi.seasonPlayedOut` (są mecze, żaden nie czeka na rozegranie, a rozgrywki z finałem mają rozegrany finał),
czyli od ostatniego gwizdka, a nie dopiero dzień po `end_date` jak rozliczenie (audyt 2026-12, N2: między finałem
a północą dało się wpisać znanego zwycięzcę). Wyłączenie zamyka rynki, typy zostają. Stan w jednowierszowej
tabeli `season_market_unlock` (V51), nie w konfiguracji — obie instancje blue/green muszą go widzieć tak samo.
Rynku rozstrzygniętego **de facto** w trakcie sezonu (np. faza ligowa LM po ostatniej kolejce) przełącznik nie
rozpozna — kiedy go wyłączyć, decyduje admin.
**Odblokowanie ma datę końca** (decyzja usera 2026-12-12): `closesAt` w PUT (kolumna `closes_at`, V56). Otwarty
ręcznie rynek wysyła ją jako `deadline`, więc front ma do czego odliczać. Po tej dacie rynki są `CLOSED` bez
wyłączania przełącznika, a zapis je odrzuca. `closesAt: null` zostawia stare zachowanie (`deadline` `null` do
wyłączenia). V56 ustawiła 2027-01-01 00:00 czasu warszawskiego. PUT bez `closesAt` ją czyści.

**`betsTotal` liczy każdy rynek, który się otworzył — otwarty, zamknięty i rozstrzygnięty** (decyzja
aplikacji 87, przyjęta 2026-10-05; zastępuje „tylko to, co gracz może jeszcze zrobić”). Rynek zamknięty bez
typu zostaje w liczniku, bo wiersz ma czytać „0/6 — Brak typów, czas minął”; poza licznikiem jest wyłącznie
rynek `UPCOMING`, do otwarcia. Wiersz niesie też `deadlineUnknown` (otwarte, ale bez znanego terminu — K83)
oraz `resolved`, `hits` i `points` po rozliczeniu.

**`decidedByFinal` bierze się z konfiguracji, bo dostawca tego nie mówi.**
`app.football.knockout-league-ids` (domyślnie `2,3,848`) plus typ `Cup` od dostawcy. To jedyny
sposób, żeby w sierpniu odróżnić Ligę Mistrzów od Ekstraklasy: `hasKnockout` jest wtedy jeszcze
`false` (rund uczymy się z meczów). Bez tego front nie umie napisać
treści pytania o drugie miejsce — raz to wicemistrz, raz przegrany finalista.
**Zmieniając listę, pamiętaj, że steruje ona trzema rzeczami naraz**: ofertą rynków fazy ligowej,
terminem rynków pucharowych i pasmami tabeli.

**`nationalTeamTournament` też bierze się z konfiguracji** (prośba Patryka 2026-11-10, wcześniej aplikacja
rozpoznawała turniej po czterocyfrowej etykiecie): `app.football.national-team-tournament-ids` (domyślnie
`1,4,9` — MŚ, Euro, Copa América). Liga Narodów **nie** jest turniejem: gra przez dwa lata jak sezon klubowy.

**Sezon zaczynający się od lipca ma dwie liczby w etykiecie, nawet gdy dostawca kończy go w tym samym roku.**
API-Football ustawia koniec sezonu na ostatni zaplanowany mecz, więc przed losowaniem fazy pucharowej Liga
Konferencji (start 07-07, koniec 12-17) i Liga Narodów (09-24 → 11-17) wyglądały na sezon jednoroczny
i dostawały „2026” zamiast „26/27” (zgłoszenie Patryka 2026-11-10). Turniej letni zaczyna się w czerwcu,
liga kalendarzowa zimą lub wiosną — żadna nie łapie się na ten próg.
⚠️ **Prawdziwy dostawca nazywa LM, LE i LK `Cup`, nie `League`** (sprawdzone na `/leagues` 2026-09-29;
wcześniejsze zapisy tutaj zakładały `League` z dokumentacji). Dlatego lista **wygrywa z typem**
(`CompetitionFormat`): rozgrywka z listy nigdy nie jest „zwykłym pucharem”, więc ma rynki fazy ligowej,
terminy od rund i drabinkę bez kolejek fazy ligowej. Z tego samego powodu **sezon rozstrzygany finałem
kończy się dopiero rozegranym finałem**, a nie datą końca z `/leagues`: dostawca podaje jako koniec
ostatni znany mecz (dla LM 2026/27 to 27.01.2027, koniec fazy ligowej), więc do losowania fazy pucharowej
rynki zawodnicze rozstrzygnęłyby się w styczniu, a grupy zamroziłyby sezon. Finał nierozpoznany po nazwie
rundy zostawia sezon otwarty — to celowy fail-closed, jak brak zwycięzcy finału wyżej.

**Pasma tabeli fazy ligowej liczą się na odczycie, tylko dla tych rozgrywek.** `KNOCKOUT_DIRECT`,
`KNOCKOUT_PLAYOFF` i `ELIMINATED` powstają w `FootballApiImpl.standings` z opisu dostawcy; encja
`Standing` trzyma dalej mapowanie krajowe. Powód jest konkretny: w tabeli krajowej opis
„Promotion - Champions League" znaczy **awans do** LM, a w tabeli LM „(Knockout Stage)" znaczy
**etap w niej samej** — to samo zdanie, dwa różne znaczenia, więc rozstrzyga je rozgrywka, nie
tekst. Nierozpoznane brzmienie schodzi na `ELIMINATED`, nie na losowe pasmo krajowe.

**Jeden klub nie może być naraz zwycięzcą i drugim miejscem.** Reguła stoi na serwerze
(`SeasonPredictionCommandService`), bo typ wewnętrznie sprzeczny nie jest sprawą wyglądu.
Grupy są dwie: `{COMPETITION_WINNER, RUNNER_UP, WORST_RELEGATED}` i
`{LEAGUE_PHASE_WINNER, LEAGUE_PHASE_LAST}`. **Między grupami wolno** — wygranie fazy ligowej
i całych rozgrywek to jeden zwyczajny sezon jednego klubu.

**Nick generowany z maila przechodzi przez wzorzec, którym potem sami go walidujemy.** Ucinaliśmy
go na 40 znakach, a `PUT /api/me/account/login` przyjmuje 20 — konto dostawało nazwę, której własny
endpoint nie chciał przyjąć z powrotem, więc ekran zmiany nicku wywalał 400 na wartości, której
gracz nigdy nie wybrał. Pilnuje tego test czytający wzorzec **z adnotacji na `ChangeLoginRequest`**,
nie z kopii.

**`AccountView.loginGenerated` mówi, czy onboarding jest niedokończony.** `TokenResponse.newUser`
jest prawdziwy dokładnie raz, więc zamknięcie aplikacji na ekranie nazwy zostawiało gracza
z `jokielpatryk` na zawsze. Flaga siedzi w bazie (`users.login_generated`), więc przeżywa
reinstalację i drugie urządzenie; gaśnie przy pierwszym własnym zapisie nicku.

**Kontrakt opisuje też te odpowiedzi, których nie widać w kodzie kontrolera.** `attemptsLeft`
i `codeExpired` są zadeklarowanymi członami `ProblemDetail`, `429` dopisuje się **z tej samej listy
prefiksów, którą czyta `AuthRateLimitFilter`** (`config/RateLimitedPaths` — jedno źródło, tak samo
jak przy `EdgeCacheAdvice`, §6), a `502` przy `/api/auth/social` stoi adnotacją przy operacji.
Generator klienta widzi tylko dokument: czego tam nie ma, tego dla frontu nie ma.

**Limit wysyłek kodu jest na adres, nie tylko na IP.** Dotąd hamował wyłącznie limit 20/min per IP,
więc jednym adresem dało się zasypać czyjąś skrzynkę, rozkładając wysyłki w czasie.
`EmailCodeSendBudget` (Redis, `app.auth.code-sends`, domyślnie 5/godzinę) liczy **per adres,
niezależnie od tego, czy konto istnieje** — inaczej sam limit zdradzałby istnienie konta.
Sprawdzany jest **przed** `budget.refill`, bo odwrotna kolejność dawałaby darmowy reset licznika prób.
Do tego **najwyżej jeden kod na minutę na adres** (`app.auth.code-sends.spacing`, decyzja produktowa
2026-09-24) — ten sam skrypt Lua, drugi klucz, więc sprawdzenie i zapis są atomowe; odmowa to 429
z `Retry-After`, a aplikacja odlicza tę samą minutę. W testach integracyjnych odstęp jest wyłączony
(`@IntegrationTest`), bo wiele z nich prosi o kod dwa razy pod rząd; pilnuje go osobny
`CodeSpacingIntegrationTest` z własnym kontekstem.

**Kod wygasły odróżnia się od błędnego wszędzie, a nie tylko przy logowaniu** (decyzja usera).
`codeExpired` w `ProblemDetail` mówi, czy prosić o nowy kod, czy poprawić cyfry. Żeby to nie
otworzyło enumeracji adresów przy zmianie e-maila, **zajęty adres dostaje wystawiony kod, którego
nie wysyłamy** — wiersz istnieje, więc wygasa i odpowiada dokładnie tak samo jak adres wolny.
Reguła „zajęty adres nie dostaje maila" zostaje; przesunął się tylko `return` za `replacePendingCode`.
**Nie skracaj tego z powrotem do wcześniejszego wyjścia** — wtedy `codeExpired` znów zaczyna
rozróżniać adresy.

**`ActualScore` niesie karne, ale rozliczenie ich nie widzi.** Zakłady dalej idą z wyniku 90 minut
(§5); `penaltyHome`/`penaltyAway` są po to, żeby karta po dwumeczu nie pokazała 1:1 bez słowa
o tym, kto awansował.

**Czego nie robimy:** „sytuacji bramkowych" (`big chances`) nie ma u dostawcy i nie da się ich
policzyć ze zdarzeń — wiersz zostaje wycięty z projektu (§10, decyzja 2026-07-28).
⚠️ Akapit o drabince, który tu stał („zostaje poza zakresem"), jest **nieaktualny** — wróciła
z makietą tego samego dnia, patrz niżej.

**Drabinka fazy pucharowej weszła** (`GET /api/competitions/{id}/bracket`, makieta „Faza pucharowa").
Cofa to moją własną ocenę sprzed kilku godzin, że krawędzi nie da się zbudować: makieta nie potrzebuje
pozycji z losowania, tylko linii „te dwa mecze prowadzą do tamtego", a to **wynika z drużyn**. Mecz
rundy N+1 zna swoje dwie drużyny, a każda z nich grała dokładnie jedną parę w rundzie N — stąd
`feeders`. Cztery rzeczy, które trzymają to przy zdrowiu:

- **Krawędzie są zawsze wsteczne, i to nie jest ograniczenie implementacji.** Puchar krajowy losuje
  pary **przed każdą rundą**, więc drzewo nie istnieje z góry; runda nierozlosowana po prostu nie ma
  jeszcze meczów, więc jej nie ma w odpowiedzi. Nie próbuj zgadywać przyszłych par z rozstawienia.
- **Sumę dwumeczu liczy serwer, nie klient** (decyzja usera). Nie dlatego, że dodawanie jest trudne,
  tylko dlatego, że suma nie rozstrzyga awansu: 1:1 i 1:1 to 2:2, a przechodzi ktoś po karnych.
  Klient dostaje oba mecze **i** sumę **i** `winnerTeamApiId`. To ta sama zasada co przy `livePoints`
  (2026-09-05): reguła gry ma jedną implementację. **Drugi mecz jest grany na odwrót**, więc gole
  rewanżu wchodzą do sumy odwrócone — klient dodający kolumny dostałby wynik na opak.
  Zasada bramek na wyjeździe **nie jest stosowana** (zniesiona w 2021).
- **Rundę nazywa `KnockoutRound`, nie napis.** §12 zakazuje polskiego w kodzie, a chipy na makiecie
  są po polsku, więc backend oddaje **kod**, a klient renderuje swój string. `order` liczy się
  **chronologicznie**, nie z nazwy: puchar krajowy gra „1st Round" i „2nd Round", których żaden enum
  nie obejmie (dostają `OTHER` + surowy `label`). Runda grana w tabeli („League Stage", „Group A",
  „Regular Season") **nie jest rundą pucharową w ogóle** — inaczej drabinka Ligi Mistrzów zaczynałaby
  się od ośmiu kolejek fazy ligowej.
- **Cała runda wchodzi tylko wtedy, gdy rozgrywka ją gra.** W pucharze (`type = Cup`) drabinką jest
  wszystko; w rozgrywce z tabelą — wyłącznie rundy, które umiemy nazwać. To ten sam podział co przy
  rynkach sezonowych i pilnuje go ten sam `decidedByFinal`.
- **Eliminacje nie wchodzą do drabinki** (K137, 2026-10-22). Dostawca trzyma w sezonie Euro 2020 całe
  eliminacje: „Qualifying Round - N” od marca 2019 i baraże „Qualifying Play-offs Path A - Semi-Finals”
  i „… - Final”, które `KnockoutRound` nazwałby `SEMI_FINALS` i `PLAY_OFF`, obok prawdziwego półfinału.
  Odpada więc runda z „qualif” w nazwie i każda runda pucharowa grana **przed pierwszym meczem fazy
  tabelowej** (grupy, faza ligowa). To ta sama reguła daty co w `LeaguePhaseSchedule` i `SeasonTeamResults`;
  przy okazji odpadł baraż eliminacji LM („Play-offs” w sierpniu), który kolidował z barażem fazy pucharowej.
- **Mecz o 3. miejsce nie jest poprzednią rundą finału** (2026-10-23). Gra się go dzień przed finałem, więc
  w kolejności chronologicznej stoi między półfinałami a finałem i finał szukał `feeders` w nim — żadna
  z drużyn finału go nie grała, więc lista była pusta. Runda `THIRD_PLACE` sama ma `feeders` z półfinałów,
  ale nie przesuwa „poprzedniej rundy” dla następnej.
- **Przyszłe pary z losowania wpisuje admin, nie zgadujemy ich** (2026-10-23, #98, potrzeba aplikacji 273/K139).
  UEFA ustala całą ścieżkę do finału przy losowaniu 1/8, ale dostawca jej nie podaje: mecz następnej rundy
  dodaje dopiero, gdy zna obie drużyny. Admin wpisuje więc po losowaniu kolejność par jednej rundy
  (`PUT /api/admin/competitions/{id}/seasons/{rok}/bracket-path`, tabela `bracket_paths`). Sąsiedzi spotykają
  się w następnej rundzie (zwycięzcy par 1 i 2, potem 3 i 4), więc sama kolejność wyznacza wszystkie dalsze pary.
  Drabinka dokłada wtedy rundy aż do finału, a ich nierozlosowane pary mają ujemne `id`, nie mają drużyn ani
  meczów i mają już `feeders`. Mecze, które dostawca doda później, zajmują swoje miejsca według drużyn.
  Ścieżka zaczyna się najwcześniej w 1/128 i najpóźniej w półfinale, nigdy w `PLAY_OFF`: tam każda para 1/8
  ma tylko jednego poprzednika z barażu, więc drzewo nie jest binarne. Każda wpisana para musi być meczem
  tej rundy już zsynchronizowanym, więc ścieżkę wpisuje się po wczytaniu meczów z losowania. Zakaz zgadywania
  (pierwszy punkt) zostaje: puchar krajowy nie ma ścieżki, dopóki nikt jej nie wpisze.
- **Trzecie miejsca w grupie rozstrzygamy z obsady drabinki** (2026-10-23, potrzeba aplikacji 274/K140).
  W Euro dostawca opisuje wszystkie sześć trzecich jednakowo („Ranking of third-placed teams”), także po
  losowaniu, a w mundialu 2026 już rozdziela je opisem. Gdy **każda** drużyna z `KNOCKOUT_DIRECT` jest
  w meczach pucharowych sezonu, trzecia drużyna jest `KNOCKOUT_DIRECT`, jeśli w nich gra, a w przeciwnym
  razie `ELIMINATED`. Warunek „każda bezpośrednio awansowana” chroni przed częściowo wczytaną 1/8: trzecia
  zawsze trafia na zwycięzcę grupy, więc gdy są wszyscy bezpośredni, są wszystkie pary z trzecimi.
- **Etykieta dwuletnia tylko wtedy, gdy sezon zaczyna się w swoim roku i kończy w następnym** (K136).
  Euro 2020 ma u dostawcy daty 2019-03-21…2021-07-11, więc stara reguła („początek i koniec w różnych
  latach”) dawała „20/21”. Turniej ma etykietę „2020”, jak każdy inny.
  Reguła „start od lipca = dwie liczby” (niżej) **nie dotyczy turniejów reprezentacji** z
  `app.football.national-team-tournament-ids` (2026-11-11, zgłoszenie Patryka). Mundial w Katarze (20.11–18.12.2022)
  dostawał przez nią „22/23” zamiast „2022”. Listę zna `SeasonLabels`, który wylicza każdą etykietę sezonu.

**Bez dziennego syncu całego sezonu drabinka byłaby pusta i to jest właściwa część tej zmiany.**
Okno syncu to **−1/+7 dni**, więc w styczniu nie mielibyśmy majowego finału, a marcowej rundy nie
byłoby, dopóki się nie zbliży. `SeasonScheduleSyncService` woła **ten sam endpoint dostawcy bez
zakresu dat**, czyli cały sezon w jednym żądaniu: **1 zapytanie na rozgrywkę na dobę** ze stu.
Pisze przez `FixtureSyncWriter.upsertSchedule`, który jest celowo wąski:

- **pomija mecze już ogłoszone jako zakończone** — inaczej codzienny przelot dotykałby ścieżki
  rozliczania i, przy okazji, kosztowałby zapytanie o `fixture_events` na każdy taki mecz
  (`applyWindow` dociąga je dla każdego FINISHED, którego jeszcze nie ogłosił — pełny sezon tą drogą
  przepaliłby dzienną pulę w kilka minut);
- **nie publikuje `FixtureScoreChangedEvent`** — przelot po meczu sprzed miesiąca nie jest golem
  na żywo (§7c);
- **publikuje `FixtureRescheduledEvent`**, bo to on jako pierwszy widzi przesunięcie meczu odległego
  o miesiące, a `user_predictions.kickoff_at` musi za tym nadążyć (§6).

### Rozstrzygnięte 2026-09-07 — nie podważaj

**Karta grupy dostaje trzy pola, bo bez nich lista grup nie ma czym się narysować.** `GroupInfo`
niesie odtąd `memberCount`, `memberPreview` (najwyżej trzech członków) i `myRank`. Dociąganie tego
osobno znaczyło `GET /api/groups/{id}` **i** `GET /api/leaderboard?groupId=` na każdą kartę, czyli
jedenaście żądań na ekran z pięcioma grupami. Podgląd idzie **po dacie dołączenia, potem po id**,
więc awatary nie tańczą między odświeżeniami, a założyciel jest pierwszy; `memberCount` mówi o całej
grupie, nie o podglądzie.

**`myRank` nie mógł wejść drogą, którą podpowiada odruch.** Pozycja w grupie liczy się z punktów,
a te są w `leaderboard` — który **już zależy od `groups`** (musi wiedzieć, kto jest członkiem).
Sięgnięcie z `groups` po `LeaderboardApi` domknęłoby cykl i zapaliło `ModularityTests`; wzięcie
punktów przez `UsersApi` łamie §2 („oddaje wyłącznie dane do wyświetlenia, **nigdy punktów**").
Dlatego strzałka jest odwrócona tak samo jak przy `PersonalDataContributor` (§7f): `groups` publikuje
interfejs `GroupRankProvider`, a implementuje go `leaderboard`. **Interfejs zostaje w `groups`, nie
idzie do `shared`** — tam przenieśliśmy kontrybutor RODO dlatego, że kosztował implementujących
zależność od `users`; tutaj jedyny implementujący i tak zależy od `groups`, więc przeniesienie nic by
nie kupiło. Wstrzykiwany jest jako `Optional`, więc `groups` działa dalej, gdy rankingi wyjadą na
własny serwis — karta pokaże wtedy kreskę zamiast pozycji.

⚠️ **Odwrócenie zależności typów nie wystarczyło — cykl przeniósł się na beany.**
`ModularityTests` patrzy na referencje typów i był zielony, a kontekst i tak nie wstawał:
`GroupsApiImpl` → `GroupRankAdapter` → `LeaderboardQueryService` → `GroupsMembershipAdapter` →
z powrotem `GroupsApiImpl`. Dlatego liczenie pozycji mieszka w osobnym `GroupRanking`, które zna
**wyłącznie** punkty z `PlayerTallyPort` — o członkostwie nie wie nic, więc nie ma czym domknąć
pętli. Dokładając dostawcę tą drogą, sprawdź nie tylko granice modułów, ale i to, czego wołany bean
sam potrzebuje; bez Dockera nie zobaczysz tego wcale, bo łapie to dopiero ładowanie kontekstu.

**Pozycja na karcie i w tabeli grupy liczy się tą samą regułą** (od 2026-09-28: miejsce = 1 + liczba
graczy ze ściśle większą liczbą punktów, więc remis dzieli miejsce — „1, 1, 3”). Karta mówiąca
„1. miejsce" i tabela tej samej grupy stawiająca gracza na drugim to błąd, którego nikt nie zgłosi jako
błąd sortowania — będzie wyglądał na zepsute punkty. Nazwa gracza ustala już wyłącznie **kolejność
wierszy** w remisie (`standingOrder`), nie miejsce, więc `GroupRanking` nie czyta profili w ogóle.

**`myRank` jest `null`, dopóki w grupie nikt nie zdobył ani punktu.** Pierwsze miejsce wśród samych
zer to nie pozycja, tylko kolejność alfabetyczna udająca wynik.

**`GroupsApi.isMember` powstał dlatego, że `userGroups` przestało być tanie.** `leaderboard`
sprawdzał członkostwo, pobierając **całą** listę moich grup; dziś ta lista liczy członków, czyta
profile i pyta Redisa o pozycje. Pytanie o jeden `boolean` nie ma prawa tego uruchamiać.

### Rozstrzygnięte i wdrożone 2026-09-28 (decyzja usera) — nie podważaj

- **Punktacji grupy nie ma**, a punktacji nie zmienia nic poza migracją — §5.
- **Przerwana rejestracja kasuje konto twardo** — §7e.
- **Barażowicz nie trafia na rynku spadkowicza**; rynek ma zbiór zwycięzców — §5.
- **Trwające rozgrywki blokują usuwanie członków i usuwanie tych rozgrywek z grupy** (decyzje aplikacji
  39–41, K35/K36): 409 z `reason` `MEMBER_REMOVAL_LOCKED` albo `COMPETITION_IN_PLAY`, a `GroupDetail`
  mówi z góry `leaguesInPlay` i `membersRemovable`. „Trwają” = od pierwszego gwizdka bieżącego sezonu,
  dopóki jest w nim mecz nierozegrany **albo** nie minął dzień końca sezonu (puchar między losowaniami
  nie ma jeszcze kolejnych meczów, a dalej trwa). `groups` nie może zapytać `football` (zależy tylko od
  `shared` i `users`), więc pytanie odwraca **`shared.CompetitionCalendar`**, implementowany przez
  `football` — ta sama sztuczka co `PlayerActivity` (§7e). Wyjście z grupy i przekazanie jej są dozwolone
  zawsze, a `UserDeletedEvent` kasuje członkostwa bez tej blokady.
- ~~**Turniej letni podpisuje się sezonem klubowym**~~ — **odwrócone 2026-10-05** (decyzja aplikacji 85,
  K75): turniej reprezentacji pokazuje swój rok, „2026”. Sezon w jednym roku kalendarzowym ma po prostu rok;
  dwie liczby dostaje tylko sezon przez Nowy Rok.

### Rozstrzygnięte 2026-09-24, druga tura (decyzja usera, potrzeby aplikacji) — zmieniają starsze zapisy

Odpowiedzi na `BACKEND-NEEDS.md` od autora aplikacji. **Każda z nich zastępuje wymieniony niżej starszy zapis
w tym pliku** — dopóki nie jest zaimplementowana, kod działa jeszcze po staremu, a kolejka pracy jest
w `docs/todo.md` §2a. Nie broń starego zapisu tylko dlatego, że wciąż stoi wyżej.

- **Ranking grupy liczy aktywne sezony, a zakończone są zamrożone.** Grupa śledzi sezony, nie id rozgrywek;
  trwającego nie da się usunąć, nowy dodaje właściciel. Zastępuje 2026-09-13 („tabela grupy z punktów
  globalnych"); zostaje z niego tylko to, że punkty liczą się od startu sezonu, nie od dołączenia
  *(od 2026-11-09 od dodania sezonu do grupy, patrz wyżej)*.
  **Wdrożone 2026-09-28.** Pięć rzeczy, które trzymają to razem:
  - **Sezon typu meczowego to snapshot** (`user_predictions.fixture_season_year`, obok `fixture_league_api_id`):
    sezon meczu nigdy się nie zmienia, więc tak jak liga nie potrzebuje zdarzenia (§6). Sumy per gracz
    i sezon oddaje `PlayerTallyApi` z `predictions` — typy meczowe po `(fixture_league_api_id,
    fixture_season_year)`, rynki sezonowe po `(league_api_id, season_year)`. Ranking grupy nie bierze już
    punktów z Redisa, tylko z tej sumy; globalny i znajomych zostają przy Redisie.
  - **Grupa trzyma wiersz na sezon** (`group_leagues.season_year`, `finished_at`). Dodanie rozgrywek bierze
    ich **bieżący** sezon z `shared.CompetitionCalendar.currentSeason` (implementuje `football`); rozgrywki
    bez bieżącego sezonu to 422. `PUT` z listą rozgrywek zmienia wyłącznie sezony aktywne: zakończonych nie
    ma na liście i nie da się ich usunąć, a następny sezon właściciel dodaje, wysyłając rozgrywki jeszcze raz.
  - **Koniec sezonu zamraża skład**: `GroupSeasons` zapisuje członków do `group_season_members` i ustawia
    `finished_at`, gdy kalendarz mówi `FINISHED`. Robi to job co godzinę (`groups.season-freeze.cron`)
    **i** każda zmiana składu (wejście, wyjście, usunięcie) tuż przed sobą — inaczej ktoś wychodzący w
    godzinie po ostatnim gwizdku znikałby z tabeli końcowej. Punkty w tabeli końcowej liczą się dalej na
    żywo, bo rynki sezonowe rozstrzygają się po finale; zamrożony jest skład, nie liczby.
  - **Kontrakt:** `GET /api/leaderboard?groupId=` to aktywne sezony („Wszystkie aktywne rozgrywki”),
    `&leagueApiId=&season=` jeden sezon, a sezon zakończony wraca z `finished = true`.
    `GroupDetail.seasons` wylicza sezony grupy z etykietą („25/26”) i stanem `UPCOMING`/`IN_PLAY`/`FINISHED`;
    `leagueApiIds` w `GroupDetail` i `GroupInfo` to już tylko aktywne.
- **Wspólne miejsca 1, 1, 3**, remis rozstrzyga skuteczność, potem nazwa. Zastępuje `standingOrder`
  (punkty, potem login) z 2026-09-07. **Wdrożone 2026-09-28:** miejsca są wspólne w rankingu globalnym,
  grupowym, znajomych, w `previousRank` i w `myRank`, a wiersze wewnątrz remisu idą po skuteczności
  (punkty ÷ maksimum, §5), potem po **stałym id gracza**, nie po nazwie (decyzja aplikacji 37, przyjęta
  2026-10-05 — zmiana nicku nie może przestawiać remisu) — w grupie i u znajomych. Ranking globalny zostaje przy
  kolejności z Redisa; skuteczność niesie w wierszu, ale remisów nią nie przestawia, bo strona po stronie
  nie da się tego zrobić spójnie. *(2026-10-14: ranking punktowy globalny i znajomych usunięty, został
  grupowy.)*
- **Znajomi to zaakceptowana relacja**, nie członkowie wspólnych grup. Zastępuje 2026-07-28 („encji
  friendship NIE budujemy"). **Wdrożone 2026-09-28** (moduł `friends`, §2). Zaprosić można **każdego** —
  z grupy, z rankingu albo osobistym linkiem (decyzja usera 2026-09-28, K66). Trzy rzeczy, które trzeba
  o tym wiedzieć:
  - **Zaproszenie i akceptacja to ten sam `PUT /api/me/friends/{userId}`**: bez relacji wysyła zaproszenie,
    przy zaproszeniu od drugiej strony je przyjmuje. Jeden `DELETE` kończy relację w każdym stanie
    (usunięcie, wycofanie, odrzucenie). Aplikacja ma w makiecie jeden wiersz o trzech stanach, więc
    rozbijanie tego na pięć endpointów mnożyłoby tylko przypadki do obsłużenia.
    **Wyjątek od 2026-10-19 (#73, K130):** `DELETE /api/me/friends/{userId}/invitation` usuwa wyłącznie
    czekające zaproszenie, a przy znajomości odpowiada 409 `ALREADY_FRIENDS`. Powód: nieodświeżona karta
    „Zaproszeni" po cudzej akceptacji kasowała świeżą znajomość. Usunięcie jest jednym warunkowym `DELETE`
    (`accepted_at is null`), żeby równoległa akceptacja nie wcisnęła się między sprawdzenie a zapis.
  - **Osobisty link daje znajomość od razu, bez akceptacji** — udostępnienie linku *jest* zaproszeniem,
    a otwarcie go jest przyjęciem. Link zatrzymuje rotacja kodu (`POST /api/me/friends/link`), jak kod grupy.
    Od 2026-10-19 aplikacja pyta przed przyjęciem: `GET /api/me/friends/by-link/{code}` czyta właściciela
    i relację bez skutków (404 jak przy `POST`, 422 dla własnego linku; #70, K128).
  - **Zaproszenie po nazwie** (`POST /api/me/friends/by-login`, K126, 2026-11-02): nazwa bez wielkości liter
    i spacji wokół; 200 `INVITED_BY_ME` (zaproszono) albo `FRIENDS` (ta osoba zaprosiła już pytającego),
    404 brak nazwy (także nazwa wygenerowana i konto usunięte), 409 `ALREADY_INVITED` / `ALREADY_FRIENDS` /
    `NICKNAME_REQUIRED`, 422 własna nazwa. W przeciwieństwie do `PUT /{userId}` powtórka nie jest cicha,
    bo okienko pokazuje każdy przypadek osobno. Zgadywanie nazw hamuje `AuthRateLimitFilter` (niżej §7).
    ⚠️ To propozycja backendu, nie decyzja aplikacji — opisana w `ODPOWIEDZI-BACKEND.md`.
  - **`scope=FRIENDS` znaczy znajomych i mnie**, a nie członków moich grup; gracz bez znajomych widzi
    sam siebie. Od 2026-10-14 żyje tylko w `/api/leaderboard/ladder` (ranking punktowy bez `groupId`
    usunięty). Widoczność cudzych typów i profili **zostaje przy wspólnej
    grupie** (`GroupsApi.groupPeers`) — znajomość daje wyłącznie zakładkę w rankingu (decyzja aplikacji 50).
- **Ranga z paska skuteczności** (punkty ÷ maksimum z 50 ostatnich typów, awans po 100, spadek poniżej 0)
  **i sezony rang** (do 2026 jesień 1.08–31.12, wiosna 1.01–30.06; od 2027 rok w dwóch aktach — „Rozstrzygnięte 2026-12-10”; osobno per sport). Zastępuje model
  z 2026-08-22 (rating = suma punktów z okna) i definicję skuteczności z §5 („odsetek trafionych").
  **Wdrożone 2026-09-29** — model w „Rozstrzygnięte 2026-09-29” niżej.
- **Grupy nie da się rozwiązać, a konta nie da się usunąć, dopóki gracz prowadzi grupę z innymi** — najpierw
  przekazuje ją innemu członkowi. **Wdrożone 2026-09-28** (§7e): `DELETE /api/groups/{id}` zniknął, a ostatni
  członek wychodzący z grupy zabiera ją ze sobą (decyzja usera 2026-09-28, K65) — tak samo przy usunięciu
  konta gracza, który był w grupie sam.
- **Każdy rodzaj pusha ma własny przełącznik**: gol, start meczu, koniec meczu z wynikiem, kartka, dodanie
  do grupy, dodanie do znajomych. Zastępuje trzy kategorie z §7c.
- **Mecz przełożony unieważnia typy (`VOID`).** Zastępuje decyzję z porannej tury o `PST` (blokada bez
  odsłaniania i ponowne otwarcie); mecz przerwany zostaje przy 3 dniach oczekiwania. **Wdrożone 2026-09-28**
  (§5): po nowym terminie typy `VOID` znikają i gracz typuje od nowa (decyzja usera 2026-09-28).
- **Eksport danych mailem, jako link do pliku JSON.** Zastępuje 2026-08-29 (synchroniczny JSON).
- **Kartki na cały mecz, progi 0 / 1–4 / 5+** — wdrożone 2026-09-28 (§5).

**Punktacja rozstrzygnięta 2026-09-25 i zaimplementowana** — §5 (dokładny 4, rezultat 2, strzelec 2, asysta 2,
kartki 1, bez progu za różnicę bramek; rynki sezonowe z własnej tabeli). Punkty z rynków sezonowych
**do rangi nie wchodzą** (K23, rozstrzygnięte 2026-09-29 niżej).

### Rozstrzygnięte 2026-09-29 (decyzja usera: model rangi od analityka) — nie podważaj

User zlecił zaprojektowanie rangi analitykowi od zakładów i kazał wdrożyć jego projekt bez zmian. Stoi to
w `ranks` (`RankEngine`, `RankCalendar`, `RankService`), a każda liczba jest w `app.rank.*` (zmienne
`RANK_*`), więc balans stroi się bez migracji i bez wdrożenia kodu.

- **Pasek dywizji zamiast ratingu.** Gracz stoi w dywizji z paskiem 0–100. Po każdym rozliczonym typie
  meczowym pasek zmienia się o `S·ΔZ + D·boost·(Z − w_d)`: `Z` to skuteczność okna 50 ostatnich typów
  **minus skuteczność bazowa rynku** w punktach procentowych, `ΔZ` jej zmiana tym typem, a `w_d` to forma,
  jakiej oczekuje dywizja `d` (`target-min + target-step·d`). Pierwszy człon oddaje świeżą zmianę formy,
  drugi ciągnie gracza do dywizji, która do tej formy pasuje; `boost` przyspiesza go przez pierwsze
  100 typów po umieszczeniu. **Od 2026-11-02 (decyzja usera na prośbę aplikacji)** `ΔZ` liczy tylko
  wejście nowego typu (`Z` okna z nowym typem, zanim wypadnie najstarszy, minus `Z` poprzednie), a typ `WON`
  nigdy nie obniża paska (zmiana nie mniejsza niż 0). Wcześniej wypadnięcie starego trafienia z okna
  potrafiło zabrać kilka punktów paska przy nowym, trafionym typie; wypadanie działa teraz powoli przez `D`.
  Bazowa jest **per rodzaj zakładu** (`baseline-bp`: wynik 29%, strzelec 32%,
  asysta 18%, kartki 54%) — bez niej gracz typujący same kartki wyglądałby na mistrza.
- **Umieszczenie po 15 rozliczonych typach** (`min-predictions`): dywizja z `Z` skurczonego o połowę,
  **nie wyżej niż Złoto 5**, pasek 50. Do tego czasu `UNRANKED`, a karta liczy typy „x/15”.
- **Awans przy 100** → wyższa dywizja z paskiem 0 i **tarczą na 8 typów** (w tym czasie pasek poniżej zera
  zatrzymuje się na 0). **Spadek poniżej 0** → niższa dywizja z paskiem 75, żeby jeden słabszy dzień nie
  odbijał gracza w tę i z powrotem. Brąz 1 to dno (pasek stoi na 0), `MASTER` (u analityka „Legenda”) to
  sufit z paskiem najwyżej 100 (od 2026-12-18 pula z dziennym top 100, „Rozstrzygnięte: Fiply Elite” wyżej).
- **Sezony rang** (do 2026; od 2027 akty — „Rozstrzygnięte 2026-12-10” wyżej): jesień 1.08–31.12, wiosna 1.01–30.06, **lipiec to przerwa** (karta pokazuje zakończoną
  wiosnę z `season.running = false`). Wiosna wydłuża się do dnia finału turnieju z `extending-league-ids`
  (1, 4, 9: mundial, Euro, Copa América), najdalej do 31.07 — inaczej mundial grałby się w przerwie. Każdy
  sezon zaczyna się od zera, z wyjątkiem **miękkiego resetu** (decyzja usera 2026-11-02, od razu, także
  w trwającym sezonie): gracz, który skończył poprzedni sezon z rangą, dostaje ją od **pierwszego** rozliczonego
  typu, `carry-over-divisions` (4) dywizje niżej, z paskiem 50 i **bez limitu Złota 5**; bez rangi albo bez
  typów w poprzednim sezonie — zwykłe umieszczenie po 15. Poprzedni sezon to sezon tuż przed (jesień →
  wiosna tego samego roku); w okresie karencji przelicza się go pierwszego, a nowy czyta jego świeży wynik.
  Typ należy do sezonu **po dniu gwizdka** w strefie
  `season.zone`, nie po dniu rozliczenia.
- **Rynki sezonowe do rangi nie wchodzą** (K23) — jeden typ za 20–30 punktów rozstrzygany raz w sezonie
  przewracałby pasek, który ma mierzyć regularną formę. `VOID` i typ bez maksimum też nie.
- **Stan jest wynikiem przeliczenia od zera, nie przyrostów.** Każdy `UserPointsRecalculatedEvent`
  przelicza wszystkie **otwarte** sezony gracza z typów ułożonych w SQL-u po `settled_at, id`
  i zastępuje wiersz gracza, historię zmian i dni tego sezonu. Dzięki temu korekta VAR, duplikat zdarzenia
  i nocna rekoncyliacja (§5) lądują dokładnie tam, gdzie ranga liczona typ po typie, a zmiana parametrów
  działa od najbliższego przeliczenia. **Nie przerabiaj tego na aktualizację przyrostową** — kolejność
  rozliczeń to nie kolejność dostaw zdarzeń.
- **Sezon zamyka się 4 dni po końcu** (`season.freeze-grace`, job `season.freeze-cron` o 5:30): do tego
  czasu korekty wyniku wciąż go przeliczają, potem `rank_seasons.frozen_at` i przeliczenie go nie dotyka.
  Zamknięte sezony z wynikiem gracza oddaje `/seasons`.
- **Cudzą rangę, profil i statystyki widzi każdy zalogowany** (decyzja aplikacji 46, K80, przyjęta 2026-10-05;
  zastępuje „tylko współczłonek grupy”): otwiera się je z rankingu globalnego. 404 dostaje wyłącznie konto
  nieistniejące albo usunięte (`UsersApi.isActive`). **Typy innego gracza i porównanie zostają
  przy wspólnej grupie** (decyzja 79).
- **Cudze typy meczowe widać od rozpoczęcia meczu, nie dopiero po rozliczeniu** (decyzja aplikacji 140, K116,
  przyjęta 2026-10-16; zmienia 79). Typowanie zamyka się przy rozpoczęciu, więc niczego nie da się już
  skopiować. „Rozpoczęty” to status `LIVE`, `FINISHED` albo `ABANDONED` (przełożony i odwołany przed startem
  się nie liczą); do rozliczenia zakład idzie jako `PENDING` z `outcome` i `points` równymi `null`.
  Dotyczy `/api/me/compare/{userId}/fixtures` i `/api/users/{userId}/fixtures{,/days}` (dzień porównania:
  mecze grupy, które obstawił choć jeden z nas). Cudzy wybór sezonowy widać dopiero po zamknięciu jego rynku,
  bez `distribution` (K118); na razie tylko sezony bieżące. Parametr `sport` przyjmuje dziś tylko `football`
  (inny to 400); w bazie kolumna `sport` jest od początku, bo sezony rang mają być osobne per sport.

Endpointy: `GET /api/me/rank` (karta), `/history` (zmiany progu, najnowsze pierwsze), `/form` (dni do
wykresu: `days` 1–90, domyślnie 7; od 2026-10-28 dzień z poprzedniego sezonu rang pokazuje stan gracza w tamtym
sezonie, a każdy dzień niesie `seasonKey`, żeby aplikacja odróżniła reset sezonu od spadku; `null` tylko w przerwie), `/seasons` (zamknięte sezony) i to samo pod `/api/users/{userId}/rank/**`.
**Odliczanie („za 3 dni”, „za 48 h”) liczy aplikacja** (jej decyzje 107–111), więc karta niesie obok dat do
napisów (`endsOn`, `nextSeasonStartsOn`) chwile ze strefą: `season.endsAt` i `nextSeasonStartsAt`, obie
o północy czasu warszawskiego. Sama data nie wystarcza — poniżej 48 h aplikacja liczy godziny i minuty.
`endsAt` przychodzi też w przerwie, bo wtedy karta pokazuje „Sezon zakończony”.

**Tabela graczy według rangi** (`GET /api/leaderboard/ladder`, luki 57–59) stoi w `leaderboard`, ale kolejność
i pozycje liczy `ranks` (`RankLadderApi`), bo tylko on ma te dane; `leaderboard` dokłada nicki i krąg znajomych.
Cztery rzeczy, które trzeba o niej wiedzieć:

- **Kolejność: dywizja, pasek tak, jak go widać (`floor`), skuteczność, a na końcu `user_id`, nie nazwa.**
  Aplikacja prosiła o nazwę jako ostatnie kryterium, ale nick mieszka w `users`, a `ranks` nie może go
  złączyć (§2a.1). Remis pasków i skuteczności zdarza się praktycznie tylko wśród `UNRANKED` — ta sama
  świadoma różnica co w rankingu globalnym (§11, druga tura 2026-09-24). Bez rangi idą na końcu, po liczbie
  rozliczonych typów.
- **Na tabeli jest każdy z rozliczonym typem meczowym w sezonie rang, a pytający zawsze** — gdy nie ma
  jeszcze żadnego, dopisuje go serwer na samym dole jako `UNRANKED` 0/15.
- **Miejsce jest dwa razy**: `position` na całej tabeli i `placeInTier`, liczone od 1 w każdej dywizji
  (tak rysuje makieta). `previousPosition` jest od 2026-10-29 zawsze `null` (ruchu nie liczymy, wyżej).
- **Kursor idzie w obie strony**: `nextCursor` to pierwszy wiersz pod stroną, `previousCursor` („-N”) kończy
  się tuż nad nią i przy górze tabeli daje krótszą stronę zamiast powtarzać wiersze; `around=ME` otwiera
  stronę z pytającym na środku.

### Rozstrzygnięte 2026-09-24 (decyzja usera, przegląd przed wdrożeniem) — nie podważaj

Cztery pytania z `docs/prod-readiness.md`, wszystkie według rekomendacji:

- **`/api/auth/refresh` bez limitu per IP** — uzasadnienie w §7.
- **Co noc pełne uzgodnienie punktów** — §5, `PointsReconciliation`.
- **Mecz przerwany czeka 3 dni, zanim zostanie unieważniony** — §5. **Mecz przełożony (`PST`) nie
  odsłania cudzych typów**, choć jest zablokowany (a od 2026-09-28 także unieważniony, §5): po wyznaczeniu
  nowej daty typowanie otwiera się ponownie, więc podejrzany wcześniej typ dałoby się skopiować. Rozróżnia to
  `PredictionLock.othersCanSee` (blokada **i** nie `POSTPONED`) obok `isLocked`, które nadal decyduje
  wyłącznie o zapisie. Wariant „raz zablokowany mecz się nie otwiera" odpadł: zabierałby graczom
  typowanie przełożonego meczu.
- **Zdarzenia, składy i statystyki z `/fixtures?ids=` — tak, ale po dry-runie** na prawdziwym API
  (P2-1 w `docs/prod-readiness.md`). Kierunek jest przyjęty; reguła „`fixture_events` dociągamy przy
  `FINISHED`" (§7c, §11 2026-09-05) **obowiązuje do czasu tej implementacji**, bo kształt
  zagnieżdżonych tablic trzeba najpierw zobaczyć w prawdziwej odpowiedzi.

### Rozstrzygnięte 2026-09-13 (decyzja usera) — nie podważaj

**Do rankingu grupy liczy się cały dorobek gracza, także sprzed dołączenia do niej.** Ktoś, kto wchodzi
w grudniu, wnosi wrzesień i listopad. Typ jest jeden i wspólny dla wszystkich grup (§5), więc data
dołączenia nie dzieli dorobku na „przed" i „po" nigdzie indziej w modelu — ucinanie go akurat w tabeli
grupy wymagałoby zapamiętania momentu wejścia i tłumaczenia w interfejsie, dlaczego suma na profilu
nie zgadza się z sumą w grupie. ⚠️ Od 2026-09-28 tabela grupy liczy już tylko **sezony grupy**, nie
punkty globalne (druga tura 2026-09-24, wyżej) — ale data dołączenia dalej niczego nie ucina: w sezonie
liczy się każdy typ gracza, także postawiony, zanim grupa zaczęła ten sezon śledzić.

~~**Punktację grupy przestawia wyłącznie ADMIN**~~ i ~~**własna punktacja grupy zostaje zaparkowana**~~ —
**nieaktualne od 2026-09-28**: punktacji grupy nie ma w ogóle, więc nie ma czego przestawiać ani
materializować (§5). Rozjazd „stawki grupy na ekranie meczu ≠ tabela grupy" zniknął razem z nią.

### Rozstrzygnięte 2026-08-02 — nie podważaj

- **Właścicielem grupy jest `MemberRole.OWNER`, NIE `Group.ownerId`.** Jedno źródło prawdy;
  `groups` nie dostaje kolumny właściciela. Gwarancję „najwyżej jeden właściciel" daje
  **partial unique index** `uq_group_members_owner ON group_members (group_id) WHERE role = 'OWNER'`
  — ten sam chwyt co przy `user_predictions`. Kolumna duplikowałaby fakt, który już jest
  w `group_members.role`, zamykała drogę do `ADMIN`/`MODERATOR` bez migracji i pozwalała
  zapisać właściciela spoza grupy. Właściciel z definicji jest członkiem.
- **Zaproszeniem jest kod, nie id grupy** (decyzja 2026-08-29). `groups.invite_code` jest unikalny,
  wchodzi się przez `POST /api/groups/join` z kodem, a **`POST /api/groups/{id}/members` nie istnieje** —
  gdyby istniał, id nadal byłoby zaproszeniem i rotacja niczego by nie unieważniała. Kod rotuje
  właściciel (`POST /api/groups/{id}/invite-code`) **i rotuje się sam przy usunięciu członka**: to
  jedyna droga, żeby wyrzucony nie wrócił tym samym linkiem. Listy wykluczonych nie budujemy.
  Od 2026-10-28 link `fiply.app/join/KOD` pokazuje najpierw kartę zaproszenia: `GET /api/groups/by-code/{code}`
  (prośba Patryka) czyta nazwę, liczbę członków, `leagueApiIds` i `alreadyMember` **bez dołączania**, z tą samą
  normalizacją kodu i 404 dla kodu nieznanego albo wymienionego. Zwraca też `groupId`, żeby członek mógł od razu
  wejść do grupy; to nie osłabia rotacji, bo kto ma ważny kod, i tak może dołączyć i zobaczyć id.
  Od 2026-10-29 karta ma też `memberPreview` (do trzech najstarszych członków, jak `GroupInfo`) i `invitedBy`:
  link `/join/KOD?from=TOKEN` niesie **`group_members.share_token`** udostępniającego (`GroupDetail.shareToken`,
  własny dla każdego członka, `V31`). Token jest kolumną członkostwa, nie osobną tabelą, więc wyjście,
  usunięcie z grupy i usunięcie konta same go unieważniają — bez kontrybutora RODO. Token nieznany albo
  osoby spoza grupy daje `invitedBy = null`, nie błąd. Podszyć się nie da, bo token zna tylko jego właściciel.
  Alfabet kodu jest bez znaków mylących (`0/O/1/I/L`), a wejście **odsiewa wszystko, co nie jest znakiem
  kodu** — wielkość liter, spacje i myślnik (poprawione 2026-09-13), więc `twng2ycd`, `TWNG 2YCD`
  i `TWNG-2YCD` wchodzą tak samo; dotąd normalizacja robiła sam `trim().toUpperCase()` i spacja
  w miejscu myślnika kończyła się „nie ma takiej grupy" na jedynej drodze wejścia nowego gracza.
  **Kod to osiem znaków bez separatora** (`7X3K9QMF`, decyzja produktowa z 2026-09-24): generator nie
  wstawia już myślnika, a odsiewanie na wejściu zostaje, bo kod przepisany z czatu przychodzi różnie.
  Ciąg o długości innej niż osiem znaków alfabetu **nie jest naprawiany** — nie ma się z czym zrównać.
- **Właściciel nie może wyjść z grupy, w której są inni.** Najpierw przekazuje własność
  (`PUT /api/groups/{id}/owner`); rozwiązania grupy nie ma od 2026-09-28. Sam w grupie wychodzi
  normalnie i grupa znika razem z nim. Partial unique broni przed dwoma właścicielami, ale nie przed
  zerem — dlatego bronimy tego regułą, nie automatyczną promocją, która zaskakiwałaby ludzi.
  Jedyny wyjątek to siatka przy usunięciu konta (§7e).

### Rozstrzygnięte 2026-07-28 — nie podważaj

Pełne uzasadnienia w `docs/todo.md` §7.

- **4 zakłady meczowe są NIEZALEŻNE** — szczegóły kontraktu w §5.
- **Rozkład % typów: globalnie**, ale `groupId` w kontrakcie od początku (dziś ignorowany),
  żeby późniejsze wejście zakresu grupowego nie łamało frontu.
- ~~**„Znajomi" = członkowie moich grup**~~ — **nieaktualne od 2026-09-28**: znajomi to zaakceptowana
  relacja z modułu `friends` (§11, druga tura 2026-09-24). Członkowie wspólnych grup zostali regułą
  widoczności cudzych typów, nie znajomymi.
- **Cudze typy widoczne PO LOCKU** (od gwizdka), nie po rozliczeniu — z wyjątkiem meczu przełożonego
  (2026-09-24, wyżej). Po locku nikt nie
  skopiuje cudzego typu, więc to bezpieczne. **Test bezpieczeństwa obowiązkowy.**
- **Rynków długoterminowych jest 6** (nie 4 — licznik „0/4" w makiecie jest nieaktualny):
  zwycięzca, spadkowicz, król strzelców, król asyst, czyste konta GK, czyste konta DEF.
- **`SeasonMarketType` = nowy enum + osobna kolumna**; `BetType` zostaje meczowy.
- **Rynki sezonowe rozstrzygane AUTO** ze `standings` i `player_statistics` — bez wariantu
  ręcznego, więc bez kolumny `resolution_method` i bez endpointów admina.
- **`GET /api/competitions/counts` dostaje `status` i `groupId`** i tym samym **wypada
  z publicznych**. Zrobione 2026-08-01: endpoint mieszka w `predictions`, jest `authenticated`,
  a rozgrywka bez pasującego meczu **wypada z odpowiedzi** (nie wraca z zerem).
- **Wiersz „Sytuacje bramkowe" wypada z projektu graficznego** — do naniesienia w Figmie.
- **`ApiPrediction` NIE jest post-MVP** — zakładka „Forma" go używa (`fixture_predictions`).
- **Migracje edytujemy w miejscu** — §6.

---


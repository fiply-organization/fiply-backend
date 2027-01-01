# Model domeny i warstwa danych (§4, §6)

Wydzielone z `CLAUDE.md` 2026-10-11 bez zmian treści. Numery paragrafów (§) zostały, więc odwołania między plikami dalej działają — mapa w `CLAUDE.md`.

## 4. Model domeny

Pełny docelowy model w `db-uml.txt`. **Poniżej to, co realnie istnieje w bazie** —
migracje `V1`–`V23`, 38 tabel (36 aplikacyjnych + `event_publication` Modulitha + `shedlock`):

**Jeden plik migracji na moduł, w kolejności zależności** (uporządkowane 2026-08-02):

- **`V1`** — `event_publication` (Modulith).
- **`V2` (users)** — `users` (z `points_calculated_at`; `login_generated` ma `DEFAULT FALSE`, bo encja
  zawsze zapisuje je jawnie, a ręczny insert to konto założone celowo), `user_identities`, `refresh_tokens`,
  `email_login_codes`.
- **`V3` (football)** — `leagues`, `seasons` (+ pięć flag `covers_*`, §10, i `history_synced_at`),
  `teams` i `players` (+ generowane `search_name`, §10), `fixtures`
  (+ `version` = optimistic locking, `winner_side`, `penalty_home`/`penalty_away`),
  `fixture_events`, `season_team_results` (etap poprzedniego sezonu, §10), `clean_sheet_backlog` (§10),
  `standings`, `player_statistics`,
  `fixture_lineups`, `fixture_lineup_players`, `fixture_statistics`, `fixture_predictions`.
- **`V4` (groups)** — `point_rulesets` (+ seed domyślnego), `groups`, `group_members`,
  `group_leagues` (wiersz na **sezon**, `counted_from` od kiedy liczy się w rankingu grupy, `finished_at` po jego końcu; najwyżej jeden aktywny na rozgrywki),
  `group_season_members` (skład grupy zamrożony w chwili końca sezonu); od `V48` także `group_invitations`
  (czekające zaproszenie konkretnego gracza, jedno na `(group_id, invitee_id)`, `ON DELETE CASCADE` z grupą, K162).
- **`V5` (predictions)** — `user_predictions` (+ `max_points` do skuteczności, `fixture_season_year`,
  snapshot sezonu meczu, i `held_at`, typ wstrzymany przez przełożenie, §5), `season_market_results`,
  od `V47` także `season_market_voids` (rynek unieważniony bez zwycięzcy, `docs/agent/scoring.md`).
- **`V6` (notifications)** — `device_tokens`, `notification_settings` (przełącznik per rodzaj pusha:
  `match_start`, `match_goals`, `match_results`, `friends`, `groups`, od `V49` `group_invites`, od `V50` `match_lineups`, od `V53` `ranks` — wszystkie
  `DEFAULT TRUE`).
- **`V7` (ranks)** — `rank_seasons` (sezon rang: daty i `frozen_at`), `player_rank_seasons` (stan gracza
  w sezonie: dywizja, pasek, tarcza, skuteczność, szczyt), `rank_changes` (awanse i spadki) i `rank_days`
  (stan na koniec każdego dnia z typami, do wykresu i do wczorajszej pozycji w tabeli rangi). Wszystkie trzy tabele gracza są **wynikiem przeliczenia
  od zera** (§11, 2026-09-29), więc zmiana wzoru nie wymaga migracji danych.
  Od `V54` także `rank_events` (zdarzenia do modala z `seen_at`; awanse i pierwsza ranga synchronizowane przy
  przeliczeniu, końce aktów dopisuje job) i `rank_announcements` (które ogłoszenie aktu już poszło, §11 2026-12-10).
- **`V72` (achievements)** — `player_achievement_levels` (jeden wiersz na zdobyty poziom, z `earned_at` i `seen_at`,
  unikat na `(user_id, achievement_key, level)`). `user_achievements` z `V8` jest **wycofana**: nikt jej nie czyta,
  usunięcie konta dalej ją czyści, a skasować ją trzeba osobną migracją w następnym wdrożeniu (§9). **Tabeli osiągnięć NIE MA**
  i nie powinno być: katalog to enum `AchievementKey`, progi są w `app.achievements.thresholds`, dokładnie z tego samego powodu co przy
  `season_markets` (§4 wyżej) — tabela byłaby stanem do seedowania, który rozjeżdża się z kodem.
  Od `V70` także `player_badges` (zdobyte odznaki miesiąca z `earned_at` i `seen_at`, unikat na
  `(user_id, sport, badge_key)`). Wyzwania miesięcy też nie mają tabeli: są w `app.badges.challenges`.
- **`V9` (friends)** — `friendships` (jeden wiersz na parę: zaproszenie ma `accepted_at = NULL`,
  znajomość ma datę; unikat na `(LEAST, GREATEST)` obu id, więc para nie ma dwóch wierszy w dwóch
  kierunkach) i `friend_links` (kod osobistego linku, jeden na gracza, powstaje przy pierwszym odczycie).
- **`V10` (moderation)** — `player_reports` (jeden wiersz na parę zgłaszający–zgłoszony, unikat na parze;
  powtórne zgłoszenie robi upsert powodu i daty). Pierwszy plik dodany, gdy produkcja miała już dane —
  nowy moduł i tak dostaje nowy plik na końcu, więc nie łamie trybu edycji w miejscu (O-5 dalej otwarte).
- **`V11` (config)** — `shedlock`: blokady zadań cyklicznych, żeby przy wdrożeniu bez przestoju dwie kopie
  backendu nie odpaliły tego samego zadania (`docs/agent/infra.md`).
- **`V12` (football)** — `squad_members`: przynależność piłkarza do kadry, z numerem w tej kadrze. Piłkarz bywa
  naraz w klubie i w reprezentacji (z innym numerem), a `players.team_id` mieści jedną drużynę — nocny sync kadr
  nadpisywał ją tą, którą przerobił ostatnią, i w przerwie na kadry Yamal „wyprowadził się” z Barcelony do Hiszpanii
  (2026-10-13). Kadra meczu (`fixtureSquads`) czyta `squad_members`, **dopóki drużyna nie ma składu meczowego**;
  od ogłoszenia składu jej kandydatami jest wyłącznie skład (wyjściowa jedenastka i ławka, 2026-11-13, `decyzje.md`).
  Picker rozgrywek
  (`competitionPlayers`) i rankingi (`/leaders`) numer z kadry drużyny, w której gra w tych rozgrywkach (klub albo
  reprezentacja; 2026-10-17). Gdy kadra tej drużyny go nie ma (wypadł z ostatniego powołania, odszedł w trakcie
  sezonu), numer to ten z **jego ostatniego składu meczowego w tej drużynie** (`fixture_lineup_players`,
  2026-10-21 — Porro na mundialu grał z 12, a kadra Hiszpanii z października go nie ma); `players.team_id` zostaje tylko
  dla zgodności wstecz przy wdrożeniu. **Od 2026-11-11 (D-9) nikt go nie czyta:** typy gracza (`playerRefs`) biorą
  klub z wierszy `player_statistics` bieżącego sezonu tych rozgrywek, jak picker; bez nich strój jest `null`. Sync kadry usuwa z niej graczy, których dostawca już nie podaje, ale pusta
  odpowiedź niczego nie kasuje (brak danych ≠ drużyna bez piłkarzy).
- **`V13` (football)** — wyrównanie starych wierszy `fixture_statistics` do `countOf`: `null` w licznikach
  staje się `0`, ale tylko w wierszach, w których dostawca podał cokolwiek (wiersz z samymi `null` to brak
  bloku, nie zera). Sama zmiana danych, schemat bez zmian, więc zgodna wstecz.
- **`V14` (football)** — `head_to_head_pairs` (para drużyn w kolejności `low < high`, wspólna dla A–B i B–A,
  z `synced_at`) i `head_to_head_matches` (wcześniejsze mecze pary od dostawcy, §10: snapshot rozgrywek
  i wyniku, bez FK do `fixtures`, bo to zwykle mecze spoza naszej bazy). Nowe tabele, więc zgodna wstecz.
- **`V15` (football)** — `head_to_head_matches.league_logo` (logo rozgrywek do `RecentMatch.competitionLogo`),
  wypełnione dla istniejących wierszy z `leagues`, gdy rozgrywki u nas są. Reszta dostaje logo przy
  odświeżeniu pary (najdalej po 7 dniach). Nowa nullowalna kolumna, więc zgodna wstecz.
- **`V16` (ranks)** — `idx_rank_days_latest` pod „wczorajsze pozycje” w tabeli rangi
  (`PlayerRankSeasonRepository.previousPositionsOfEveryone`/`…InCircle`): bez niego `DISTINCT ON (user_id)` sortował cały `rank_days`
  na dysku przy każdym wejściu na tabelę (audyt 2026-10, 1.1). ⚠️ **Plan ogólny przygotowanego zapytania
  indeksu nie użyje**, bo nie zna daty i zaniża liczbę wierszy, więc wybiera Seq Scan i sort na dysku
  (pomiar 2026-10-14: 160 ms zamiast 32 ms). Dlatego `RankLadderService.ladder` zaczyna transakcję od
  `planWithActualValues()` (`set_config('plan_cache_mode', 'force_custom_plan', true)`, tylko do końca tej
  transakcji). Od 2026-10-29 zapytań „wczorajszej pozycji” nie ma (ruchu w rankingach nie liczymy,
  `decyzje.md`), więc indeks i `planWithActualValues()` straciły pierwotny powód; zostały, bo ich
  usunięcie wymaga osobnego pomiaru tabeli rangi.
- **`V17` (football), `V18` (groups)** — usunięte indeksy będące prefiksem unikatu na tej samej tabeli
  (`idx_seasons_league`, `idx_fixture_lineups_fixture`, `idx_fixture_lineup_players_lineup`,
  `idx_fixture_statistics_fixture`, `idx_group_members_group`, `idx_group_leagues_group`). Zapytania obsługuje
  unikat zaczynający się od tej samej kolumny. Trzech dużych indeksów `user_predictions`/`player_rank_seasons` bez
  użycia na pomiarze audytu **nie** usunięto: produkcja ma za mało danych, żeby `idx_scan` coś mówił (2026-10-14).
- **`V19` (football)** — `fixtures.details_backfilled_at` (dociąganie szczegółów zakończonych meczów, §10).
- **`V20` (football)** — kolory stroju z meczu w `fixture_lineups` (`*_color` jako `#RRGGBB`, `kit_checked_at`, §10).
- **`V21` (football)** — `team_season_kits`: domyślne stroje drużyny w sezonie, wiersz na `(team_id, season_year, kit)`,
  `kit` = `HOME`/`AWAY`, po trzy kolory (`primary`, `secondary`, `number`) dla zawodnika z pola i bramkarza.
  Hex **w formacie API-Football**: 6 znaków, małe litery, bez `#` (decyzja usera 2026-10-17), pilnowany przez `CHECK`;
  każdy kolor może być `null` osobno. Wypełnia go `data/team-kits/load-team-kits.sh` z `team-season-kits.csv`.
  **Źródło: wyłącznie spoza API-Football** (decyzja usera 2026-10-20). Wcześniej strój domyślny brał najczęstszy
  zestaw ze składów API (`export-team-kits.sql`, usunięty), ale API podaje zwykle jednolity strój (Barcelona cała
  granatowa, bez bordo), a kolory meczu i tak przychodzą ze składem. Dziś CSV od zera buduje
  `build-team-kits.py`: listę drużyn bierze z samego CSV (nowa drużyna = wiersz z `team_api_id` i `team_name`),
  artykuł znajduje `research-wikipedia.py` (złe dopasowania poprawia `wikipedia-overrides.json`), a kolory czyta
  z obrazka `pattern_b1`/`pattern_b2` infoboksu (pełny rysunek koszulki, 1 = dom, 2 = wyjazd, sezon 2026–27;
  pomija pas tła nad ramionami). Podobne piksele łączy (sRGB < 0,18): `primary` to największy obszar, `secondary`
  obszar ≥ 15 % koszulki wyraźnie inny od niego i niebędący cieniem tego samego odcienia, inaczej równy `primary`.
  Bez obrazka: `body`, a `leftarm` jako drugi kolor. Bramkarza bierze z szablonów „Goalkeeper” w artykule sezonu
  (`2026–27 …` albo `2026 …` dla lig kalendarzowych, tytuł klubu także bez dopisku w nawiasie; pierwszy = dom,
  drugi = wyjazd). Resztę wpisuje się do `kit-overrides.csv` ze źródłem — każde pole osobno, puste nie nadpisuje,
  a nowy `primary` czyści pochodne pola strony — i skrypt nakłada je na końcu. Źródła overrides: zdjęcia produktów
  z oficjalnych sklepów klubów, footballkitarchive.com, footyheadlines.com i Fanatics (kolory liczone z pikseli,
  więc przybliżone), a numer — z pleców, inaczej w kolorze sponsora z przodu; `user` = poprawka usera (ma ostatnie
  słowo, bo jest później w pliku). Bramkarz: GK 1 do domowego, GK 2 do wyjazdowego; drużyna z jednym strojem
  bramkarza dostaje go w obu. **Numer bez źródła** to `0d0d0f` albo `fafafa` (kolory z #67): wygrywa ten
  o większej średniej logarytmów kontrastu z `primary` i `secondary` **po równo 50/50**, bo grafika meczu maluje
  pół koszulki jednym kolorem, pół drugim (decyzja usera 2026-10-20). Wszystkie wiersze mają sezon 2026.
  `load-team-kits.sh` **podmienia tabelę w całości** (kasuje i wstawia w jednej transakcji), żeby nie zostały
  stare kolory z API. Raport: `%TEMP%/fiply-kit-research/team-kits-report.tsv`. Stan 2026-10-21: 367 drużyn,
  734 stroje, każdy z kolorami z pola i bramkarza; załadowane na prod.
  **Czyta `TeamKits`** (#67): kolory meczu z `fixture_lineups` wygrywają, a brakujące
  pola uzupełnia strój domyślny strony meczu (gospodarz `HOME`, gość `AWAY`; strona bez wiersza bierze drugą),
  z sezonu meczu, a bez niego z najnowszego; numer bez źródła serwer dobiera tak samo (`#0D0D0F`/`#FAFAFA`). Trafia do `TeamLineup.kit` (też przed składami),
  `PlayerCandidate.kit` (kadra meczu: strój tego meczu; picker rozgrywek: domowy) i `PlayerLeader.kit` (domowy).
- **`V22` (ranks)** — `idx_player_rank_seasons_standing` zamiast `idx_player_rank_seasons_ladder`: indeks
  w **dokładnej kolejności tabeli rangi**, zapisanej jako wyrażenia rosnące (`-tier_index`, `-pasek albo liczba
  rozliczonych`, `-coalesce(accuracy, -Infinity)`, `user_id`) z `INCLUDE` kolumn strony. Dzięki temu
  `PlayerRankSeasonRepository` nie numeruje całego sezonu `row_number()` przy każdym wejściu: strona to
  `offset/limit` po indeksie, pozycja oglądającego to `count(*)` wierszy przed nim (porównanie wierszy `(…) < (…)`),
  a `placeInTier` = pozycja − liczba graczy w wyższych dywizjach (`tierSizes`). ⚠️ **Wyrażenia w zapytaniach
  (`STANDING_KEY_OF_S`/`…_V`, `SEASON`) muszą być identyczne z indeksem** — inaczej Postgres wraca do sortowania
  całej tabeli, a wynik wygląda tak samo. Pomiar: `docs/raporty/obciazenie-2026-10.md`, „Tabela rangi z indeksu”.
- **`V23` (football)** — `team_form_syncs` (drużyna i `synced_at`) i `team_form_matches` (ostatnie mecze drużyny
  od dostawcy do zakładki „Forma”, §10). Jak `head_to_head_matches`: snapshot rozgrywek i wyniku bez FK do `fixtures`,
  a do tego **nazwa i herb obu drużyn**, bo przeciwnika zwykle nie ma w `teams`. Ten sam mecz może leżeć u obu
  drużyn, więc unikalność to `(sync_id, fixture_api_id)`. Nowe tabele, więc zgodna wstecz.
- **`V25` (football)** — liczniki `fixture_statistics` pominięte przez dostawcę stają się `0` w wierszach z podaniami
  (reguła „brak samego wpisu” niżej). **`V26` (football)** — etap `ROUND_OF_32` w `season_team_results` sezonu
  z fazą ligową staje się `PLAY_OFF` (`docs/agent/decyzje.md`). Obie zmieniają tylko dane, więc zgodne wstecz.
- **`V27` (football)** — `bracket_paths`: ścieżka drabinki z losowania wpisana przez admina, jedna runda na sezon,
  pary w kolejności drabinki (`position`) po `apiId` obu drużyn (#98, `docs/agent/decyzje.md`). Nowa tabela,
  więc zgodna wstecz.
- **`V31` (groups)** — `group_members.share_token`: token udostępniającego w linku zaproszenia (`?from=`,
  `docs/agent/decyzje.md`). Domyślna wartość jest losowa dla każdego wiersza, więc obecni członkowie dostają
  token od razu, a stara wersja aplikacji przy blue/green dalej wstawia członków bez tej kolumny. Zgodna wstecz.

⚠️ **Produkcja działa od 2026-10-12, więc każda zmiana schematu to nowy plik na końcu** (`V12` i dalej) —
Flyway sprawdza sumy kontrolne i edycja wdrożonej migracji wywraca start backendu na prod. Nazwa pliku
mówi, czyje tabele zmienia (`V16__ranks_…`); zmiana dotykająca dwóch modułów to dwa pliki. Do 2026-10-12
obowiązywał tryb „jeden plik na moduł, edycja w miejscu” — stąd `V1`–`V9`.

**Planowane, tabel NIE MA** (nie zakładaj, że istnieją): `Country`, `Venue`, `Odds`,
`Bookmaker`, `Injury`, `Transfer`, `TeamStatistics`, `Achievement`, `UserAchievement`,
`UserFavorite{Team,League,Player}`, `Notification`, `CurrencyTransaction`.

**`season_markets` NIE ISTNIEJE i nie powinno** (decyzja 2026-08-01). Rynek sezonowy nie ma
własnego stanu do przechowania: *które* rynki istnieją mówi enum `SeasonMarketType`,
*czy* są dostępne wynika z **kształtu sezonu** (`SeasonInfo`: `singleTable`, `relegationZone`,
`knockout`, `decidedByFinal`) — 6 rynków w lidze (mistrz i spadkowicz, **bez drugiego miejsca**),
6 w pucharze (finał wyłania zwycięzcę i drugie miejsce, ale nikogo nie degraduje), 4 w fazie
grupowej (rank restartuje się w każdej grupie), 8 w rozgrywce z fazą ligową (§11, 2026-09-06),
*deadline* liczy się **per rynek** z tego samego kształtu, a *status* z deadline'u. Persystujemy
wyłącznie **rozstrzygnięcie** — `season_market_results`. Tabela rynków byłaby stanem, który
trzeba seedować i pilnować, żeby nie rozjechał się z enumem.

Kluczowe decyzje modelowe:
- **Season należy do League** → `Standing`/`PlayerStatistics` NIE mają `leagueId`
  (liga wynika z sezonu).
- **`Player.teamId` = denormalizowany „obecny klub"** (nullable). Historia przez
  `PlayerStatistics(season, team)`. `PlayerTeamSeason` to opcja post-MVP.
- **`teams` NIE ma FK do ligi** (drużyna gra w wielu rozgrywkach). Skład rozgrywek
  wyprowadzamy z `fixtures` bieżącego sezonu — działa też dla pucharów bez tabeli.
- **Referencje między modułami po `apiId` football**, nie po naszych UUID-ach:
  `user_predictions.fixture_api_id`, `group_leagues.league_api_id`, ścieżki REST.
  Zero cross-module FK (§2a.1).
- **Sezon identyfikujemy parą `(league_api_id, season_year)`, nie „season apiId"**
  (korekta 2026-08-01). API-Football **nie ma identyfikatorów sezonów** — sezon to
  `(liga, rok)`, i tak też wygląda nasza tabela `seasons` (`UNIQUE(league_id, year)`).
  Pierwotna kolumna `user_predictions.season_api_id` była projektowana zawczasu i nie miała
  czym się wypełnić: jedna wartość na ligę kolidowałaby między latami w partial unique.
  Nie sięgaj po `seasons.id` — to wewnętrzny surogat modułu `football`.
- **Predykcja nie ma kolumny statusu** — stan jest pochodny: saved = wiersz istnieje,
  locked = `now ≥ kickoff`, resolved/void = kolumny `result`/`outcome`.

---

## 6. Warstwa danych — konwencje

- Schemat robi **Flyway** (`db/migration`), nie Hibernate.
- **Wdrożonych migracji NIE edytujemy** (od pierwszego deployu, 2026-10-12; produkcja ma dane, a Flyway
  sprawdza sumy kontrolne). Każda zmiana schematu to nowy plik na końcu, nazwany modułem, zgodny wstecz.
  Do 2026-10-12 migracje edytowano w miejscu (decyzja 2026-07-28), stąd `V2`–`V9` z wieloma zmianami
  w historii; lokalna baza sprzed tej daty wymaga jednorazowo `docker compose down -v` (nigdy na serwerze).
- **Pieniądze/kursy = `NUMERIC` w SQL i `BigDecimal` w Javie.** Nigdy `float`/`double`
  (`oddSnapshot`, `odd`, `currency`, `amount`). `Transfer.fee` to `String`
  (API zwraca też „free"/„loan"/„undisclosed").
- **FK ≠ UNIQUE.** Pamiętaj o composite unique, inaczej sync zrobi duplikaty:
  - `Season(leagueId, year)`
  - `Standing(seasonId, teamId)`, `TeamStatistics(seasonId, teamId)`
  - `PlayerStatistics(seasonId, teamId, playerId)`
  - `FixtureStatistic(fixtureId, teamId)`, `FixtureLineup(fixtureId, teamId)`
  - `Odds(fixtureId, bookmakerId, market, value)`
  - `GroupMember(groupId, userId)`, `GroupLeague(groupId, leagueApiId)`
  - `UserAchievement(userId, achievementId)`, `UserFavorite*(userId, X)`
  - `UserIdentity(provider, subject)`
  - `apiId` UNIQUE na encjach z API
- **`user_predictions` — partial unique indexes** (nazwy kolumn dokładnie takie, `season_api_id`
  **nie istnieje** — patrz korekta w §4):
  - `uq_user_predictions_fixture (user_id, fixture_api_id, bet_type) WHERE fixture_api_id IS NOT NULL`
  - `uq_user_predictions_season (user_id, league_api_id, season_year, market_type) WHERE market_type IS NOT NULL`
  - CHECK `ck_user_predictions_scope`: `scope='MATCH'` ⇒ `fixture_api_id`, `fixture_league_api_id`,
    `kickoff_at` i `bet_type` NOT NULL, a `league_api_id`/`season_year`/`market_type` NULL;
    `'SEASON'` odwrotnie.
- **`fixture_league_api_id` to celowa denormalizacja, osobna od `league_api_id`** (2026-08-30).
  Statystyki profilu grupują typy meczowe po rozgrywkach, a `predictions` nie może joinować do
  `fixtures` (§2a.1). Wcześniej robił to `IN` ze **wszystkimi** kiedykolwiek obstawionymi meczami —
  pełny skan i twardy limit 65 535 parametrów Postgresa. Liga meczu **nigdy się nie zmienia**, więc
  snapshot przy zapisie nie ma jak się zestarzeć i nie potrzebuje zdarzenia synchronizującego.
  Osobna kolumna, a nie `league_api_id`, bo tamta należy do zakresu `SEASON` i CHECK trzyma je
  rozłącznie — jedna kolumna na dwie role zamazałaby, który wiersz jest typem sezonowym.
- **`kickoff_at` to drugi taki snapshot, ale ZMIENNY — i dlatego ma zdarzenie** (2026-08-30).
  Historia typów stronicuje się kluczem `(kickoff_at, fixture_api_id)`, a klucz sortowania musi leżeć
  w module, który stronicuje; wcześniej `history()` wrzucał **wszystkie** kiedykolwiek obstawione
  mecze do jednego `IN`, na każdej stronie. Mecze się przekładają, więc sam snapshot by się zestarzał
  i ustawił typ w historii w złym miejscu. Utrzymuje go `FixtureRescheduledEvent`: `FixtureSyncWriter`
  publikuje je, gdy `upsertFixture` zmienił godzinę, a `FixtureScheduleListener` dociąga aktualny
  termin **przez port** (nie z treści zdarzenia) i przepisuje go na wszystkie typy tego meczu —
  zapis wartości bezwzględnej, więc duplikat dostawy i zamieniona kolejność nic nie psują (§2a.4).
  **Dokładając kolumnę tego rodzaju, sprawdź najpierw, czy źródło jest niezmienne**: jeśli tak,
  wystarczy snapshot przy zapisie; jeśli nie, snapshot **bez** zdarzenia jest długiem, nie
  optymalizacją.
- Indeksy na wszystkich FK używanych w joinach/filtrach.
- **Kolumny statystyk są NULLOWALNE.** Brak danej to `null`, nie `0` — front ma ukryć
  wiersz, a nie pokazać fałszywe zero. Dotyczy też `player_statistics` (naprawione 2026-08-23;
  wcześniej kolumny były `NOT NULL`, a sync wstawiał zera za dostawcę, więc zawodnik z pola
  raportował „0 obron" tak samo jak bramkarz, który faktycznie nie obronił nic).
  **Wyjątek: `clean_sheets` zostaje `NOT NULL DEFAULT 0`** — tej liczby nie dostajemy od dostawcy,
  tylko liczymy ją sami ze składów (§3.10 `docs/todo.md`), więc zero jest tu zmierzonym faktem.
  **Wyjątek: liczniki w `fixture_statistics`** (strzały, obrony, rożne, faule, spalone, kartki, podania;
  2026-10-13). Dostawca dla drużyny zawsze przysyła pełną listę typów, a dla zdarzenia, które jeszcze
  nie zaszło, wpisuje `null` zamiast `0`, i to niekonsekwentnie: żółte kartki przychodziły zawsze jako
  liczba, czerwone w 26 z 70 wierszy jako `null`. Aplikacja pokazywała obok siebie „0” i „-” dla tej samej
  sytuacji. `StatisticValues.countOf` zamienia więc **wpis obecny z wartością `null`** na `0`; brak bloku
  daje `null`. **Brak samego wpisu** (2026-10-23): dostawca pomija typ, którego nie ma żadna drużyna —
  spalone 0:0 w ~3% meczów, a na żywo na początku meczu większość liczników. W meczu prowadzonym w pełni
  (blok ma „Total passes”) brakujący licznik to więc `0`; bez podań (eliminacje LM mają strzały, ale nie
  mają obron, fauli ani podań) brak zostaje `null`. Stare wiersze wyrównuje `V25`.
  **Mecz „ze strzałami”** (2026-10-24, K142 aplikacji): blok bez podań, ale z „Total Shots” to poziom
  podstawowy — dostawca liczy w nim strzały, rożne, spalone i kartki i tak samo pomija te, których nikt
  nie ma (prod LM 26/27: spalone w 22 ze ~100 takich wierszy, kartki w każdym). Brak tych liczników to
  więc `0`, a faule, obrony i podania zostają `null`. Bez strzałów i bez podań brak zostaje `null`.
  Decyduje **blok meczu, nie liga**: w tym samym sezonie LM faza ligowa ma faule, a eliminacje nie.
  Stare wiersze wyrównuje `V28`. Posiadanie i xG zostają przy `intOf`/`decimalOf` — to nie
  liczniki. `player_statistics` tej zmiany **nie** dostały: tam `null` odróżnia zawodnika z pola od
  bramkarza z zerem obron.
  Ta sama zasada rozdziela dwa źródła `PlayerCandidate`: kandydaci z kadry meczu liczeni
  z **naszych** `fixture_events` mają realne zera, kandydaci ligowi z danych dostawcy mają `null`.
  ⚠️ **Czyste konto liczy się z pełnego meczu (`goals`), NIE z 90 minut (`fulltime`) — i to jest
  celowe** (sprawdzone 2026-09-13). `countCleanSheets` jest jedynym miejscem, które świadomie nie
  stosuje reguły „90 minut" z §5, bo tamta reguła dotyczy **rozliczania zakładów**, a czyste konto
  jest statystyką piłkarską: bramkarz, który wpuścił w dogrywce, nie zachował czystego konta
  i żaden serwis wyników nie napisze inaczej. Przejście na `fulltime` rozjechałoby naszą koronę
  czystych kont z całym światem. **Nie „ujednolicaj" tego z §5** — wygląda na niespójność, a nie jest.
- `groups` to **poprawna** nazwa tabeli w Postgresie (`GROUP` jest zarezerwowane, `GROUPS` nie).

**Cache odczytów katalogu (2026-08-30).** Publiczny katalog jest jedynym miejscem z cache'em:
składy meczu, ustawienia, statystyki, forma, liderzy i tabela idą przez Redis z TTL
`app.cache.catalog-ttl` (**60 s**). Szczyt ruchu wypada godzinę przed gwizdkiem i te odczyty
liczą agregaty od zera, a token do nich nie jest potrzebny, więc origin dostaje pełne uderzenie.
Cztery rzeczy trzymają to przy zdrowiu:

- **TTL zostaje krótki.** Dłuższy pokazuje nieaktualny skład albo tabelę komuś, kto właśnie
  obstawia — a to jest dokładnie moment, w którym te ekrany się ogląda.
- **Detal meczu i oś czasu NIE są cache'owane celowo** — niosą wynik na żywo, a minuta opóźnienia
  po pushu „GOL!" to ekran kłamiący użytkownikowi, którego sami tam wysłaliśmy. Są też tanie.
- **Krawędź cache'uje dokładnie to, co origin.** Klient nie wysyła tokenu na katalog (decyzja usera
  2026-08-30), więc te sześć odczytów wychodzi z `Cache-Control: public, max-age=<TTL>` — z **tej
  samej** właściwości, żeby obie warstwy nie mogły się rozjechać. Nagłówek nadaje `EdgeCacheAdvice`
  po adnotacji `@EdgeCached` na metodzie, **nie po liście ścieżek**: lista odtworzyłaby pułapkę
  matcherów z §7 w drugim miejscu. Z tego samego powodu advice **nie ma `assignableTypes`** — lista
  kontrolerów byłaby drugą listą do zapomnienia, po której nowa adnotacja po cichu nic by nie
  robiła, a `supports()` i tak przepuszcza wyłącznie metody z adnotacją. `ResponseBodyAdvice`,
  a nie interceptor — `@RestController`
  commituje ciało przed `postHandle`, więc jedyny moment na nagłówek to `preHandle`, a ten otagowałby
  też odpowiedź błędu i kazał krawędzi trzymać 404 przez minutę. Spring Security dopisuje `no-store`
  domyślnie, ale **wycofuje się w całości**, gdy `Cache-Control` już jest; dlatego pilnuje tego test
  przez pełny łańcuch filtrów (`CatalogCacheHeadersTest`), a nie sam kontroler.
- **Lista meczów dnia i kalendarz miesiąca mają osobny, krótszy TTL** (2026-10-14,
  `app.cache.fixture-list-ttl`, **15 s**, cache `catalog-fixture-day` i `catalog-fixture-month`, klucz
  `dzień:strefa`). Odpowiedź jest wspólna dla wszystkich graczy w strefie, a aplikacja odpytuje ją co
  30 s. W teście obciążeniowym była to największa pozycja czasu bazy (46%, `docs/raporty/obciazenie-2026-10.md`,
  C4). Lista niesie wynik na żywo, więc TTL jest krótszy niż odświeżanie aplikacji; wynik i tak
  przychodzi z API-Football co minutę. To, co zależy od gracza (moje grupy, moje typy), dokłada
  `predictions` już po odczycie z cache. Krawędź tych list nie cache'uje, bo endpointy wymagają tokenu.
- **Lista rozgrywek (`competitions()`) ma cache `catalog-competitions`** (audyt 2026-11, C2) z domyślnym TTL
  katalogu, jeden klucz dla wszystkich. Bez niego każde wejście na ekran rozgrywek i profil liczyły sześć
  zapytań, dwa po wszystkich meczach bieżących sezonów. Flaga `hasKnockout` wychodzi z nazw rund,
  które i tak czyta `findRoundTallies`.
- **W testach cache jest wyłączony** (`spring.cache.type=none` w `@IntegrationTest`). Włączony
  sprawia, że testy zaczynają widzieć nawzajem swoje wyniki i psują się zależnie od kolejności.

Wartości serializujemy **typowanym** `JacksonJsonRedisSerializer` per cache (`FootballCacheConfig`),
nie serializatorem generycznym: domyślne typowanie zapisuje do Redisa nazwy klas i wywraca się na
niemodyfikowalnych kolekcjach z `List.of`. Sprawdza to `CatalogCacheTest` — **przez skonfigurowaną
parę serializacyjną, nie przez zapis i odczyt z Redisa**. Wariant z prawdziwym round-tripem był
niestabilny w pełnym zestawie (przechodził solo, w suicie gubił losowy podzbiór wpisów) i badał
głównie Springa; para serializacyjna bada dokładnie to, co możemy zepsuć sami.

---


# Zgodność kontraktu aplikacja ↔ backend — październik 2026

**Porównane wersje:**

- backend: `master` `5368581`, kontrakt wygenerowany testem `OpenApiDocumentExportTest` do `build/openapi.json`;
- aplikacja: `fiply-app` `main` `d78a00d`, migawka `api/openapi.json` i wygenerowane z niej `lib/api/schema.d.ts`.

Kodu produkcyjnego żadnego z repozytoriów nie zmieniałem.

**Metoda:**

1. **Dryf kontraktu.** Porównałem strukturalnie migawkę aplikacji z aktualnym kontraktem: ścieżki, metody,
   parametry, treści żądań i odpowiedzi oraz każde pole każdego schematu.
2. **Wywołania.** Kompilator TypeScript (API kompilatora na kopii repo, `tsc --noEmit` czysty, 0 błędów) wyszukał
   każde `api.GET/POST/PUT/DELETE` z miejscem wywołania i parametrami.
3. **Użycie pól.** Ten sam kompilator wyszukał każdy dostęp do pola — `obiekt.pole`, destrukturyzację, literał
   w żądaniu, spread — którego deklaracja leży w `lib/api/schema.d.ts`. Każde trafienie przypisałem do
   `Schemat.pole`.
   - To dokładniejsze niż grep, bo `id` czy `name` są wszędzie.
   - Próbki zweryfikowałem grepem: każde „nieczytane” pole, które grep znalazł, okazało się innym schematem albo
     komentarzem.
   - Użycie liczę **per schemat**. Schemat wspólny dla kilku endpointów (np. `RankView` dla `/api/me/rank` i
     `/api/users/{userId}/rank`) ma jedną listę pól czytanych.
4. **Obsługa błędów i stref.** Porównałem kody i `reason` z kontraktu z kodem aplikacji. Sprawdziłem też zgodność
   z `BACKEND-NEEDS.md`, `DO-ZROBIENIA.md` (aplikacja) i `docs/DO-USTAWIENIA.md` (backend).

**FAKT** = sprawdzone w kodzie albo kontrakcie. **PRZYPUSZCZENIE** = wniosek do potwierdzenia.

## W skrócie

| co | wynik |
|---|---|
| Dryf migawki aplikacji względem backendu | **1 pole**: `RecentMatch.competitionLogo` (jest w backendzie, nie ma w migawce) + opis `HeadToHead` |
| Operacje w kontrakcie | 89 (81 ścieżek) |
| Operacje wołane przez aplikację | 65 (71 miejsc wywołania) |
| Operacje niewołane | 24: 2 admina, 1 link z maila w przeglądarce, 2 świadomie usunięte z aplikacji, 13 czeka na ekran, 6 zastąpionych albo bez odbiorcy; do tego wariant `GET /api/leaderboard` bez `groupId` |
| Endpointy, które aplikacja woła, a których nie ma | **0** — typy z kontraktu, kompilacja czysta |
| Pola odpowiedzi (ścieżki, z zagnieżdżonymi) na wołanych endpointach | 936, z tego **186 nieczytanych** |
| Pola, których aplikacja oczekuje, a backend nie wysyła | **0 na poziomie typów**; problem jest w nullowalności (niżej) |
| `zone` | wysyłane wszędzie, gdzie backend je przyjmuje (3 z 3) |
| `ProblemDetail.reason`, 401, 409, 429 | obsłużone; dwie drobne uwagi |

Najważniejsze, w kolejności wagi:

1. **Kontrakt nie mówi, które pola są wymagane, a które mogą być `null`** (0 z 627 pól `nullable`, 10 `required`).
   W aplikacji każde pole jest więc `T | undefined`, a przychodzi `null`. Dziś nie psuje to nic, bo aplikacja
   konsekwentnie porównuje przez `!= null` i `??`, ale typy kłamią. To zadanie backendu (B1).
2. **Aplikacja nie rejestruje urządzenia do pushy** — `PUT /api/me/devices` nie jest wołane, w `package.json`
   nie ma biblioteki powiadomień. Żaden z 15 pushy serwera do nikogo nie dotrze. To świadomie `[LATER]`
   (potrzeba 186), ale ekran przełączników pushy już jest.
3. **Ranking punktowy na Redisie nie ma odbiorcy w aplikacji.** `GET /api/leaderboard` bez `groupId` (globalny i
   `scope=FRIENDS`) nie jest wołany; zakładka Ranking i jej „Znajomi” jadą na `/api/leaderboard/ladder`.
   Do decyzji produktowej (B3).
4. **Dokumentacja po stronie aplikacji jest w kilku miejscach nieaktualna względem serwera.** Na przykład K8, K55,
   K74, K75, K80 i decyzja 6 w `BACKEND-NEEDS.md` i `DO-ZROBIENIA.md` (A5).

---

## Do zrobienia w aplikacji (dla Patryka)

Kolejność: najpierw to, co zmienia zachowanie, potem dokumenty.

**A1. „Jak działa ranga” — liczby z serwera, nie z kodu** (potrzeba 157) — FAKT

- `components/RankCard.tsx:269`: tekst `50 typów` zamienić na `RankView.windowSize` z `GET /api/me/rank`. Pole już
  przychodzi i dziś nie jest czytane.
- `components/RankCard.tsx:279` i `lib/rankLadder.ts:33` (`FIRST_RANK_BETS = 15`): próg pierwszej rangi brać
  z `RankView.progress.target`, póki gracz jest bez rangi.
  - Komentarz w `lib/rankLadder.ts:28-32` sam mówi, że to literał do czasu przepisania okna.
  - Po przepisaniu zmiana `rank.window-size` albo `rank.min-predictions` na serwerze nie rozjedzie się z tekstem.

**A2. Zapis typu meczowego — ponowić raz po `CONCURRENT_UPDATE`** — FAKT

- `lib/matchPrediction.ts:109`: 409 z `reason` `CONCURRENT_UPDATE` kończy się dziś tekstem 15 („Coś poszło nie tak”).
- Kontrakt `PUT /api/fixtures/{fixtureId}/prediction` mówi wprost: *„two saves raced and this one should be
  retried”*. Wystarczy jedno automatyczne ponowienie tej samej mutacji przed pokazaniem Snackbara.
- Zdarza się przy dwóch szybkich zapisach z tego samego telefonu (np. podwójne tapnięcie).

**A3. Odświeżyć migawkę kontraktu** — FAKT

- `api/openapi.json` i `lib/api/schema.d.ts` (`npm run api:types`) — czynność człowieka według `CLAUDE.md`.
- Jedyna różnica to nowe pole `RecentMatch.competitionLogo`: logo rozgrywek przy każdym meczu w zakładce
  Forma (`GET /api/fixtures/{id}/form`: `home.recentMatches`, `away.recentMatches`, `headToHead.matches`).
- Po odświeżeniu można je pokazać w wierszach formy w `app/(tabs)/typy/[matchId].tsx` (sekcja Forma).
  Bez odświeżenia nic się nie psuje.

**A4. Rejestracja urządzenia do pushy, kiedy przyjdzie jej kolej** (potrzeba 186, `[LATER]`) — FAKT, że dziś
jej nie ma.

- **Po zalogowaniu i przy każdej zmianie tokenu:** `PUT /api/me/devices` z `RegisterDeviceRequest.token` i
  `platform`.
- **Przy wylogowaniu:** `DELETE /api/me/devices` (body `UnregisterDeviceRequest.token`), **przed** `POST
  /api/auth/logout`. Potrzeba 1071 to opisuje. Usunięcie konta wyrejestrowuje urządzenia samo.
- **Teksty pushy są lokalizowane na telefonie.** Serwer wysyła klucze (`title_loc_key`/`loc-key` + argumenty),
  nie gotowe zdania (`FcmPushSender.java`). Aplikacja potrzebuje natywnych zasobów tekstowych (Android
  `strings.xml`, iOS `Localizable.strings`) dla 15 kluczy:
  - `push.kickoff.title/.body`;
  - `push.goal.title/.body`;
  - `push.postponed.title/.body`;
  - `push.settled.won.title/.body`, `push.settled.lost.title/.body`, `push.settled.void.title/.body`;
  - `push.friend.invited.title/.body`, `push.friend.accepted.title/.body`;
  - `push.group.joined.title/.body`.
  Bez nich telefon pokaże surowy klucz.
  - PRZYPUSZCZENIE do sprawdzenia przy wdrożeniu: Android może nie odnaleźć zasobu o nazwie z kropkami. Jeśli
    tak, backend zmieni klucze na podkreślniki (B6).
- **Pole `data.type` do nawigacji po tapnięciu:**
  - `KICKED_OFF`, `SCORE_CHANGED`, `FIXTURE_SETTLED`, `FIXTURE_POSTPONED` (z `fixtureId`);
  - `FRIEND_INVITED`, `FRIEND_ACCEPTED`;
  - `GROUP_JOINED`.

**A5. Nieaktualne zapisy w dokumentach aplikacji** — FAKT, sprawdzone w kodzie backendu

| plik:linia | zapis | stan na serwerze |
|---|---|---|
| `BACKEND-NEEDS.md:9` i `DO-ZROBIENIA.md:18` | K8: typy przełożonego meczu wstrzymane, push „Mecz przełożony” | **zrobione** — `held_at` zamiast `VOID`, push `push.postponed.*` z `data.type = FIXTURE_POSTPONED` |
| `BACKEND-NEEDS.md:14`, `DO-ZROBIENIA.md:25`, potrzeba 242 (`BACKEND-NEEDS.md:1358`, „przeczy decyzji 85”) | K75: turniej reprezentacji podpisany rokiem | **zrobione** — `SeasonLabels.java:14-18`: sezon w jednym roku to sam rok („2026”), dwie liczby tylko przez Nowy Rok |
| `DO-ZROBIENIA.md:20` | K55: „Karol pisze, że jest, a kontrakt go nie ma” | **w kontrakcie i w aplikacji** (`lib/dayFixtures.ts`, `app/(tabs)/typy/index.tsx:887`) |
| `DO-ZROBIENIA.md:21-22` | K74: usunąć przełącznik `achievements`, dodać push A | **zrobione** — `NotificationSettingsView.groups`, push `push.group.joined.*`; aplikacja już tego używa |
| `DO-ZROBIENIA.md:26`, potrzeba 152 („przeczy decyzji 46”) | K80: profil obcego gracza zamiast 404 | **zrobione** — `GET /api/users/{userId}/rank` i `/stats`: 404 tylko dla konta nieistniejącego albo usuniętego |
| `DO-ZROBIENIA.md:27-29` | decyzje 22, 87, 70 | **zrobione** — `previousSeason` przy kandydatach, `betsTotal` liczy rynki zamknięte, usunięte konto znika z rankingów (opis `DELETE /api/me/account`) |
| `BACKEND-NEEDS.md:287` (decyzja 6) | „Po »Przerwij« aplikacja woła `DELETE /api/me/account/sign-up` … »Twoje dane nie zostaną zapisane« jest prawdziwy” | **aplikacja świadomie tego nie robi** (`lib/auth.ts:340-354`), a tekst okna brzmi dziś „Zakładanie konta dokończysz przy kolejnym logowaniu” (`app/(auth)/index.tsx:205-207`). Kod i tekst są spójne; decyzja 6 jest nieaktualna. Serwer sam kasuje porzucone rejestracje po 30 dniach (`app.account.abandoned-sign-up-ttl`). |
| potrzeba 239, linia „Kontrakt:” (`BACKEND-NEEDS.md:1350`) | `GET /api/users/{userId}/predictions` i `…/predictions/compare/{userId}` | aplikacja używa `GET /api/me/compare/{userId}/fixtures` (`lib/memberPredictions.ts:172`), zbudowanego 2026-10-12 jako zamiennik; linia wskazuje stare endpointy |

- `DO-ZROBIENIA.md:30` (decyzje 12, 21, 23: opisy zapisu typów sezonowych w kontrakcie) — nie weryfikowałem treści
  opisów.

**A6. Dane, które serwer już wysyła, a ekran mógłby pokazać** — FAKT co do pól, decyzja co do projektu

| pole | gdzie się przyda | uwaga |
|---|---|---|
| `FixtureLineups.availableFrom` | stan pusty składów („pojawią się ok. HH:MM”) | dziś stały tekst |
| `RankSeasonResult.peakTier` | „Poprzednie sezony” na ekranie rangi | potrzeba 154 mówi o najwyższej randze także w zakończonych sezonach — do porównania z projektem |
| `RankView.changedAt` | „kiedy ranga ostatnio się zmieniła” | potrzeba 151 tego chce; żaden ekran dziś tego nie pokazuje |
| `CompetitionAccuracy.logo`, `CompetitionInfo.countryFlag` | profil: skuteczność per rozgrywki; katalog rozgrywek | tylko jeśli projekt ich chce |
| `Leaderboard.previousCursor` + `around=ME` | ranking grupy z ponad 100 członkami | dziś tylko strony do przodu po 100 (`lib/groupRanking.ts`) |

**A7. Bez zmian, tylko do wiadomości**

- 409 `NICKNAME_REQUIRED` daje dziś tekst 15 (decyzja 23). W praktyce jest nieosiągalny, bo aplikacja nie wpuszcza
  do zakładek bez wybranej nazwy (`AccountView.loginGenerated`, `lib/auth.ts:185`). Nie trzeba nic zmieniać.
- Przycisk „Kontynuuj z Google” nic nie robi (`app/(auth)/index.tsx:625`, krok 7 planu). Backend jest gotowy:
  `POST /api/auth/social` z `provider: GOOGLE`, a identyfikatory klienta są ustawione według `CLAUDE.md:177`.

---

## Do zrobienia w backendzie

**B1. Kontrakt bez `required` i `nullable` — typy w aplikacji są optymistyczne** — FAKT · M

- **Gdzie:** wszystkie rekordy odpowiedzi. W `build/openapi.json` jest 627 pól w 125 schematach: **0** z
  `nullable`, **10** w `required` (6 schematów).
- **Skutek:**
  - `openapi-typescript` robi z każdego pola `pole?: T` — może nie być, nigdy nie jest `null`.
  - Backend nie ustawia `JsonInclude`, więc Jackson wysyła `null` jawnie. Typ mówi `undefined`, przychodzi `null`.
  - Dziś nic się nie psuje, bo aplikacja niemal wszędzie porównuje przez `!= null` i `??`. Analizator znalazł
    7 porównań `=== undefined` na polach z kontraktu i wszystkie dotyczą tokenów w `TokenResponse`
    (`lib/api/client.ts:133, 152`, `lib/auth.ts:260, 451`), które w 2xx nigdy nie są `null`.
  - Każdy nowy kod po stronie aplikacji ryzykuje jednak ten błąd, a kompilator go nie złapie.
  - W drugą stronę: pola zawsze obecne (np. `MatchPredictionSummary`, „przychodzi zawsze”) aplikacja i tak musi
    sprawdzać.
- **Rozwiązanie:** jeden `OpenApiCustomizer` w `config/OpenApiConfig`, który:
  - oznacza jako `required` każdy komponent rekordu;
  - dodaje `nullable: true` tam, gdzie komponent ma `@Nullable` (JSpecify, jak w Springu 7) albo opis „null when…”.
  Wymaga przejścia rekordów i dopisania `@Nullable` w miejscach, które dziś opisują to tylko słowami.
  - Po regeneracji typów kompilator aplikacji wskaże te 7 porównań (TS2367) i każde miejsce, które traktuje
    nullowalne pole jak pewne. O to chodzi.
  - Do uzgodnienia z Patrykiem, bo zmieni się dużo typów naraz.

**B2. 409 `NICKNAME_REQUIRED` nieopisane w odpowiedziach czterech endpointów** — FAKT · S

- **Gdzie rzucane:**
  - `PredictionCommandService.java:35` → `PUT /api/fixtures/{fixtureId}/prediction`;
  - `SeasonPredictionCommandService.java:45` → `PUT /api/competitions/{competitionId}/season-predictions`;
  - `FriendService.java:131` → `PUT /api/me/friends/{userId}`, `POST /api/me/friends/by-link`.
- **Stan kontraktu:**
  - Odpowiedź 409 dwóch pierwszych wymienia tylko `PREDICTION_LOCKED`/`CONCURRENT_UPDATE` i
    `MARKET_CLOSED`/`MARKET_NOT_OPEN`.
  - Dwa ostatnie w ogóle nie mają 409.
  - Wspomina o tym tylko ogólny opis `ProblemDetail.reason`.
- **Rozwiązanie:** dopisać 409 w `@ApiResponse` tych czterech metod, jak przy `POST /api/groups` i
  `POST /api/groups/join`.

**B3. Endpointy bez odbiorcy w aplikacji — do decyzji przed sprzątaniem** — FAKT (nie są wołane) /
PRZYPUSZCZENIE (że nie będą)

**Rozstrzygnięte 2026-10-14 (odpowiedź Patryka):** usunięte `GET /api/leaderboard` bez `groupId` (razem
z sorted setem, skryptem Lua, `PointsListener` i `LeaderboardStore`; z Redisa została tylko chwila migawki
dla ruchu w rankingu grupy), ranking meczu, `GET /api/users/{userId}/predictions`,
`…/predictions/compare/{userId}`, `DELETE /api/me/account/sign-up` i wyciszanie (`/mute`, pola `muted`,
`mutedUntil`). **Zostaje** `/rank/history` pod przyszły wykres. B1 (wymagalność pól) — zgoda, osobnym krokiem.
Tabela niżej to stan sprzed decyzji.

| endpoint | stan po stronie aplikacji | propozycja |
|---|---|---|
| `GET /api/leaderboard` bez `groupId` (globalny i `scope=FRIENDS`) | Ranking i „Znajomi” jadą na `/api/leaderboard/ladder`; `/api/leaderboard` tylko z `groupId` (`lib/groupRanking.ts:26`) | Zapytać Patryka, czy ranking punktowy wraca. Jeśli nie, odchodzi cały mechanizm: sorted set w Redisie, skrypt Lua, `LeaderboardSnapshotJob`, `PointsListener`, `LeaderboardStore`, a audyt 4.1 traci znaczenie. Duże uproszczenie, ale decyzja produktowa. |
| `GET /api/fixtures/{fixtureId}/ranking` | aplikacja usunęła ranking meczu (`DO-ZROBIENIA.md`: `MAX_MATCH_POINTS` „nieużywane od usunięcia rankingu meczu”) | potwierdzić i usunąć `MatchRankingService` z endpointem (dotyczy też ustalenia 6.2 audytu) |
| `GET /api/users/{userId}/predictions`, `GET /api/fixtures/{fixtureId}/predictions/compare/{userId}` | zastąpione przez `GET /api/me/compare/{userId}/fixtures` | potwierdzić i usunąć |
| `GET /api/me/rank/history`, `GET /api/users/{userId}/rank/history` | ekran rangi bierze `/rank/form` i `/rank/seasons`; żadna potrzeba nie chce historii zmian | potwierdzić i usunąć albo zostawić pod przyszły wykres |
| `DELETE /api/me/account/sign-up` | aplikacja świadomie nie woła (A5, decyzja 6); porzucone konta kasuje job po 30 dniach | zostawić (tani, bezpieczny) albo usunąć; **odhaczyć/poprawić `docs/DO-USTAWIENIA.md:315`** |
| `PUT`/`DELETE /api/me/notification-settings/mute` | wyciszanie usunięte z aplikacji (potrzeby 183, 184: „nothing on the server is to change”) | zostawić albo usunąć razem z `muted`/`mutedUntil` |

Czekają na ekran, a backend jest gotowy — **nie ruszać**:

- `PUT`/`DELETE /api/me/devices` (potrzeba 186);
- `GET /api/avatars`, `PUT /api/me/account/avatar` (potrzeba 233);
- znajomi: `GET /api/me/friends`, `/invitations`, `/link`, `POST /link`, `POST /by-link` (potrzeby 131–135);
- `GET /api/me/achievements` (potrzeba 189);
- `GET /api/me/predictions` (potrzeba 191);
- `GET /api/me/compare/{userId}` (potrzeba 237);
- `POST /api/groups/{groupId}/invite-code` (potrzeba 112).

Bez zmian, bo to nie są endpointy aplikacji: `GET /api/account-export/{token}` (link z maila, otwierany w
przeglądarce) i oba `/api/admin/**`.

**B4. Obrazy awatarów nie są nigdzie serwowane** — FAKT (według K109) · S–M

- `GET /api/avatars` i `AccountView.avatarUrl` podają ścieżki względne (`/avatars/fox.svg`), których żaden host nie
  serwuje.
- „Zmień awatar” w aplikacji jest nieaktywne. Patryk projektuje własne awatary (K109 zamknięte), więc to czeka na
  projekt.
- Przy wdrożeniu: zdecydować o hoście i zwracać pełne adresy, żeby aplikacja nie składała ich sama.

**B5. Zaktualizować `docs/DO-USTAWIENIA.md` §3 („do przekazania autorowi aplikacji”)** — FAKT · S

Wiele pozycji jest już zrobionych po stronie aplikacji:

- `zone` przy liście, licznikach i kalendarzu;
- `market` w pickerze zawodników;
- pola `matchStart`/`friends`/`groups` w ustawieniach powiadomień;
- tabela rangi z kursorami w obie strony i `scope=FRIENDS`;
- ranking grupy z sezonów;
- `cardsBucket`, `results`, `UPCOMING`, eksport `POST` — aplikacja kompiluje się z aktualnym kontraktem, więc te
  zmiany są przyjęte.

Do poprawienia, a nie odhaczenia:

- `users/{userId}/predictions` — zastąpione (B3);
- „Przerwij” → `DELETE /api/me/account/sign-up` — aplikacja zdecydowała inaczej (A5);
- K79 — aplikacja świadomie zostaje przy tekście ogólnym (A7).

Lista otwartych rzeczy dla aplikacji jest teraz w sekcji „Do zrobienia w aplikacji” tego pliku.

**B6. Klucze pushy z kropkami** — PRZYPUSZCZENIE · S

- Android szuka tekstu po `title_loc_key` jako nazwie zasobu `string`; nazwy z kropkami (`push.goal.title`) mogą
  się nie odnaleźć.
- Do sprawdzenia razem z A4 na pierwszym prawdziwym pushu. Jeśli nie działa, zmienić klucze na `push_goal_title`
  (stałe w notifierach, jedna zmiana).

---

## Martwe pola

186 ścieżek pól, które backend wysyła na wołanych endpointach, a aplikacja ich nie czyta. Pełna lista per
endpoint jest w załączniku. Pogrupowane według tego, co z nimi zrobić:

**Echo tego, co klient już wie — kandydaci do usunięcia przy najbliższej zmianie kontraktu** (koszt: bajty,
nie logika):

- `BracketView.competitionId`, `.seasonYear`, `.seasonLabel`;
- `PredictionResultView.fixtureId`, `PredictionDistribution.fixtureId`, `PredictionSummary.fixtureId`;
- `FixtureForm.fixtureApiId`, `FixtureLineups.fixtureApiId`, `FixtureStatistics.fixtureApiId`;
- `Leaderboard.groupId`, `.leagueApiId`, `.seasonYear`;
- `RankLadder.sport`, `.seasonKey`; `RankView.sport`;
- `SeasonPicksSummary.leagueApiId`, `.seasonYear`, `.seasonLabel`;
- `FixtureDays.month`; `AccountView.id`, `.createdAt`.

**Duplikaty innych pól:**

- `FixtureDays.days` — to klucze `markers`; aplikacja czyta tylko `markers`.
- `home.team` / `away.team` w `FixtureForm`, `FixtureLineups`, `FixtureStatistics` — drużyny są już w karcie meczu.
- `previousSeason.goals`, `.assists`, `.cleanSheets` zagnieżdżone w `SeasonMarketSummary`
  (`markets.myPick`, `markets.results`, `markets.distribution.options.candidate`) — 9 ścieżek.
  - Aplikacja bierze te liczby wyłącznie z `GET /api/competitions/{id}/players` i `/teams`.
  - Usunięcie odchudzi najcięższą odpowiedź ekranu rozgrywek.
- `PredictionResultView.actualScore` (wynik jest w `GET /api/fixtures/{id}`) i `.totalGlobalPoints` (suma
  `bets.points`).
- `ProfileStats.longestPointsStreak` (dożywotni) — aplikacja czyta sezonowy `RankView.longestPointsStreak`
  (decyzja 70).
- `bets.player.id` / `viewerBets.player.id` / `markets.options.player.id` / `scorer.id` / `assist.id` — aplikacja
  używa `apiId`.

**`TokenResponse.expiresIn`, `.refreshExpiresIn`, `.tokenType`, `.newUser`** — nieczytane.

- Aplikacja odświeża tokeny po 401, nie po czasie, a nowego gracza rozpoznaje po `AccountView.loginGenerated`.
- `tokenType` i `expiresIn` to konwencja OAuth — zostawić. `newUser` można usunąć, jeśli nikt inny go nie potrzebuje.

**Świadomie poza UI** (potrzeba 238 albo decyzja) — zostają, bo są tanie i opisane:

- `StandingRow.goalsFor`, `.goalsAgainst`, `.goalsDiff`, `.form`, `.description`
  (`description` jest potrzebne serwerowi do rynku spadkowicza);
- `MatchPotential.percentHome`, `.percentDraw`, `.percentAway`, `.favouriteTeamApiId`, `.advice`;
- `LineupPlayer.shirtNumber`, `.grid`; `Coach.apiId`, `.photo`;
- `TeamStatistics.shotsOffGoal`, `.shotsBlocked`, `.passesTotal`, `.passesAccurate`;
- `RecentMatch.playedAtHome`, `.fixtureApiId`; `FixtureEventInfo.assistPlayerApiId`;
- `NotificationSettingsView.muted`, `.mutedUntil` (decyzja 128);
- `RankView.rating`, `.settledPredictions`, `.season.key`, `.season.running`, `.nextSeasonStartsOn`
  (aplikacja liczy odliczanie z `nextSeasonStartsAt`);
- `RankSeasonResult.settledPredictions`, `.accuracy`;
- `PlayerCandidate.position`, `.shirtNumber`, `.teamApiId`, `.seasonCleanSheets`;
- `TeamCandidate.code`, `.seasonRank`, `.seasonLabel`;
- `CompetitionLeaders.*.apiId`; `GroupInfo.memberPreview.userId`; `MyPrediction.groups`;
- `ScoringRulesView.matchBets`, `.seasonMarkets` (potrzeba 190: ekran zasad punktacji `[LATER]`);
- `Leaderboard.finished` (aplikacja bierze to z `GroupDetail.seasons[].status`).

**Do podpięcia** — patrz A3 i A6: `RecentMatch.competitionLogo`, `FixtureLineups.availableFrom`,
`RankSeasonResult.peakTier`, `RankView.changedAt`, `RankView.windowSize`, `CompetitionAccuracy.logo`,
`CompetitionInfo.countryFlag`, `Leaderboard.previousCursor`.

---

## Obsługa błędów

Warstwa błędów aplikacji jest porządna:

- `lib/api/errors.ts` parsuje `ProblemDetail` z `application/problem+json`, czyta `Retry-After` jako sekundy i
  nigdy nie pokazuje graczowi `detail`.
- `lib/api/client.ts` robi jedno wspólne odświeżenie po 401 i jedno ponowienie, nie odświeża endpointów
  `/api/auth/**` i kończy sesję wyłącznie na 401 z samego `/api/auth/refresh`. 401 na nieznanej ścieżce nie
  wylogowuje.

| przypadek | kontrakt | aplikacja | ocena |
|---|---|---|---|
| 401 zły / wygasły kod | `attemptsLeft`, `codeExpired` | `lib/auth.ts:415-416`, `lib/accountEmail.ts` | ✅ |
| 401 wygasły access token | odświeżenie | `lib/api/client.ts` `authFetch` | ✅ |
| 429 + `Retry-After` | `/api/auth/**` (bez `refresh`), `/api/me/account/email/**`, eksport | `components/startFlow/EmailStep.tsx:32`, `CodeStep.tsx:91`, `app/(auth)/index.tsx:241`, `EmailChangeFlow.tsx` (`emailStartWait`), `DataExportSheet.tsx:86` | ✅ każdy endpoint z 429 ma obsługę |
| 409 `PREDICTION_LOCKED` | zapis typu | `lib/matchPrediction.ts:94` | ✅ |
| 409 `CONCURRENT_UPDATE` | „should be retried” | tekst 15 | ⚠️ A2 |
| 409 `MARKET_CLOSED`, `MARKET_NOT_OPEN`; 422 `CONTRADICTORY_PICKS` | typy sezonowe | `lib/seasonPicks.ts:133-150` | ✅ |
| 409 `COMPETITION_IN_PLAY`, `MEMBER_REMOVAL_LOCKED`; 403 nie-właściciel | grupy | `app/(tabs)/grupy/[groupId]/index.tsx:381-383`, `grupy/profil/[userId].tsx:126-128`, `lib/useGroupOptions.ts` | ✅ |
| 409 `LOGIN_CHANGE_TOO_SOON` + `changeableFrom` | zmiana nazwy | `components/settings/KontoBody.tsx:148-149`, `NameStep.tsx:86` | ✅ |
| 409 `GROUPS_TO_HAND_OVER` + `groups` | usunięcie konta | `KontoBody.tsx:317-325` | ✅ |
| 409 `CURRENT_EMAIL_NOT_CONFIRMED`, `PROVIDER_OWNS_EMAIL` | zmiana e-maila | `EmailChangeFlow.tsx:376, 440, 478` | ✅ |
| 409 `NICKNAME_REQUIRED` | typ, typy sezonowe, grupa, znajomi | tekst 15 (decyzja 23) | ✅ celowo, nieosiągalne (A7); kontrakt niepełny (B2) |
| 400 `errors[]` z walidacji | każde żądanie z ciałem | nieczytane | ✅ — walidacja pól jest po stronie aplikacji, 400 nie powinno się zdarzyć |

## Strefy czasowe

Backend przyjmuje `zone` w trzech miejscach. Aplikacja wysyła ją we wszystkich trzech: strefa IANA telefonu z
`Intl.DateTimeFormat().resolvedOptions().timeZone` (`lib/dayFixtures.ts`, `phoneTimeZone`).

| endpoint | aplikacja | gdzie |
|---|---|---|
| `GET /api/competitions/counts` | ✅ `zone` | `app/(tabs)/typy/index.tsx:887` → `lib/dayFixtures.ts:44` |
| `GET /api/competitions/{competitionId}/fixtures` | ✅ `zone` (ten sam `DayQuery`) | `lib/dayFixtures.ts:52` |
| `GET /api/me/fixtures/days` | ✅ `zone` | `app/(tabs)/typy/index.tsx:441` → `lib/dayFixtures.ts:93` |

Gdy silnik JS nie poda strefy, aplikacja pomija parametr i serwer liczy dzień w `Europe/Warsaw` — zgodnie z
kontraktem.

- Filtr grupy na liście dnia aplikacja nakłada u siebie zamiast `groupId` — świadomie, nie błąd.
- Do wiadomości: `GET /api/me/rank/form` (7 dni wykresu rangi) liczy dni po stronie serwera bez `zone`. Dla gracza
  poza Polską „dzień” na wykresie to doba warszawska. Nikt o to nie prosił, więc nie traktuję tego jako braku.

---

## Załącznik: wszystkie wywołania API w aplikacji

Dla każdego wołanego endpointu:

- miejsca wywołania;
- wysyłane parametry;
- pola odpowiedzi, które aplikacja czyta, z pierwszym miejscem odczytu;
- pola nieczytane.

Pola zagnieżdżone są pisane ścieżką od korzenia odpowiedzi. „Pola czytane” liczę per schemat, więc schemat wspólny
dla kilku endpointów ma tę samą listę.

#### `POST /api/auth/email/start` → bez treści
- Wywołania: `lib/auth.ts:378`
- Wysyłane: header: `"Accept-Language"`; body: `email`

#### `POST /api/auth/email/verify` → `TokenResponse`
- Wywołania: `lib/auth.ts:439`
- Wysyłane: header: obiekt budowany wyżej w kodzie; body: `code`, `email`
- Pola czytane (2/6): `accessToken` (lib/api/client.ts:152), `refreshToken` (lib/api/client.ts:133)
- Nieczytane: `expiresIn`, `refreshExpiresIn`, `tokenType`, `newUser`

#### `POST /api/auth/logout` → bez treści
- Wywołania: `lib/api/client.ts:211`
- Wysyłane: body: `refreshToken`

#### `POST /api/auth/refresh` → `TokenResponse`
- Wywołania: `lib/api/client.ts:100`, `lib/api/client.ts:116`
- Wysyłane: body: obiekt z kodu
- Pola czytane (2/6): `accessToken` (lib/api/client.ts:152), `refreshToken` (lib/api/client.ts:133)
- Nieczytane: `expiresIn`, `refreshExpiresIn`, `tokenType`, `newUser`

#### `POST /api/auth/social` → `TokenResponse`
- Wywołania: `lib/auth.ts:246`
- Wysyłane: header: obiekt budowany wyżej w kodzie; body: `idToken`, `provider`
- Pola czytane (2/6): `accessToken` (lib/api/client.ts:152), `refreshToken` (lib/api/client.ts:133)
- Nieczytane: `expiresIn`, `refreshExpiresIn`, `tokenType`, `newUser`

#### `GET /api/competitions/counts` → `CompetitionDayCount`
- Wywołania: `lib/dayFixtures.ts:44`
- Wysyłane: query: obiekt budowany wyżej w kodzie
- Pola czytane (2/2): `leagueApiId` (app/(tabs)/typy/index.tsx:914), `matchCount` (app/(tabs)/typy/index.tsx:914)

#### `GET /api/competitions/{competitionId}/fixtures` → `CompetitionFixture`
- Wywołania: `lib/dayFixtures.ts:52`
- Wysyłane: path: `competitionId`; query: obiekt budowany wyżej w kodzie
- Pola czytane (45/49): `fixtureId` (lib/matchDetail.ts:52), `competitionId` (lib/matchDetail.ts:53), `home` (lib/matchDetail.ts:54), `home.id` (app/(tabs)/typy/[matchId].tsx:1172), `home.name` (lib/fixtureDisplay.ts:16), `home.code` (lib/fixtureDisplay.ts:16), `home.crest` (lib/groupDisplay.ts:451), `away` (lib/matchDetail.ts:55), `away.id` (app/(tabs)/typy/[matchId].tsx:1172), `away.name` (lib/fixtureDisplay.ts:16), `away.code` (lib/fixtureDisplay.ts:16), `away.crest` (lib/groupDisplay.ts:451), `kickoffTime` (lib/fixtureDisplay.ts:90), `lockTime` (lib/fixtureDisplay.ts:90), `status` (lib/fixtureDisplay.ts:59), `liveMinute` (lib/fixtureDisplay.ts:218), `liveExtraMinute` (lib/fixtureDisplay.ts:217), `livePeriod` (lib/fixtureDisplay.ts:213), `score` (lib/fixtureDisplay.ts:108), `score.home` (lib/fixtureDisplay.ts:108), `score.away` (lib/fixtureDisplay.ts:108), `round` (lib/dayFixtures.ts:134), `prediction` (lib/fixtureDisplay.ts:245), `prediction.betsPlaced` (lib/fixtureDisplay.ts:254), `prediction.betsTotal` (lib/fixtureDisplay.ts:255), `prediction.exactScoreLabel` (lib/dayFixtures.ts:134), `prediction.resolved` (lib/fixtureDisplay.ts:245), `prediction.points` (lib/dayFixtures.ts:134), `prediction.hits` (lib/fixtureDisplay.ts:257), `bets` (lib/dayFixtures.ts:134), `bets.type` (lib/matchResult.ts:31), `bets.predicted` (lib/groupDisplay.ts:312), `bets.player` (lib/groupDisplay.ts:312), `bets.player.name` (lib/groupDisplay.ts:312), `bets.outcome` (lib/matchResult.ts:32), `bets.result` (lib/groupDisplay.ts:323), `bets.points` (lib/groupDisplay.ts:340), `viewerBets` (lib/dayFixtures.ts:134), `viewerBets.type` (lib/matchResult.ts:31), `viewerBets.predicted` (lib/groupDisplay.ts:312), `viewerBets.player` (lib/groupDisplay.ts:312), `viewerBets.player.name` (lib/groupDisplay.ts:312), `viewerBets.outcome` (lib/matchResult.ts:32), `viewerBets.result` (lib/groupDisplay.ts:323), `viewerBets.points` (lib/groupDisplay.ts:340)
- Nieczytane: `score.penaltyHome`, `score.penaltyAway`, `bets.player.id`, `viewerBets.player.id`

#### `GET /api/competitions/{competitionId}/season-markets` → `SeasonMarketSummary`
- Wywołania: `lib/seasonPicks.ts:32`
- Wysyłane: path: `competitionId`
- Pola czytane (42/51): `leagueApiId` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:686), `seasonYear` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:686), `seasonLabel` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:686), `betsPlaced` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:686), `betsTotal` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:686), `deadline` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:686), `markets` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:472), `markets.leagueApiId` (lib/seasonPicks.ts:57), `markets.seasonYear` (lib/seasonPicks.ts:57), `markets.seasonLabel` (lib/seasonPicks.ts:57), `markets.type` (lib/seasonPicks.ts:57), `markets.candidate` (lib/seasonPicks.ts:57), `markets.deadline` (lib/seasonPicks.ts:57), `markets.status` (lib/seasonPicks.ts:57), `markets.myPick` (lib/seasonPicks.ts:57), `markets.myPick.id` (lib/seasonPicks.ts:71), `markets.myPick.name` (lib/seasonPicks.ts:180), `markets.myPick.imageUrl` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:636), `markets.myPick.previousSeasonLabel` (lib/seasonCandidates.ts:200), `markets.myPick.previousSeason` (lib/seasonCandidates.ts:200), `markets.results` (lib/seasonPicks.ts:57), `markets.results.id` (lib/seasonPicks.ts:71), `markets.results.name` (lib/seasonPicks.ts:180), `markets.results.imageUrl` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:636), `markets.results.previousSeasonLabel` (lib/seasonCandidates.ts:200), `markets.results.previousSeason` (lib/seasonCandidates.ts:200), `markets.outcome` (lib/seasonPicks.ts:57), `markets.pointsForHit` (lib/seasonPicks.ts:57), `markets.points` (lib/seasonPicks.ts:57), `markets.distribution` (lib/seasonPicks.ts:57), `markets.distribution.totalCount` (lib/seasonPicks.ts:195), `markets.distribution.options` (lib/seasonPicks.ts:186), `markets.distribution.options.candidate` (lib/seasonPicks.ts:188), `markets.distribution.options.candidate.id` (lib/seasonPicks.ts:71), `markets.distribution.options.candidate.name` (lib/seasonPicks.ts:180), `markets.distribution.options.candidate.imageUrl` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:636), `markets.distribution.options.candidate.previousSeasonLabel` (lib/seasonCandidates.ts:200), `markets.distribution.options.candidate.previousSeason` (lib/seasonCandidates.ts:200), `markets.distribution.options.count` (lib/seasonPicks.ts:194), `markets.distribution.options.percent` (lib/seasonPicks.ts:189), `markets.distribution.options.winner` (lib/seasonPicks.ts:191), `markets.distribution.options.me` (lib/seasonPicks.ts:192)
- Nieczytane: `markets.myPick.previousSeason.goals`, `markets.myPick.previousSeason.assists`, `markets.myPick.previousSeason.cleanSheets`, `markets.results.previousSeason.goals`, `markets.results.previousSeason.assists`, `markets.results.previousSeason.cleanSheets`, `markets.distribution.options.candidate.previousSeason.goals`, `markets.distribution.options.candidate.previousSeason.assists`, `markets.distribution.options.candidate.previousSeason.cleanSheets`

#### `PUT /api/competitions/{competitionId}/season-predictions` → `SeasonPicksSummary`
- Wywołania: `lib/seasonPicks.ts:114`
- Wysyłane: path: `competitionId`; body: obiekt z kodu
- Pola czytane (2/5): `betsPlaced` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:673), `betsTotal` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:674)
- Nieczytane: `leagueApiId`, `seasonYear`, `seasonLabel`

#### `GET /api/competitions/{id}/bracket` → `BracketView`
- Wywołania: `lib/competitionBracket.ts:37`
- Wysyłane: path: `id`
- Pola czytane (31/39): `rounds` (lib/competitionBracket.ts:259), `rounds.code` (lib/competitionBracket.ts:262), `rounds.label` (lib/competitionBracket.ts:271), `rounds.order` (lib/competitionBracket.ts:260), `rounds.ties` (lib/competitionBracket.ts:269), `rounds.ties.id` (lib/competitionBracket.ts:220), `rounds.ties.home` (lib/competitionBracket.ts:191), `rounds.ties.home.apiId` (lib/matchDetail.ts:39), `rounds.ties.home.name` (lib/seasonDisplay.ts:60), `rounds.ties.home.code` (lib/matchDetail.ts:39), `rounds.ties.home.logo` (lib/seasonDisplay.ts:236), `rounds.ties.home.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `rounds.ties.away` (lib/competitionBracket.ts:222), `rounds.ties.away.apiId` (lib/matchDetail.ts:39), `rounds.ties.away.name` (lib/seasonDisplay.ts:60), `rounds.ties.away.code` (lib/matchDetail.ts:39), `rounds.ties.away.logo` (lib/seasonDisplay.ts:236), `rounds.ties.away.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `rounds.ties.scoreHome` (lib/competitionBracket.ts:145), `rounds.ties.scoreAway` (lib/competitionBracket.ts:146), `rounds.ties.penaltyHome` (lib/competitionBracket.ts:148), `rounds.ties.penaltyAway` (lib/competitionBracket.ts:148), `rounds.ties.legs` (lib/competitionBracket.ts:141), `rounds.ties.legs.homeTeamApiId` (lib/competitionBracket.ts:192), `rounds.ties.legs.kickoffTime` (lib/competitionBracket.ts:124), `rounds.ties.legs.status` (lib/competitionBracket.ts:125), `rounds.ties.legs.penaltyHome` (lib/competitionBracket.ts:189), `rounds.ties.legs.penaltyAway` (lib/competitionBracket.ts:189), `rounds.ties.legs.liveMinute` (lib/competitionBracket.ts:126), `rounds.ties.legs.liveExtraMinute` (lib/competitionBracket.ts:127), `rounds.ties.feeders` (lib/competitionBracket.ts:205)
- Nieczytane: `competitionId`, `seasonYear`, `seasonLabel`, `rounds.ties.winnerTeamApiId`, `rounds.ties.legs.fixtureId`, `rounds.ties.legs.awayTeamApiId`, `rounds.ties.legs.goalsHome`, `rounds.ties.legs.goalsAway`

#### `GET /api/competitions/{id}/leaders` → `CompetitionLeaders`
- Wywołania: `lib/competitionLeaders.ts:17`
- Wysyłane: path: `id`
- Pola czytane (40/44): `topScorers` (lib/competitionLeaders.ts:29), `topScorers.name` (lib/seasonDisplay.ts:59), `topScorers.photo` (lib/seasonDisplay.ts:62), `topScorers.team` (lib/seasonDisplay.ts:60), `topScorers.team.apiId` (lib/matchDetail.ts:39), `topScorers.team.name` (lib/seasonDisplay.ts:60), `topScorers.team.code` (lib/matchDetail.ts:39), `topScorers.team.logo` (lib/seasonDisplay.ts:236), `topScorers.team.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `topScorers.value` (lib/seasonDisplay.ts:61), `topAssists` (lib/competitionLeaders.ts:31), `topAssists.name` (lib/seasonDisplay.ts:59), `topAssists.photo` (lib/seasonDisplay.ts:62), `topAssists.team` (lib/seasonDisplay.ts:60), `topAssists.team.apiId` (lib/matchDetail.ts:39), `topAssists.team.name` (lib/seasonDisplay.ts:60), `topAssists.team.code` (lib/matchDetail.ts:39), `topAssists.team.logo` (lib/seasonDisplay.ts:236), `topAssists.team.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `topAssists.value` (lib/seasonDisplay.ts:61), `topCleanSheetsGoalkeepers` (lib/competitionLeaders.ts:33), `topCleanSheetsGoalkeepers.name` (lib/seasonDisplay.ts:59), `topCleanSheetsGoalkeepers.photo` (lib/seasonDisplay.ts:62), `topCleanSheetsGoalkeepers.team` (lib/seasonDisplay.ts:60), `topCleanSheetsGoalkeepers.team.apiId` (lib/matchDetail.ts:39), `topCleanSheetsGoalkeepers.team.name` (lib/seasonDisplay.ts:60), `topCleanSheetsGoalkeepers.team.code` (lib/matchDetail.ts:39), `topCleanSheetsGoalkeepers.team.logo` (lib/seasonDisplay.ts:236), `topCleanSheetsGoalkeepers.team.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `topCleanSheetsGoalkeepers.value` (lib/seasonDisplay.ts:61), `topCleanSheetsDefenders` (lib/competitionLeaders.ts:35), `topCleanSheetsDefenders.name` (lib/seasonDisplay.ts:59), `topCleanSheetsDefenders.photo` (lib/seasonDisplay.ts:62), `topCleanSheetsDefenders.team` (lib/seasonDisplay.ts:60), `topCleanSheetsDefenders.team.apiId` (lib/matchDetail.ts:39), `topCleanSheetsDefenders.team.name` (lib/seasonDisplay.ts:60), `topCleanSheetsDefenders.team.code` (lib/matchDetail.ts:39), `topCleanSheetsDefenders.team.logo` (lib/seasonDisplay.ts:236), `topCleanSheetsDefenders.team.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `topCleanSheetsDefenders.value` (lib/seasonDisplay.ts:61)
- Nieczytane: `topScorers.apiId`, `topAssists.apiId`, `topCleanSheetsGoalkeepers.apiId`, `topCleanSheetsDefenders.apiId`

#### `GET /api/competitions/{id}/players` → `PlayerCandidate`
- Wywołania: `lib/seasonCandidates.ts:69`
- Wysyłane: path: `id`; query: obiekt budowany wyżej w kodzie
- Pola czytane (11/15): `apiId` (lib/seasonCandidates.ts:238), `name` (lib/seasonCandidates.ts:240), `photo` (lib/seasonCandidates.ts:242), `seasonGoals` (lib/matchPlayers.ts:38), `seasonAssists` (lib/matchPlayers.ts:39), `seasonLabel` (lib/matchPlayers.ts:45), `previousSeasonLabel` (lib/seasonCandidates.ts:187), `previousSeason` (lib/seasonCandidates.ts:188), `previousSeason.goals` (lib/seasonCandidates.ts:155), `previousSeason.assists` (lib/seasonCandidates.ts:157), `previousSeason.cleanSheets` (lib/seasonCandidates.ts:160)
- Nieczytane: `position`, `shirtNumber`, `teamApiId`, `seasonCleanSheets`

#### `GET /api/competitions/{id}/standings` → `StandingRow`
- Wywołania: `lib/competitionStandings.ts:13`
- Wysyłane: path: `id`
- Pola czytane (14/19): `rank` (lib/seasonDisplay.ts:234), `team` (lib/seasonDisplay.ts:235), `team.apiId` (lib/matchDetail.ts:39), `team.name` (lib/seasonDisplay.ts:60), `team.code` (lib/matchDetail.ts:39), `team.logo` (lib/seasonDisplay.ts:236), `team.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `groupLabel` (lib/seasonDisplay.ts:257), `played` (lib/seasonDisplay.ts:237), `win` (lib/seasonDisplay.ts:238), `draw` (lib/seasonDisplay.ts:239), `lose` (lib/seasonDisplay.ts:240), `points` (lib/seasonDisplay.ts:241), `zone` (lib/seasonDisplay.ts:242)
- Nieczytane: `goalsFor`, `goalsAgainst`, `goalsDiff`, `form`, `description`

#### `GET /api/competitions/{id}/teams` → `TeamCandidate`
- Wywołania: `lib/seasonCandidates.ts:49`
- Wysyłane: path: `id`; query: `market`
- Pola czytane (9/12): `apiId` (lib/seasonCandidates.ts:226), `name` (lib/seasonCandidates.ts:228), `logo` (lib/seasonCandidates.ts:230), `previousSeasonLabel` (lib/seasonCandidates.ts:128), `previousSeason` (lib/seasonCandidates.ts:131), `previousSeason.place` (lib/seasonCandidates.ts:135), `previousSeason.stage` (lib/seasonCandidates.ts:116), `previousSeason.stageLabel` (lib/seasonCandidates.ts:116), `previousSeason.finalPlace` (lib/seasonCandidates.ts:140)
- Nieczytane: `code`, `seasonRank`, `seasonLabel`

#### `GET /api/fixtures/{fixtureId}/my-prediction` → `MyPrediction`
- Wywołania: `lib/matchPrediction.ts:26`
- Wysyłane: path: `fixtureId`
- Pola czytane (18/26): `fixtureId` (app/(tabs)/typy/[matchId].tsx:984), `locked` (app/(tabs)/typy/[matchId].tsx:984), `exactScore` (lib/matchPrediction.ts:45), `exactScore.home` (lib/matchPrediction.ts:46), `exactScore.away` (lib/matchPrediction.ts:46), `scorerPlayerId` (lib/matchPrediction.ts:50), `assistPlayerId` (lib/matchPrediction.ts:52), `cardsBucket` (lib/matchPrediction.ts:54), `groups` (app/(tabs)/typy/[matchId].tsx:984), `scorer` (app/(tabs)/typy/[matchId].tsx:984), `assist` (app/(tabs)/typy/[matchId].tsx:984), `summary` (app/(tabs)/typy/[matchId].tsx:688), `summary.betsPlaced` (lib/fixtureDisplay.ts:254), `summary.betsTotal` (lib/fixtureDisplay.ts:255), `summary.exactScoreLabel` (lib/dayFixtures.ts:134), `summary.resolved` (lib/fixtureDisplay.ts:245), `summary.points` (lib/dayFixtures.ts:134), `summary.hits` (lib/fixtureDisplay.ts:257)
- Nieczytane: `groups.id`, `groups.name`, `scorer.id`, `scorer.name`, `scorer.photo`, `assist.id`, `assist.name`, `assist.photo`

#### `PUT /api/fixtures/{fixtureId}/prediction` → `PredictionSummary`
- Wywołania: `lib/matchPrediction.ts:76`
- Wysyłane: path: `fixtureId`; body: `saveRequestOf(next)`
- Pola czytane (3/6): `betsPlaced` (app/(tabs)/typy/[matchId].tsx:967), `betsTotal` (app/(tabs)/typy/[matchId].tsx:968), `exactScoreLabel` (app/(tabs)/typy/[matchId].tsx:977)
- Nieczytane: `fixtureId`, `resolved`, `points`

#### `GET /api/fixtures/{fixtureId}/prediction/result` → `PredictionResultView`
- Wywołania: `lib/matchResult.ts:19`
- Wysyłane: path: `fixtureId`
- Pola czytane (8/16): `bets` (lib/matchResult.ts:31), `bets.type` (lib/matchResult.ts:31), `bets.predicted` (lib/groupDisplay.ts:312), `bets.player` (lib/groupDisplay.ts:312), `bets.player.name` (lib/groupDisplay.ts:312), `bets.outcome` (lib/matchResult.ts:32), `bets.result` (lib/groupDisplay.ts:323), `bets.points` (lib/groupDisplay.ts:340)
- Nieczytane: `fixtureId`, `actualScore`, `actualScore.home`, `actualScore.away`, `actualScore.penaltyHome`, `actualScore.penaltyAway`, `bets.player.id`, `totalGlobalPoints`

#### `GET /api/fixtures/{fixtureId}/predictions/distribution` → `PredictionDistribution`
- Wywołania: `lib/matchDistribution.ts:26`
- Wysyłane: path: `fixtureId`
- Pola czytane (13/16): `markets` (lib/matchDistribution.ts:89), `markets.betType` (lib/matchDistribution.ts:50), `markets.totalCount` (lib/matchDistribution.ts:72), `markets.options` (lib/matchDistribution.ts:52), `markets.options.homeGoals` (lib/matchDistribution.ts:39), `markets.options.awayGoals` (lib/matchDistribution.ts:39), `markets.options.player` (lib/matchDistribution.ts:42), `markets.options.player.name` (lib/matchDistribution.ts:42), `markets.options.cardsBucket` (lib/matchDistribution.ts:41), `markets.options.count` (lib/matchDistribution.ts:71), `markets.options.percent` (lib/matchDistribution.ts:61), `markets.options.live` (lib/matchDistribution.ts:57), `markets.options.me` (lib/matchDistribution.ts:64)
- Nieczytane: `fixtureId`, `locked`, `markets.options.player.id`

#### `GET /api/fixtures/{id}` → `FixtureDetailView`
- Wywołania: `lib/matchDetail.ts:22`
- Wysyłane: path: `id`
- Pola czytane (25/25): `apiId` (lib/matchDetail.ts:52), `leagueApiId` (lib/matchDetail.ts:53), `kickoffAt` (lib/matchDetail.ts:56), `lockTime` (lib/matchDetail.ts:57), `status` (lib/matchDetail.ts:59), `elapsed` (lib/matchDetail.ts:61), `home` (lib/matchDetail.ts:54), `home.apiId` (lib/matchDetail.ts:39), `home.name` (lib/seasonDisplay.ts:60), `home.code` (lib/matchDetail.ts:39), `home.logo` (lib/seasonDisplay.ts:236), `home.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `away` (lib/matchDetail.ts:55), `away.apiId` (lib/matchDetail.ts:39), `away.name` (lib/seasonDisplay.ts:60), `away.code` (lib/matchDetail.ts:39), `away.logo` (lib/seasonDisplay.ts:236), `away.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `goalsHome` (lib/matchDetail.ts:65), `goalsAway` (lib/matchDetail.ts:66), `penaltyHome` (lib/matchDetail.ts:67), `penaltyAway` (lib/matchDetail.ts:68), `extraTime` (app/(tabs)/typy/[matchId].tsx:1378), `elapsedExtra` (lib/matchDetail.ts:62), `livePeriod` (lib/matchDetail.ts:63)

#### `GET /api/fixtures/{id}/events` → `FixtureEventInfo`
- Wywołania: `app/(tabs)/typy/[matchId].tsx:749`
- Wysyłane: path: `id`
- Pola czytane (9/10): `minute` (app/(tabs)/typy/[matchId].tsx:606), `extraMinute` (app/(tabs)/typy/[matchId].tsx:604), `teamApiId` (app/(tabs)/typy/[matchId].tsx:1184), `playerApiId` (app/(tabs)/typy/[matchId].tsx:1385), `playerName` (app/(tabs)/typy/[matchId].tsx:506), `assistName` (app/(tabs)/typy/[matchId].tsx:510), `type` (app/(tabs)/typy/[matchId].tsx:507), `detail` (app/(tabs)/typy/[matchId].tsx:498), `period` (app/(tabs)/typy/[matchId].tsx:1176)
- Nieczytane: `assistPlayerApiId`

#### `GET /api/fixtures/{id}/form` → `FixtureForm`
- Wywołania: `app/(tabs)/typy/[matchId].tsx:707`, `app/(tabs)/typy/[matchId].tsx:718`
- Wysyłane: path: `id`; query: `competition`
- Pola czytane (73/90): `home` (app/(tabs)/typy/[matchId].tsx:1904), `home.team.apiId` (lib/matchDetail.ts:39), `home.team.name` (lib/seasonDisplay.ts:60), `home.team.code` (lib/matchDetail.ts:39), `home.team.logo` (lib/seasonDisplay.ts:236), `home.team.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `home.form` (app/(tabs)/typy/[matchId].tsx:227), `home.goalsFor` (app/(tabs)/typy/[matchId].tsx:267), `home.goalsAgainst` (app/(tabs)/typy/[matchId].tsx:267), `home.winStreak` (app/(tabs)/typy/[matchId].tsx:270), `home.cleanSheetStreak` (app/(tabs)/typy/[matchId].tsx:272), `home.recentMatches` (app/(tabs)/typy/[matchId].tsx:263), `home.recentMatches.kickoffAt` (app/(tabs)/typy/[matchId].tsx:279), `home.recentMatches.competitionApiId` (app/(tabs)/typy/[matchId].tsx:303), `home.recentMatches.competitionName` (app/(tabs)/typy/[matchId].tsx:1876), `home.recentMatches.opponent` (app/(tabs)/typy/[matchId].tsx:278), `home.recentMatches.opponent.apiId` (lib/matchDetail.ts:39), `home.recentMatches.opponent.name` (lib/seasonDisplay.ts:60), `home.recentMatches.opponent.code` (lib/matchDetail.ts:39), `home.recentMatches.opponent.logo` (lib/seasonDisplay.ts:236), `home.recentMatches.opponent.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `home.recentMatches.goalsFor` (app/(tabs)/typy/[matchId].tsx:280), `home.recentMatches.goalsAgainst` (app/(tabs)/typy/[matchId].tsx:280), `home.recentMatches.outcome` (app/(tabs)/typy/[matchId].tsx:229), `away` (app/(tabs)/typy/[matchId].tsx:1909), `away.team.apiId` (lib/matchDetail.ts:39), `away.team.name` (lib/seasonDisplay.ts:60), `away.team.code` (lib/matchDetail.ts:39), `away.team.logo` (lib/seasonDisplay.ts:236), `away.team.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `away.form` (app/(tabs)/typy/[matchId].tsx:227), `away.goalsFor` (app/(tabs)/typy/[matchId].tsx:267), `away.goalsAgainst` (app/(tabs)/typy/[matchId].tsx:267), `away.winStreak` (app/(tabs)/typy/[matchId].tsx:270), `away.cleanSheetStreak` (app/(tabs)/typy/[matchId].tsx:272), `away.recentMatches` (app/(tabs)/typy/[matchId].tsx:263), `away.recentMatches.kickoffAt` (app/(tabs)/typy/[matchId].tsx:279), `away.recentMatches.competitionApiId` (app/(tabs)/typy/[matchId].tsx:303), `away.recentMatches.competitionName` (app/(tabs)/typy/[matchId].tsx:1876), `away.recentMatches.opponent` (app/(tabs)/typy/[matchId].tsx:278), `away.recentMatches.opponent.apiId` (lib/matchDetail.ts:39), `away.recentMatches.opponent.name` (lib/seasonDisplay.ts:60), `away.recentMatches.opponent.code` (lib/matchDetail.ts:39), `away.recentMatches.opponent.logo` (lib/seasonDisplay.ts:236), `away.recentMatches.opponent.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `away.recentMatches.goalsFor` (app/(tabs)/typy/[matchId].tsx:280), `away.recentMatches.goalsAgainst` (app/(tabs)/typy/[matchId].tsx:280), `away.recentMatches.outcome` (app/(tabs)/typy/[matchId].tsx:229), `headToHead` (app/(tabs)/typy/[matchId].tsx:1828), `headToHead.homeWins` (app/(tabs)/typy/[matchId].tsx:1848), `headToHead.draws` (app/(tabs)/typy/[matchId].tsx:1852), `headToHead.awayWins` (app/(tabs)/typy/[matchId].tsx:1856), `headToHead.matches` (app/(tabs)/typy/[matchId].tsx:1828), `headToHead.matches.kickoffAt` (app/(tabs)/typy/[matchId].tsx:279), `headToHead.matches.competitionApiId` (app/(tabs)/typy/[matchId].tsx:303), `headToHead.matches.competitionName` (app/(tabs)/typy/[matchId].tsx:1876), `headToHead.matches.opponent` (app/(tabs)/typy/[matchId].tsx:278), `headToHead.matches.opponent.apiId` (lib/matchDetail.ts:39), `headToHead.matches.opponent.name` (lib/seasonDisplay.ts:60), `headToHead.matches.opponent.code` (lib/matchDetail.ts:39), `headToHead.matches.opponent.logo` (lib/seasonDisplay.ts:236), `headToHead.matches.opponent.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `headToHead.matches.goalsFor` (app/(tabs)/typy/[matchId].tsx:280), `headToHead.matches.goalsAgainst` (app/(tabs)/typy/[matchId].tsx:280), `headToHead.matches.outcome` (app/(tabs)/typy/[matchId].tsx:229), `potential` (app/(tabs)/typy/[matchId].tsx:2002), `potential.comparisons` (app/(tabs)/typy/[matchId].tsx:2006), `potential.comparisons.metric` (app/(tabs)/typy/[matchId].tsx:345), `potential.comparisons.home` (app/(tabs)/typy/[matchId].tsx:351), `potential.comparisons.away` (app/(tabs)/typy/[matchId].tsx:352), `availableCompetitions` (app/(tabs)/typy/[matchId].tsx:1915), `availableCompetitions.apiId` (app/(tabs)/typy/[matchId].tsx:306), `availableCompetitions.name` (app/(tabs)/typy/[matchId].tsx:1967)
- Nieczytane: `fixtureApiId`, `home.team`, `home.recentMatches.fixtureApiId`, `home.recentMatches.competitionLogo`, `home.recentMatches.playedAtHome`, `away.team`, `away.recentMatches.fixtureApiId`, `away.recentMatches.competitionLogo`, `away.recentMatches.playedAtHome`, `headToHead.matches.fixtureApiId`, `headToHead.matches.competitionLogo`, `headToHead.matches.playedAtHome`, `potential.percentHome`, `potential.percentDraw`, `potential.percentAway`, `potential.favouriteTeamApiId`, `potential.advice`

#### `GET /api/fixtures/{id}/lineups` → `FixtureLineups`
- Wywołania: `app/(tabs)/typy/[matchId].tsx:735`
- Wysyłane: path: `id`
- Pola czytane (51/67): `available` (app/(tabs)/typy/[matchId].tsx:2046), `home` (app/(tabs)/typy/[matchId].tsx:2059), `home.team.apiId` (lib/matchDetail.ts:39), `home.team.name` (lib/seasonDisplay.ts:60), `home.team.code` (lib/matchDetail.ts:39), `home.team.logo` (lib/seasonDisplay.ts:236), `home.team.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `home.formation` (app/(tabs)/typy/[matchId].tsx:2065), `home.coach` (app/(tabs)/typy/[matchId].tsx:2063), `home.coach.name` (app/(tabs)/typy/[matchId].tsx:2063), `home.startingXi` (app/(tabs)/typy/[matchId].tsx:2072), `home.startingXi.apiId` (app/(tabs)/typy/[matchId].tsx:404), `home.startingXi.name` (app/(tabs)/typy/[matchId].tsx:408), `home.startingXi.photo` (app/(tabs)/typy/[matchId].tsx:411), `home.startingXi.position` (app/(tabs)/typy/[matchId].tsx:385), `home.startingXi.seasonGoals` (app/(tabs)/typy/[matchId].tsx:394), `home.startingXi.seasonAssists` (app/(tabs)/typy/[matchId].tsx:391), `home.startingXi.seasonCleanSheets` (app/(tabs)/typy/[matchId].tsx:387), `home.substitutes` (app/(tabs)/typy/[matchId].tsx:2077), `home.substitutes.apiId` (app/(tabs)/typy/[matchId].tsx:404), `home.substitutes.name` (app/(tabs)/typy/[matchId].tsx:408), `home.substitutes.photo` (app/(tabs)/typy/[matchId].tsx:411), `home.substitutes.position` (app/(tabs)/typy/[matchId].tsx:385), `home.substitutes.seasonGoals` (app/(tabs)/typy/[matchId].tsx:394), `home.substitutes.seasonAssists` (app/(tabs)/typy/[matchId].tsx:391), `home.substitutes.seasonCleanSheets` (app/(tabs)/typy/[matchId].tsx:387), `away` (app/(tabs)/typy/[matchId].tsx:2059), `away.team.apiId` (lib/matchDetail.ts:39), `away.team.name` (lib/seasonDisplay.ts:60), `away.team.code` (lib/matchDetail.ts:39), `away.team.logo` (lib/seasonDisplay.ts:236), `away.team.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `away.formation` (app/(tabs)/typy/[matchId].tsx:2065), `away.coach` (app/(tabs)/typy/[matchId].tsx:2063), `away.coach.name` (app/(tabs)/typy/[matchId].tsx:2063), `away.startingXi` (app/(tabs)/typy/[matchId].tsx:2072), `away.startingXi.apiId` (app/(tabs)/typy/[matchId].tsx:404), `away.startingXi.name` (app/(tabs)/typy/[matchId].tsx:408), `away.startingXi.photo` (app/(tabs)/typy/[matchId].tsx:411), `away.startingXi.position` (app/(tabs)/typy/[matchId].tsx:385), `away.startingXi.seasonGoals` (app/(tabs)/typy/[matchId].tsx:394), `away.startingXi.seasonAssists` (app/(tabs)/typy/[matchId].tsx:391), `away.startingXi.seasonCleanSheets` (app/(tabs)/typy/[matchId].tsx:387), `away.substitutes` (app/(tabs)/typy/[matchId].tsx:2077), `away.substitutes.apiId` (app/(tabs)/typy/[matchId].tsx:404), `away.substitutes.name` (app/(tabs)/typy/[matchId].tsx:408), `away.substitutes.photo` (app/(tabs)/typy/[matchId].tsx:411), `away.substitutes.position` (app/(tabs)/typy/[matchId].tsx:385), `away.substitutes.seasonGoals` (app/(tabs)/typy/[matchId].tsx:394), `away.substitutes.seasonAssists` (app/(tabs)/typy/[matchId].tsx:391), `away.substitutes.seasonCleanSheets` (app/(tabs)/typy/[matchId].tsx:387)
- Nieczytane: `fixtureApiId`, `availableFrom`, `home.team`, `home.coach.apiId`, `home.coach.photo`, `home.startingXi.shirtNumber`, `home.startingXi.grid`, `home.substitutes.shirtNumber`, `home.substitutes.grid`, `away.team`, `away.coach.apiId`, `away.coach.photo`, `away.startingXi.shirtNumber`, `away.startingXi.grid`, `away.substitutes.shirtNumber`, `away.substitutes.grid`

#### `GET /api/fixtures/{id}/players` → `PlayerCandidate`
- Wywołania: `lib/matchPlayers.ts:22`
- Wysyłane: path: `id`; query: `market`
- Pola czytane (11/15): `apiId` (lib/seasonCandidates.ts:238), `name` (lib/seasonCandidates.ts:240), `photo` (lib/seasonCandidates.ts:242), `seasonGoals` (lib/matchPlayers.ts:38), `seasonAssists` (lib/matchPlayers.ts:39), `seasonLabel` (lib/matchPlayers.ts:45), `previousSeasonLabel` (lib/seasonCandidates.ts:187), `previousSeason` (lib/seasonCandidates.ts:188), `previousSeason.goals` (lib/seasonCandidates.ts:155), `previousSeason.assists` (lib/seasonCandidates.ts:157), `previousSeason.cleanSheets` (lib/seasonCandidates.ts:160)
- Nieczytane: `position`, `shirtNumber`, `teamApiId`, `seasonCleanSheets`

#### `GET /api/fixtures/{id}/stats` → `FixtureStatistics`
- Wywołania: `app/(tabs)/typy/[matchId].tsx:760`
- Wysyłane: path: `id`
- Pola czytane (33/44): `available` (app/(tabs)/typy/[matchId].tsx:2139), `home` (app/(tabs)/typy/[matchId].tsx:2142), `home.team.apiId` (lib/matchDetail.ts:39), `home.team.name` (lib/seasonDisplay.ts:60), `home.team.code` (lib/matchDetail.ts:39), `home.team.logo` (lib/seasonDisplay.ts:236), `home.team.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `home.possession` (app/(tabs)/typy/[matchId].tsx:440), `home.expectedGoals` (app/(tabs)/typy/[matchId].tsx:445), `home.shotsTotal` (app/(tabs)/typy/[matchId].tsx:452), `home.shotsOnGoal` (app/(tabs)/typy/[matchId].tsx:455), `home.goalkeeperSaves` (app/(tabs)/typy/[matchId].tsx:460), `home.cornerKicks` (app/(tabs)/typy/[matchId].tsx:465), `home.fouls` (app/(tabs)/typy/[matchId].tsx:468), `home.offsides` (app/(tabs)/typy/[matchId].tsx:479), `home.yellowCards` (app/(tabs)/typy/[matchId].tsx:471), `home.redCards` (app/(tabs)/typy/[matchId].tsx:476), `away` (app/(tabs)/typy/[matchId].tsx:2143), `away.team.apiId` (lib/matchDetail.ts:39), `away.team.name` (lib/seasonDisplay.ts:60), `away.team.code` (lib/matchDetail.ts:39), `away.team.logo` (lib/seasonDisplay.ts:236), `away.team.national` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:826), `away.possession` (app/(tabs)/typy/[matchId].tsx:440), `away.expectedGoals` (app/(tabs)/typy/[matchId].tsx:445), `away.shotsTotal` (app/(tabs)/typy/[matchId].tsx:452), `away.shotsOnGoal` (app/(tabs)/typy/[matchId].tsx:455), `away.goalkeeperSaves` (app/(tabs)/typy/[matchId].tsx:460), `away.cornerKicks` (app/(tabs)/typy/[matchId].tsx:465), `away.fouls` (app/(tabs)/typy/[matchId].tsx:468), `away.offsides` (app/(tabs)/typy/[matchId].tsx:479), `away.yellowCards` (app/(tabs)/typy/[matchId].tsx:471), `away.redCards` (app/(tabs)/typy/[matchId].tsx:476)
- Nieczytane: `fixtureApiId`, `home.team`, `home.shotsOffGoal`, `home.shotsBlocked`, `home.passesTotal`, `home.passesAccurate`, `away.team`, `away.shotsOffGoal`, `away.shotsBlocked`, `away.passesTotal`, `away.passesAccurate`

#### `POST /api/groups` → `GroupDetail`
- Wywołania: `lib/createdGroup.ts:11`
- Wysyłane: body: obiekt z kodu
- Pola czytane (18/18): `id` (lib/groupDisplay.ts:127), `name` (lib/groupDisplay.ts:128), `leagueApiIds` (lib/groupDisplay.ts:129), `iAmOwner` (lib/useGroupOptions.ts:155), `inviteCode` (app/(tabs)/grupy/nowa.tsx:103), `members` (lib/userProfile.ts:104), `members.userId` (lib/userProfile.ts:104), `members.login` (lib/userProfile.ts:105), `members.avatar` (lib/userProfile.ts:105), `members.role` (lib/useGroupOptions.ts:283), `members.joinedAt` (lib/groupDisplay.ts:124), `leaguesInPlay` (app/(tabs)/grupy/[groupId]/index.tsx:358), `membersRemovable` (app/(tabs)/grupy/profil/[userId].tsx:99), `seasons` (lib/groupDisplay.ts:180), `seasons.leagueApiId` (lib/groupDisplay.ts:182), `seasons.seasonYear` (lib/groupDisplay.ts:184), `seasons.label` (app/(tabs)/grupy/[groupId]/index.tsx:442), `seasons.status` (lib/groupDisplay.ts:183)

#### `POST /api/groups/join` → `GroupJoinView`
- Wywołania: `lib/groupJoin.ts:11`
- Wysyłane: body: `code`
- Pola czytane (20/20): `alreadyMember` (app/(tabs)/grupy/index.tsx:276), `group` (app/(tabs)/grupy/index.tsx:281), `group.id` (lib/groupDisplay.ts:127), `group.name` (lib/groupDisplay.ts:128), `group.leagueApiIds` (lib/groupDisplay.ts:129), `group.iAmOwner` (lib/useGroupOptions.ts:155), `group.inviteCode` (app/(tabs)/grupy/nowa.tsx:103), `group.members` (lib/userProfile.ts:104), `group.members.userId` (lib/userProfile.ts:104), `group.members.login` (lib/userProfile.ts:105), `group.members.avatar` (lib/userProfile.ts:105), `group.members.role` (lib/useGroupOptions.ts:283), `group.members.joinedAt` (lib/groupDisplay.ts:124), `group.leaguesInPlay` (app/(tabs)/grupy/[groupId]/index.tsx:358), `group.membersRemovable` (app/(tabs)/grupy/profil/[userId].tsx:99), `group.seasons` (lib/groupDisplay.ts:180), `group.seasons.leagueApiId` (lib/groupDisplay.ts:182), `group.seasons.seasonYear` (lib/groupDisplay.ts:184), `group.seasons.label` (app/(tabs)/grupy/[groupId]/index.tsx:442), `group.seasons.status` (lib/groupDisplay.ts:183)

#### `GET /api/groups/{groupId}` → `GroupDetail`
- Wywołania: `lib/groupDetail.ts:17`
- Wysyłane: path: `groupId`
- Pola czytane (18/18): `id` (lib/groupDisplay.ts:127), `name` (lib/groupDisplay.ts:128), `leagueApiIds` (lib/groupDisplay.ts:129), `iAmOwner` (lib/useGroupOptions.ts:155), `inviteCode` (app/(tabs)/grupy/nowa.tsx:103), `members` (lib/userProfile.ts:104), `members.userId` (lib/userProfile.ts:104), `members.login` (lib/userProfile.ts:105), `members.avatar` (lib/userProfile.ts:105), `members.role` (lib/useGroupOptions.ts:283), `members.joinedAt` (lib/groupDisplay.ts:124), `leaguesInPlay` (app/(tabs)/grupy/[groupId]/index.tsx:358), `membersRemovable` (app/(tabs)/grupy/profil/[userId].tsx:99), `seasons` (lib/groupDisplay.ts:180), `seasons.leagueApiId` (lib/groupDisplay.ts:182), `seasons.seasonYear` (lib/groupDisplay.ts:184), `seasons.label` (app/(tabs)/grupy/[groupId]/index.tsx:442), `seasons.status` (lib/groupDisplay.ts:183)

#### `PUT /api/groups/{groupId}` → bez treści
- Wywołania: `lib/groupDetail.ts:59`
- Wysyłane: path: `groupId`; body: obiekt z kodu

#### `DELETE /api/groups/{groupId}/members/me` → bez treści
- Wywołania: `lib/groupDetail.ts:77`
- Wysyłane: path: `groupId`

#### `DELETE /api/groups/{groupId}/members/{memberId}` → bez treści
- Wywołania: `lib/groupDetail.ts:86`
- Wysyłane: path: `groupId`, `memberId`

#### `PUT /api/groups/{groupId}/owner` → bez treści
- Wywołania: `lib/groupDetail.ts:68`
- Wysyłane: path: `groupId`; body: `userId`

#### `GET /api/leaderboard` → `Leaderboard`
- Wywołania: `lib/groupRanking.ts:26`
- Wysyłane: query: `cursor`, `groupId`, `limit`, `scope`
- Pola czytane (10/15): `rows` (lib/userProfile.ts:111), `rows.userId` (lib/userProfile.ts:111), `rows.login` (lib/userProfile.ts:112), `rows.avatar` (lib/userProfile.ts:112), `rows.rank` (lib/groupDisplay.ts:250), `rows.previousRank` (lib/groupDisplay.ts:259), `rows.points` (lib/groupDisplay.ts:256), `rows.accuracy` (lib/groupDisplay.ts:257), `rows.me` (lib/groupDisplay.ts:260), `nextCursor` (app/(tabs)/grupy/[groupId]/index.tsx:477)
- Nieczytane: `groupId`, `leagueApiId`, `seasonYear`, `finished`, `previousCursor`

#### `GET /api/leaderboard/ladder` → `RankLadder`
- Wywołania: `lib/ranking.ts:38`
- Wysyłane: query: `around`, `cursor`, `family`, `limit`, `scope`, `sport`
- Pola czytane (15/18): `total` (app/(tabs)/ranking/index.tsx:246), `rows` (lib/ranking.ts:61), `rows.userId` (lib/ranking.ts:62), `rows.login` (lib/userProfile.ts:116), `rows.avatar` (lib/userProfile.ts:116), `rows.tier` (lib/rankingDisplay.ts:172), `rows.progress` (lib/rankingDisplay.ts:193), `rows.progress.current` (lib/rankingDisplay.ts:227), `rows.accuracy` (lib/rankingDisplay.ts:192), `rows.position` (lib/rankingDisplay.ts:191), `rows.placeInTier` (lib/rankingDisplay.ts:187), `rows.previousPosition` (lib/rankingDisplay.ts:191), `rows.me` (lib/rankingDisplay.ts:195), `previousCursor` (app/(tabs)/ranking/index.tsx:222), `nextCursor` (app/(tabs)/ranking/index.tsx:221)
- Nieczytane: `sport`, `seasonKey`, `rows.progress.target`

#### `DELETE /api/me/account` → bez treści
- Wywołania: `components/settings/KontoBody.tsx:306`
- Wysyłane: body: `confirm`

#### `GET /api/me/account` → `AccountView`
- Wywołania: `lib/auth.ts:174`, `lib/myProfile.ts:35`
- Pola czytane (8/10): `login` (lib/myProfile.ts:132), `loginGenerated` (lib/auth.ts:185), `loginChangeableFrom` (components/settings/KontoBody.tsx:238), `email` (components/settings/EmailChangeFlow.tsx:178), `loginMethods` (components/settings/EmailChangeFlow.tsx:181), `emailChangeable` (components/settings/KontoBody.tsx:388), `avatarUrl` (lib/myProfile.ts:133), `language` (lib/auth.ts:180)
- Nieczytane: `id`, `createdAt`

#### `POST /api/me/account/email/current/start` → bez treści
- Wywołania: `components/settings/EmailChangeFlow.tsx:418`

#### `POST /api/me/account/email/current/verify` → bez treści
- Wywołania: `components/settings/EmailChangeFlow.tsx:427`
- Wysyłane: body: `code`

#### `POST /api/me/account/email/start` → bez treści
- Wywołania: `components/settings/EmailChangeFlow.tsx:448`
- Wysyłane: body: `email`

#### `POST /api/me/account/email/verify` → `AccountView`
- Wywołania: `components/settings/EmailChangeFlow.tsx:467`
- Wysyłane: body: `code`, `email`
- Pola czytane (8/10): `login` (lib/myProfile.ts:132), `loginGenerated` (lib/auth.ts:185), `loginChangeableFrom` (components/settings/KontoBody.tsx:238), `email` (components/settings/EmailChangeFlow.tsx:178), `loginMethods` (components/settings/EmailChangeFlow.tsx:181), `emailChangeable` (components/settings/KontoBody.tsx:388), `avatarUrl` (lib/myProfile.ts:133), `language` (lib/auth.ts:180)
- Nieczytane: `id`, `createdAt`

#### `POST /api/me/account/export` → bez treści
- Wywołania: `components/DataExportSheet.tsx:116`

#### `PUT /api/me/account/language` → `AccountView`
- Wywołania: `lib/auth.ts:181`
- Wysyłane: body: `language`
- Pola czytane (8/10): `login` (lib/myProfile.ts:132), `loginGenerated` (lib/auth.ts:185), `loginChangeableFrom` (components/settings/KontoBody.tsx:238), `email` (components/settings/EmailChangeFlow.tsx:178), `loginMethods` (components/settings/EmailChangeFlow.tsx:181), `emailChangeable` (components/settings/KontoBody.tsx:388), `avatarUrl` (lib/myProfile.ts:133), `language` (lib/auth.ts:180)
- Nieczytane: `id`, `createdAt`

#### `PUT /api/me/account/login` → `AccountView`
- Wywołania: `components/startFlow/NameStep.tsx:115`, `components/settings/KontoBody.tsx:243`
- Wysyłane: body: `login`
- Pola czytane (8/10): `login` (lib/myProfile.ts:132), `loginGenerated` (lib/auth.ts:185), `loginChangeableFrom` (components/settings/KontoBody.tsx:238), `email` (components/settings/EmailChangeFlow.tsx:178), `loginMethods` (components/settings/EmailChangeFlow.tsx:181), `emailChangeable` (components/settings/KontoBody.tsx:388), `avatarUrl` (lib/myProfile.ts:133), `language` (lib/auth.ts:180)
- Nieczytane: `id`, `createdAt`

#### `GET /api/me/compare/{userId}/fixtures` → `PredictionHistory`
- Wywołania: `lib/memberPredictions.ts:172`
- Wysyłane: path: `userId`; query: obiekt z kodu
- Pola czytane (48/52): `rows` (lib/memberPredictions.ts:83), `rows.fixtureId` (lib/matchDetail.ts:52), `rows.competitionId` (lib/matchDetail.ts:53), `rows.home` (lib/matchDetail.ts:54), `rows.home.id` (app/(tabs)/typy/[matchId].tsx:1172), `rows.home.name` (lib/fixtureDisplay.ts:16), `rows.home.code` (lib/fixtureDisplay.ts:16), `rows.home.crest` (lib/groupDisplay.ts:451), `rows.away` (lib/matchDetail.ts:55), `rows.away.id` (app/(tabs)/typy/[matchId].tsx:1172), `rows.away.name` (lib/fixtureDisplay.ts:16), `rows.away.code` (lib/fixtureDisplay.ts:16), `rows.away.crest` (lib/groupDisplay.ts:451), `rows.kickoffTime` (lib/fixtureDisplay.ts:90), `rows.lockTime` (lib/fixtureDisplay.ts:90), `rows.status` (lib/fixtureDisplay.ts:59), `rows.liveMinute` (lib/fixtureDisplay.ts:218), `rows.liveExtraMinute` (lib/fixtureDisplay.ts:217), `rows.livePeriod` (lib/fixtureDisplay.ts:213), `rows.score` (lib/fixtureDisplay.ts:108), `rows.score.home` (lib/fixtureDisplay.ts:108), `rows.score.away` (lib/fixtureDisplay.ts:108), `rows.round` (lib/dayFixtures.ts:134), `rows.prediction` (lib/fixtureDisplay.ts:245), `rows.prediction.betsPlaced` (lib/fixtureDisplay.ts:254), `rows.prediction.betsTotal` (lib/fixtureDisplay.ts:255), `rows.prediction.exactScoreLabel` (lib/dayFixtures.ts:134), `rows.prediction.resolved` (lib/fixtureDisplay.ts:245), `rows.prediction.points` (lib/dayFixtures.ts:134), `rows.prediction.hits` (lib/fixtureDisplay.ts:257), `rows.bets` (lib/dayFixtures.ts:134), `rows.bets.type` (lib/matchResult.ts:31), `rows.bets.predicted` (lib/groupDisplay.ts:312), `rows.bets.player` (lib/groupDisplay.ts:312), `rows.bets.player.name` (lib/groupDisplay.ts:312), `rows.bets.outcome` (lib/matchResult.ts:32), `rows.bets.result` (lib/groupDisplay.ts:323), `rows.bets.points` (lib/groupDisplay.ts:340), `rows.viewerBets` (lib/dayFixtures.ts:134), `rows.viewerBets.type` (lib/matchResult.ts:31), `rows.viewerBets.predicted` (lib/groupDisplay.ts:312), `rows.viewerBets.player` (lib/groupDisplay.ts:312), `rows.viewerBets.player.name` (lib/groupDisplay.ts:312), `rows.viewerBets.outcome` (lib/matchResult.ts:32), `rows.viewerBets.result` (lib/groupDisplay.ts:323), `rows.viewerBets.points` (lib/groupDisplay.ts:340), `total` (lib/memberPredictions.ts:86), `nextCursor` (lib/memberPredictions.ts:86)
- Nieczytane: `rows.score.penaltyHome`, `rows.score.penaltyAway`, `rows.bets.player.id`, `rows.viewerBets.player.id`

#### `GET /api/me/fixtures/days` → `FixtureDays`
- Wywołania: `lib/dayFixtures.ts:93`
- Wysyłane: query: `month`, `zone`
- Pola czytane (4/6): `markers` (app/(tabs)/typy/index.tsx:455), `markers.date` (app/(tabs)/typy/index.tsx:456), `markers.inMyGroups` (app/(tabs)/typy/index.tsx:459), `markers.elsewhere` (app/(tabs)/typy/index.tsx:458)
- Nieczytane: `month`, `days`

#### `DELETE /api/me/friends/{userId}` → bez treści
- Wywołania: `lib/friends.ts:46`
- Wysyłane: path: `userId`

#### `GET /api/me/friends/{userId}` → `FriendshipView`
- Wywołania: `lib/userProfile.ts:82`
- Wysyłane: path: `userId`
- Pola czytane (5/5): `userId` (lib/friends.ts:49), `login` (lib/userProfile.ts:98), `avatarUrl` (lib/userProfile.ts:99), `state` (lib/friends.ts:49), `since` (lib/friends.ts:49)

#### `PUT /api/me/friends/{userId}` → `FriendshipView`
- Wywołania: `lib/friends.ts:35`
- Wysyłane: path: `userId`
- Pola czytane (5/5): `userId` (lib/friends.ts:49), `login` (lib/userProfile.ts:98), `avatarUrl` (lib/userProfile.ts:99), `state` (lib/friends.ts:49), `since` (lib/friends.ts:49)

#### `GET /api/me/groups` → `GroupInfo`
- Wywołania: `lib/myGroups.ts:16`
- Pola czytane (9/10): `id` (lib/myGroups.ts:23), `name` (lib/groupDisplay.ts:93), `leagueApiIds` (lib/groupDisplay.ts:84), `owner` (lib/useGroupOptions.ts:164), `memberCount` (lib/groupDisplay.ts:106), `memberPreview` (lib/groupDisplay.ts:102), `memberPreview.login` (lib/groupDisplay.ts:103), `memberPreview.avatar` (lib/groupDisplay.ts:104), `myRank` (lib/groupDisplay.ts:108)
- Nieczytane: `memberPreview.userId`

#### `GET /api/me/notification-settings` → `NotificationSettingsView`
- Wywołania: `lib/notificationSettings.ts:18`
- Pola czytane (5/7): `matchStart` (components/settings/NotificationsBody.tsx:66), `matchGoals` (components/settings/NotificationsBody.tsx:67), `matchResults` (components/settings/NotificationsBody.tsx:68), `friends` (components/settings/NotificationsBody.tsx:69), `groups` (components/settings/NotificationsBody.tsx:70)
- Nieczytane: `muted`, `mutedUntil`

#### `PUT /api/me/notification-settings` → `NotificationSettingsView`
- Wywołania: `components/settings/NotificationsBody.tsx:105`
- Wysyłane: body: `request`
- Pola czytane (5/7): `matchStart` (components/settings/NotificationsBody.tsx:66), `matchGoals` (components/settings/NotificationsBody.tsx:67), `matchResults` (components/settings/NotificationsBody.tsx:68), `friends` (components/settings/NotificationsBody.tsx:69), `groups` (components/settings/NotificationsBody.tsx:70)
- Nieczytane: `muted`, `mutedUntil`

#### `GET /api/me/rank` → `RankView`
- Wywołania: `lib/ranking.ts:99`
- Wysyłane: query: `sport`
- Pola czytane (16/24): `tier` (lib/profileDisplay.ts:163), `progress` (lib/profileDisplay.ts:160), `progress.current` (lib/profileDisplay.ts:105), `progress.target` (lib/profileDisplay.ts:105), `windowPredictions` (lib/profileDisplay.ts:252), `windowPoints` (lib/profileDisplay.ts:258), `accuracy` (lib/profileDisplay.ts:648), `peakTier` (lib/profileDisplay.ts:294), `longestPointsStreak` (lib/profileDisplay.ts:653), `season` (lib/profileDisplay.ts:228), `season.kind` (lib/profileDisplay.ts:218), `season.year` (lib/profileDisplay.ts:219), `season.startsOn` (lib/profileDisplay.ts:332), `season.endsOn` (lib/profileDisplay.ts:333), `season.endsAt` (lib/profileDisplay.ts:228), `nextSeasonStartsAt` (lib/rankingDisplay.ts:302)
- Nieczytane: `sport`, `rating`, `settledPredictions`, `windowSize`, `changedAt`, `season.key`, `season.running`, `nextSeasonStartsOn`

#### `GET /api/me/rank/form` → `RankFormDay`
- Wywołania: `lib/myProfile.ts:58`
- Wysyłane: query: `sport`
- Pola czytane (5/5): `date` (lib/profileDisplay.ts:402), `tier` (lib/profileDisplay.ts:403), `progress` (lib/profileDisplay.ts:446), `progress.current` (lib/profileDisplay.ts:105), `progress.target` (lib/profileDisplay.ts:105)

#### `GET /api/me/rank/seasons` → `RankSeasonResult`
- Wywołania: `lib/myProfile.ts:65`
- Wysyłane: query: `sport`
- Pola czytane (7/12): `season` (lib/profileDisplay.ts:331), `season.kind` (lib/profileDisplay.ts:218), `season.year` (lib/profileDisplay.ts:219), `season.startsOn` (lib/profileDisplay.ts:332), `season.endsOn` (lib/profileDisplay.ts:333), `season.endsAt` (lib/profileDisplay.ts:228), `tier` (lib/profileDisplay.ts:334)
- Nieczytane: `season.key`, `season.running`, `peakTier`, `settledPredictions`, `accuracy`

#### `GET /api/me/season-markets` → `SeasonMarketRow`
- Wywołania: `lib/seasonRows.ts:16`
- Pola czytane (10/10): `leagueApiId` (lib/seasonRows.ts:26), `seasonYear` (lib/seasonRows.ts:37), `seasonLabel` (lib/seasonRows.ts:37), `betsPlaced` (lib/seasonDisplay.ts:503), `betsTotal` (lib/seasonDisplay.ts:504), `deadline` (lib/seasonDisplay.ts:506), `deadlineUnknown` (lib/seasonDisplay.ts:517), `resolved` (lib/seasonDisplay.ts:520), `hits` (lib/seasonDisplay.ts:505), `points` (lib/seasonRows.ts:37)

#### `GET /api/me/stats` → `ProfileStats`
- Wywołania: `lib/myProfile.ts:42`
- Wysyłane: query: `sport`
- Pola czytane (3/4): `predictions` (lib/profileDisplay.ts:537), `accuracy` (lib/profileDisplay.ts:534), `points` (lib/profileDisplay.ts:542)
- Nieczytane: `longestPointsStreak`

#### `GET /api/me/stats/competitions` → `CompetitionAccuracy`
- Wywołania: `lib/myProfile.ts:49`
- Wysyłane: query: `sport`
- Pola czytane (5/6): `competitionApiId` (lib/profileDisplay.ts:581), `name` (lib/profileDisplay.ts:582), `accuracy` (lib/profileDisplay.ts:584), `predictions` (lib/profileDisplay.ts:583), `points` (lib/profileDisplay.ts:585)
- Nieczytane: `logo`

#### `GET /api/scoring-rules` → `ScoringRulesView`
- Wywołania: `lib/scoringRules.ts:16`
- Pola czytane (5/10): `exactScore` (lib/scoringRules.ts:22), `winner` (lib/scoringRules.ts:23), `scorer` (lib/scoringRules.ts:24), `assist` (lib/scoringRules.ts:25), `cards` (lib/scoringRules.ts:26)
- Nieczytane: `matchBets`, `seasonMarkets`, `seasonMarkets.type`, `seasonMarkets.league`, `seasonMarkets.decidedByFinal`

#### `GET /api/sports` → `SportView`
- Wywołania: `lib/sportCatalogue.ts:105`
- Pola czytane (5/5): `id` (lib/sportCatalogue.ts:79), `name` (lib/sportCatalogue.ts:79), `category` (lib/sportCatalogue.ts:80), `available` (lib/sportCatalogue.ts:93), `order` (lib/sportCatalogue.ts:77)

#### `GET /api/sports/{id}/competitions` → `CompetitionInfo`
- Wywołania: `lib/sportCatalogue.ts:186`, `lib/sportCatalogue.ts:217`, `app/(tabs)/typy/index.tsx:894`
- Wysyłane: path: `id`
- Pola czytane (18/19): `apiId` (lib/sportCatalogue.ts:160), `name` (lib/seasonDisplay.ts:410), `type` (components/styleguide/components/OverlaysGroup.tsx:659), `logo` (lib/seasonDisplay.ts:411), `countryName` (components/CompetitionPickerSheet.tsx:82), `seasonYear` (lib/sportCatalogue.ts:253), `seasonLabel` (lib/seasonDisplay.ts:410), `hasTable` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:749), `hasKnockout` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:750), `decidedByFinal` (app/(tabs)/typy/dlugoterminowe/[competitionId].tsx:553), `progress` (lib/sportCatalogue.ts:254), `progress.played` (lib/sportCatalogue.ts:255), `progress.roundsPlayed` (lib/groupDisplay.ts:191), `progress.roundsTotal` (lib/groupDisplay.ts:190), `progress.stage` (lib/groupDisplay.ts:192), `progress.stageLabel` (lib/groupDisplay.ts:194), `progress.startsOn` (lib/groupDisplay.ts:187), `progress.endsOn` (lib/sportCatalogue.ts:256)
- Nieczytane: `countryFlag`

#### `GET /api/users/{userId}/rank` → `RankView`
- Wywołania: `lib/userProfile.ts:46`
- Wysyłane: path: `userId`; query: `sport`
- Pola czytane (16/24): `tier` (lib/profileDisplay.ts:163), `progress` (lib/profileDisplay.ts:160), `progress.current` (lib/profileDisplay.ts:105), `progress.target` (lib/profileDisplay.ts:105), `windowPredictions` (lib/profileDisplay.ts:252), `windowPoints` (lib/profileDisplay.ts:258), `accuracy` (lib/profileDisplay.ts:648), `peakTier` (lib/profileDisplay.ts:294), `longestPointsStreak` (lib/profileDisplay.ts:653), `season` (lib/profileDisplay.ts:228), `season.kind` (lib/profileDisplay.ts:218), `season.year` (lib/profileDisplay.ts:219), `season.startsOn` (lib/profileDisplay.ts:332), `season.endsOn` (lib/profileDisplay.ts:333), `season.endsAt` (lib/profileDisplay.ts:228), `nextSeasonStartsAt` (lib/rankingDisplay.ts:302)
- Nieczytane: `sport`, `rating`, `settledPredictions`, `windowSize`, `changedAt`, `season.key`, `season.running`, `nextSeasonStartsOn`

#### `GET /api/users/{userId}/rank/form` → `RankFormDay`
- Wywołania: `lib/userProfile.ts:55`
- Wysyłane: path: `userId`; query: `sport`
- Pola czytane (5/5): `date` (lib/profileDisplay.ts:402), `tier` (lib/profileDisplay.ts:403), `progress` (lib/profileDisplay.ts:446), `progress.current` (lib/profileDisplay.ts:105), `progress.target` (lib/profileDisplay.ts:105)

#### `GET /api/users/{userId}/rank/seasons` → `RankSeasonResult`
- Wywołania: `lib/userProfile.ts:64`
- Wysyłane: path: `userId`; query: `sport`
- Pola czytane (7/12): `season` (lib/profileDisplay.ts:331), `season.kind` (lib/profileDisplay.ts:218), `season.year` (lib/profileDisplay.ts:219), `season.startsOn` (lib/profileDisplay.ts:332), `season.endsOn` (lib/profileDisplay.ts:333), `season.endsAt` (lib/profileDisplay.ts:228), `tier` (lib/profileDisplay.ts:334)
- Nieczytane: `season.key`, `season.running`, `peakTier`, `settledPredictions`, `accuracy`

#### `POST /api/users/{userId}/report` → bez treści
- Wywołania: `lib/report.ts:20`
- Wysyłane: path: `userId`; body: `reason`

#### `GET /api/users/{userId}/stats` → `ProfileStats`
- Wywołania: `lib/userProfile.ts:28`
- Wysyłane: path: `userId`; query: `sport`
- Pola czytane (3/4): `predictions` (lib/profileDisplay.ts:537), `accuracy` (lib/profileDisplay.ts:534), `points` (lib/profileDisplay.ts:542)
- Nieczytane: `longestPointsStreak`

#### `GET /api/users/{userId}/stats/competitions` → `CompetitionAccuracy`
- Wywołania: `lib/userProfile.ts:37`
- Wysyłane: path: `userId`; query: `sport`
- Pola czytane (5/6): `competitionApiId` (lib/profileDisplay.ts:581), `name` (lib/profileDisplay.ts:582), `accuracy` (lib/profileDisplay.ts:584), `predictions` (lib/profileDisplay.ts:583), `points` (lib/profileDisplay.ts:585)
- Nieczytane: `logo`

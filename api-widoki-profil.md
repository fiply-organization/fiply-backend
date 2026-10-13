# api-widoki-profil.md — kontrakt API zakładki „Profil"

> **Co to jest.** Mapa **ekran z `api-widoki-profil.pdf` → endpoint → kształt odpowiedzi**,
> plus lista tego, czego backend nie ma. Powstało z przejrzenia całej planszy Figmy
> („FLOW WIĘCEJ", 1 strona 5307×7753 pt, ~30 ramek: przegląd profilu, ustawienia, „Twoje konto",
> powiadomienia, język) i cross-referencji z kodem (2026-08-22).
>
> **Stan wyjściowy jest prosty: z tej planszy nie ma w backendzie ani jednego endpointu.**
> Wszystko poniżej to albo nowy kod, albo zmiana istniejącego kontraktu.

**Relacja do pozostałych plików — nie duplikuj, nie rozjeżdżaj:**

| Pytanie | Plik |
|---|---|
| **Czego front oczekuje od API w zakładce „Profil"** | **ten plik** |
| Czego front oczekuje w zakładce „Typy" | `api-widoki.md` |
| Jak budujemy (architektura, konwencje, decyzje) | `CLAUDE.md` |
| Co zostało do zbudowania i w jakiej kolejności | `todo.md` §8 |
| Źródło graficzne | `api-widoki-profil.pdf` |

Ten plik **nie prowadzi statusów projektu** — kolumna „stan" mówi tylko, czy piszesz kod od zera,
czy dokładasz pole. Odhaczanie robisz w `todo.md`.

**Legenda stanu:** ✅ jest w kodzie · 🟡 jest, ale nie pokrywa makiety · ❌ nie ma
**Legenda auth:** 🌐 publiczny · 🔒 authenticated

**Uwaga o czytaniu PDF-a:** harness raportuje „18 stron" — to nieprawda, plansza ma **jedną**.
Czytaj przez render PyMuPDF (`page.get_pixmap(clip=...)`), nie przez `Read pages:`.

---

## 1. Mapa ekranów

| # | Ekran / sheet | Endpointy | Stan |
|---|---|---|:--:|
| 1 | **Profil** — nagłówek (avatar, nick, tytuł rangi) | `P1` | ✅ |
| 2 | Profil — przełącznik sportu („Piłka nożna") | `K1` z `api-widoki.md` | 🟡 |
| 3 | Profil — kafel **Rangi** (odznaka, `64/100`, pasek, 3 liczby) | `P2` | ✅ |
| 4 | Profil — **Statystyki** (Typy / Skuteczność / Punkty) | `P3` | ✅ |
| 5 | Profil — **Skuteczność per rozgrywka** (La Liga 100%…) | `P4` | ✅ |
| 6 | Profil — **Historia typów** (osobny ekran, bez makiety) | `P5` | ✅ |
| 7 | Profil — **Odznaki** + „Zobacz wszystkie" | `P6` | ❌ |
| 8 | Profil — **Osiągnięcia** z postępem + „Zobacz wszystkie" | `P7` | ❌ |
| 9 | **Ustawienia** (lista pozycji) | front + `U3`, `U4` | ❌ |
| 10 | **Twoje konto** (avatar, nick, e-mail, eksport, usuń) | `A1` | ✅ |
| 11 | Sheet **Zmień nazwę** → toast | `A2` | ✅ |
| 12 | Sheet **Zmień adres e-mail** → kod 6-cyfrowy → toast | `A3` | ✅ |
| 13 | Sheet **Zmień awatar** | `A4` | ❌ |
| 14 | Sheet **Eksport danych** („Wyślij na e-mail") | `A5` | ❌ |
| 15 | Sheet **Usunąć konto?** (wpisz „Potwierdzam") | `A6` | ✅ |
| 16 | **Powiadomienia** (Włącz / wycisz 15 min … bezterminowo) | `U1` | ✅ |
| 17 | **Zmień język** (Polski / Angielski / Automatyczny) | `U2` | ❌ |
| 18 | **Zasady punktacji rankingowej** | `U3` | ❌ |
| 19 | O nas / Regulamin / Zgłoś błąd / Podziel się opinią | `U4` | ❌ |
| 20 | **Wyloguj się** | `POST /api/auth/logout` | ✅ |

---

## 2. Reguły przekrojowe

- **PR-1. Wszystko user-scoped stoi pod `/api/me/**`.** Nie z gustu: `/api/fixtures/*` pokazało,
  że jednosegmentowa ścieżka cicho wpada w cudze `permitAll` (`CLAUDE.md` §7, `api-widoki.md` R-6).
  `/api/me/**` jest bezpieczne z konstrukcji.
- **PR-2. Żaden kontroler nie mapuje gołego `/api/me`.** `DeviceController` był tak zmapowany
  i został zawężony właśnie po to, żeby nie zagarniać cudzych podścieżek (`CLAUDE.md` §2).
  Konto siedzi więc pod **`/api/me/account`**, nie pod `/api/me`.
- **PR-3. Zero polskiego tekstu w odpowiedziach.** Etykiety („Snajper", „Wytypuj 100 meczów",
  „Ostatnie Typy") renderuje aplikacja ze swoich stringów; backend oddaje klucze i liczby
  (§12 + wzorzec `titleKey`/`bodyKey` z §7c).
- **PR-4. Anty-enumeracja obowiązuje tak samo jak w logowaniu.** Żaden endpoint konta nie może
  potwierdzić, że dany e-mail ma konto (`todo.md` K1, `CLAUDE.md` §7a). **Nick jest wyjątkiem** —
  jest publiczny (widać go w rankingach), więc „nick zajęty" (409) jest w porządku i konieczny.
- **PR-5. Usunięcie konta to anonimizacja, nie `DELETE`** (`CLAUDE.md` §8) — predykcje i punkty
  muszą przeżyć, inaczej rozsypią się rankingi.
- **PR-6. Nowy endpoint = 4 rzeczy naraz:** adnotacje springdoc + reguła (lub świadomy jej brak)
  w `SecurityConfig` + wpis w `SecurityRulesTest` + request w `http/`.

---

## 3. Profil

### `P1` — Nagłówek profilu 🔒 ✅

Avatar, nick, **tytuł rangi** pod nickiem, „⋮" prowadzące do Ustawień.

**Osobnego `GET /api/me/profile` NIE MA i nie powinno być** — nagłówek składa się z dwóch
istniejących odpowiedzi: `A1` daje `login`, `avatarUrl` i `createdAt`, `P2` daje `tier`, który jest
tytułem pod nickiem. Trzeci endpoint tylko sklejałby te dwa i dawał frontowi trzecie miejsce,
w którym te same dane mogą się rozjechać.

Tytuł to **klucz enuma** (`GOLD_3`), nie polski napis (PR-3); nazwy dywizji renderuje aplikacja.

### `P2` — Kafel rangi 🔒 ✅

Makieta: odznaka, nazwa rangi, „64/100 Subtitle", pasek postępu, a pod tym trzy liczby:
**50 Ostatnie Typy · 51% Skuteczność · 340 Punkty**. Trzy liczby to kolejno `windowPredictions`,
`accuracy` i `windowPoints`: wszystkie liczone z tego samego okna rangi (ostatnie `windowSize` rozliczonych
typów meczowych sezonu, `app.rank.window-size`, dziś 50). „Punkty” to suma punktów z typów w oknie
(potrzeba 245, 2026-10-13), nie pasek i nie suma sezonu.

```
GET /api/me/rank?sport=football
→ { sport, tier, rating, progress: { current, target }, settledPredictions, windowPredictions,
    windowSize, windowPoints, accuracy, changedAt, peakTier, season: { key, kind, year, startsOn, endsOn, running }, nextSeasonStartsOn }

GET /api/me/rank/history   → [ { seasonKey, previousTier, tier, direction: FIRST|UP|DOWN, rating, changedAt } ]
GET /api/me/rank/form      → 7 × { date, tier, progress }   (ostatni dzień = dziś; poza sezonem tier i progress null)
GET /api/me/rank/seasons   → [ { season, tier, peakTier, settledPredictions, accuracy } ]   (zamknięte sezony)
GET /api/users/{userId}/rank/**   → to samo dla współczłonka grupy; obcy dostaje 404
```

**Model od 2026-09-29** (projekt analityka przyjęty przez usera bez zmian, `CLAUDE.md` §11
„Rozstrzygnięte 2026-09-29”). Drabinka ma dalej **27 progów**: `UNRANKED`, Brąz/Srebro/Złoto/Platyna/
Diament po pięć dywizji, `MASTER`.

**`rating` to pasek w dywizji, 0–100**, i jest tą samą liczbą co `progress.current`. Rośnie, gdy
skuteczność gracza z okna 50 ostatnich rozliczonych typów meczowych bije to, czego oczekuje jego
dywizja, i spada, gdy nie bije. Przy 100 gracz wchodzi dywizję wyżej z paskiem 0 (i przez 8 typów
nie spadnie), poniżej 0 schodzi dywizję niżej z paskiem 75.

**Do 15 rozliczonych typów w sezonie gracz jest `UNRANKED`**, a `progress` liczy typy „x/15”, nie
pasek. Piętnasty typ umieszcza go w dywizji (najwyżej Złoto 5) z paskiem 50.

**`accuracy` to punkty ÷ maksimum z tego samego okna** (`P3` liczy tak samo, ale z całego dorobku),
więc trzy liczby kafla mówią o tym samym zbiorze typów. `null`, dopóki w sezonie nic nie jest rozliczone.
Rynki sezonowe i `VOID` do rangi nie wchodzą.

**Ranga żyje w sezonach**: jesień 1.08–31.12, wiosna 1.01–30.06 (w roku mundialu, Euro albo Copa
América wiosna trwa do dnia finału, najdalej do 31.07). Lipiec to przerwa: karta pokazuje zakończoną
wiosnę z `season.running = false`, a `nextSeasonStartsOn` mówi, kiedy rusza jesień. Każdy sezon zaczyna
się od `UNRANKED`. `season.key` („2026-AUTUMN”) jest identyfikatorem, napis „Sezon jesienny 2026” składa
aplikacja z `kind` i `year`.

**Historia zapisuje wyłącznie zmiany progu**, w obie strony, i niesie `seasonKey`, bo obejmuje wszystkie
sezony. `direction` mówi wprost `FIRST`/`UP`/`DOWN`, żeby front nie porównywał enumów po `ordinal`.
`peakTier` to najwyższa ranga **w bieżącym sezonie**; najwyższą z poprzednich daje `/seasons`.

**Dlaczego to osobny moduł `ranks`, a nie `users`:** typy należą do `predictions`, a `users`
nie może o nie zapytać, bo `predictions` już zależy od `users` i strzałka z powrotem zamknęłaby
cykl. `ranks` zależy od `predictions` acyklicznie i czyta jedną wąską metodę
`PlayerFormApi.settledMatchBets`. Przeliczenie wisi na istniejącym `UserPointsRecalculatedEvent`,
a `UserDeletedEvent` kasuje rangę razem z kontem.

### `P3` — Statystyki (życiowe, per sport) 🔒 ✅

Makieta: **156 Typy · 57% Skuteczność · 2 340 Punkty** + wejście w „Historia typów".

```
GET /api/me/stats?sport=football
→ { predictions: 156, accuracy: 0.57, points: 2340, longestPointsStreak: 7 }
```

**Aktualne definicje są w `CLAUDE.md` §5** — akapit niżej opisuje stan z 2026-08-22: od tamtej pory
`predictions` liczy tylko rozliczone typy, `accuracy` to punkty ÷ maksimum (K70), a `longestPointsStreak`
(2026-09-29) to najdłuższa seria meczów, na których typy dały razem co najmniej punkt.

**Zrobione 2026-08-22.** `predictions` liczy to trzema agregatami w SQL (`tallyByUser`,
`tallyByFixture`, `tallyByLeague`), nie wciąganiem typów do pamięci.
`predictions` = wszystkie postawione zakłady, `points` = suma `global_points`,
`accuracy` = **trafione / rozliczone, z pominięciem VOID** (decyzja `D-8`) i **`null`**, dopóki nic
nie jest rozliczone — front ma ukryć wiersz, nie pokazać 0% (`CLAUDE.md` §6).
`sport` jest przyjmowany i walidowany; nieznana wartość to 400, nie cicha pustka.

### `P4` — Skuteczność per rozgrywka 🔒 ✅

Makieta: lista rozgrywek z paskiem i procentem (La Liga 100%, Premier League 85%, Serie A 75%).

```
GET /api/me/stats/competitions?sport=football
→ [ { competitionApiId, name, logo, accuracy: 0.85, predictions: 20 } ]
```

**Zrobione 2026-08-22 bulk-portem, nie denormalizacją** (`D-6`). Typy meczowe mają
`league_api_id NULL` (CHECK `ck_user_predictions_scope` w `V5`), a join do `fixtures` przez granicę
modułu łamie §2a.1 — więc doszło `FixturePort.leaguesOf(...)` nad nowym
`FootballApi.fixtureLeagues(...)`: jedno zapytanie na odczyt, zero zmian w schemacie. Wariant
z kopiowaniem ligi na predykcję odrzucony, bo tworzy drugie źródło prawdy, które rozjeżdża się
przy przepięciu meczu do innej rozgrywki.

Wiersz **łączy typy meczowe z rynkami sezonowymi tej samej rozgrywki** — to jedna skuteczność
w danej lidze, nie dwie. Rozgrywka bez **rozliczonego** typu **wypada z listy** zamiast pokazywać
0% (ta sama reguła co `null` w `P3`). Sort: skuteczność malejąco, potem liczba typów, potem nazwa.
`predictions` w wierszu to **mianownik procentu** (typy rozliczone), żeby liczba i pasek mówiły
o tym samym.

### `P5` — Historia typów 🔒 ✅

Osobny ekran, **makiety nie ma** — kontrakt z minimum tego, co widać w wejściu.

```
GET /api/me/predictions?limit=&cursor=
→ { rows: [ CompetitionFixture ], total, nextCursor }
```

**`total` weszło 2026-09-13** — to liczba w wierszu „Historia typów" na profilu. Liczy **mecze**
(`count(distinct fixture_api_id)`), czyli dokładnie tyle wierszy, ile gracz zobaczy po wejściu;
`ProfileStats.predictions` z `P3` liczy **zakłady** i jest z natury większe, więc nie nadaje się
na tę pozycję. Wraca na każdej stronie, nie tylko pierwszej.

**Zrobione 2026-08-22, sortowanie po dacie meczu** (decyzja usera, `D-9`).

**Wiersz to ten sam `CompetitionFixture`, co lista meczów rozgrywki** — front rysuje historię
i katalog jednym komponentem, a backend jednym mapowaniem. Karta niesie mój `Summary`
(`betsPlaced`, `points`, `resolved`), bo to są z definicji mecze, które obstawiłem.

**Jak to sortujemy bez denormalizacji kickoffu:** `predictions` bierze swoje `fixture_api_id`
(jedno zapytanie), a **`football` sortuje i tnie stronę** — nowy `FixturePort.listFixturesNewestFirst`
nad `FootballApi.fixturesNewestFirst`. Kickoff zostaje w module, który nim włada; kopia
w `user_predictions` rozjeżdżałaby się przy przełożeniu meczu, a `shared` nie ma zdarzenia
„mecz przeniesiony", więc nie byłoby czym jej naprawiać.

**Kursor jest keysetowy**, nie offsetowy: `<kickoffEpochMilli>:<fixtureApiId>`, opaque dla klienta,
`order by kickoff desc, apiId desc`. Offset tutaj **nie mógł** zostać — `Pageable` liczy strony,
więc cursor niebędący wielokrotnością `limit` po cichu przeskoczyłby rekordy. Nieznany kursor = 400.
Wspólne `Pagination.pageSize/offset` wyciągnięte z `MatchRankingService` przy okazji, żeby trzecia
kopia tego kodu nie powstała.

**Rynków sezonowych tu nie ma** — nie mają daty meczu, którą można by sortować; listuje je
`GET /api/me/season-markets` per rozgrywka.

⚠️ **Znany koszt:** lista `fixture_api_id` gracza leci do `IN (...)` przy każdej stronie. Przy
MVP-owych wolumenach to nic; gdyby kiedyś zaczęło ciążyć, wraca temat kickoffu po stronie
`predictions` — ale wtedy z jawnym zdarzeniem o przełożeniu meczu, nie po cichu.

### `P6` — Odznaki 🔒 ❌ · `P7` — Osiągnięcia 🔒 ❌

Makieta: cztery kafelki odznak + „Zobacz wszystkie"; niżej lista osiągnięć z opisem i postępem
(„Snajper — Wytypuj 100 meczów — 0/10").

```
GET /api/me/badges         → [ { key, earnedAt, iconUrl } ]
GET /api/me/achievements   → [ { key, progress: { current, target }, earnedAt } ]
```

**Tabel nie ma** — `Achievement`/`UserAchievement` są w `CLAUDE.md` §4 jawnie na liście
„planowane, NIE istnieją". Brakuje katalogu, silnika postępu i źródła zdarzeń.
To materiał na **osobny moduł** karmiony zdarzeniami, nie na dokładkę do `predictions`:
ten ma już pięć zależności, a `architektura-przeglad.md` §2 mówi wprost, że szósta jest
sygnałem do rozmowy o nowym module. Zakres i lista osiągnięć — decyzja produktowa (`O-3`).

> **Uwaga do makiety:** „Wytypuj 100 meczów" z licznikiem `0/10` — liczby się nie zgadzają,
> najpewniej placeholder w Figmie. Do potwierdzenia przy ustalaniu listy osiągnięć.

---

## 4. Twoje konto

### `A1` — Podgląd konta 🔒 ✅

```
GET /api/me/account
→ { id, login, loginGenerated, email, loginMethods, emailChangeable, avatarUrl, language, createdAt }
```

**`loginMethods` i `emailChangeable` weszły 2026-09-13** — wiersz z adresem ma się narysować bez
zgadywania. `loginMethods` to **lista** (`EMAIL`, `GOOGLE`, `APPLE`), a nie jedna wartość, bo konto
założone mailem i później zalogowane dostawcą o tym samym zweryfikowanym adresie **ma obie**
tożsamości i adres dalej wolno mu zmieniać. Warunek na przycisk „Zmień" to `emailChangeable`;
`loginMethods` służy do napisania, czyje to konto („Konto założone przez Google").

**Zrobione 2026-08-22.** Powód osobnego endpointu: front ma wprawdzie claimy
`preferred_username`/`email` w access tokenie, ale token żyje 15 minut i **po zmianie nicku kłamie
do czasu refreshu**, a ekran ma pokazywać prawdę zaraz po zapisie.

**`loginGenerated` mówi, że onboarding jest niedokończony** (2026-09-06). `TokenResponse.newUser`
jest prawdziwy **dokładnie raz** — przy logowaniu, które założyło konto — więc gracz, który zamknął
aplikację na ekranie nazwy, zostawał z `jokielpatryk` wygenerowanym z maila i nie było już żadnego
sygnału, żeby do tego wrócić. Flaga siedzi w bazie, więc przeżywa reinstalację i drugie urządzenie;
gaśnie przy pierwszym zapisie własnego nicku (`A2`) i nigdy nie wraca.

### `A2` — Zmiana nicku 🔒 ✅

```
PUT /api/me/account/login   { login }
→ 200 AccountView          | 409 gdy zajęty | 400 gdy format zły
```

**Zrobione 2026-08-22, wzorzec poszerzony 2026-09-05.** Reguły: 3–20 znaków, litery **dowolnego
alfabetu**, cyfry, spacja, myślnik, kropka, podkreślenie, bez spacji na brzegach — „Paweł"
i „Anna-Maria" przechodzą. Unikalność pilnuje `uq_users_login` (sprawdzenie **i** złapany
`DataIntegrityViolationException` na wyścig), zapis tego samego nicku jest no-opem (200).
409 jest tu **dozwolone** mimo PR-4 — nick jest publiczny.

⚠️ **Nick wygenerowany przy zakładaniu konta zawsze przejdzie przez ten wzorzec** (poprawione
2026-09-06). Generator ucinał na 40 znakach, a ten endpoint przyjmuje 20, więc długi adres e-mail
dawał konto z nazwą, której **własny endpoint nie chciał przyjąć z powrotem** — podstawienie
obecnej nazwy jako wartości początkowej pola kończyło się 400 na czymś, czego gracz nigdy nie
wybrał. Można bezpiecznie prefillować pole wartością z `A1`.

### `A3` — Zmiana adresu e-mail 🔒 ✅

**Cztery kroki (rozszerzone 2026-09-13 na prośbę frontu), dokładnie jak na makiecie:**

```
POST /api/me/account/email/current/start   {}               → 200 | 409 (reason)
POST /api/me/account/email/current/verify  { code }         → 204 | 401 | 409 (reason)
POST /api/me/account/email/start           { email }        → 200 (zawsze) | 409 (reason)
POST /api/me/account/email/verify          { email, code }  → 200 AccountView | 401 | 409
```

Kroki 1–2 dowodzą, że gracz **ma dostęp do obecnego adresu**, zanim wolno mu podać nowy: skradziona
sesja nie może samodzielnie wyprowadzić adresu z konta. Potwierdzenie żyje `app.auth.email-change-ttl`
(domyślnie 30 min) i jest **zużywane** przy kroku 4, więc kolejna zmiana zaczyna się od nowa.
Kroki 3–4 wywołane bez tego dają **409 z polem `reason`**, żeby nie trzeba było czytać `detail`:

| `reason` | Znaczenie |
|---|---|
| `CURRENT_EMAIL_NOT_CONFIRMED` | nie przeszedł krok 2 (albo potwierdzenie wygasło) |
| `PROVIDER_OWNS_EMAIL` | konto loguje się wyłącznie przez Apple/Google — adresem włada dostawca |

⚠️ **Konto społecznościowe nie zmieni adresu i to jest poprawka, nie ograniczenie.** Wcześniej
`users.email` dawało się przepisać kontu z Google: `repointEmailIdentity` po cichu nic nie robił
(nie ma czego przepinać), więc przy następnym logowaniu Google przysyłał **stary** adres i konto
rozjeżdżało się z dostawcą. Dziś wszystkie cztery kroki sprawdzają, czy konto ma tożsamość `EMAIL`.
Front nie musi tego trafiać po 409 — `A1` mówi to wprost (`emailChangeable`, `loginMethods`).

**Kod z kroku 3 leci na NOWY adres** — to on ma zostać potwierdzony. Trzy rzeczy,
które musiały wejść razem, inaczej robi się dziura w logowaniu:

1. **Osobny cel kodu.** `email_login_codes` nie ma dziś kolumny `purpose` ani `user_id`, więc kod
   „zmiany maila" byłby **wprost kodem logowania** na ten adres, a kod logowania pozwalałby
   przejąć cudzy adres. Dokładamy `purpose` + `user_id` i weryfikujemy oba.
2. **Przepięcie tożsamości.** Dla providera `EMAIL` `user_identities.subject` **jest** adresem.
   Sama zmiana `users.email` zostawiłaby stary adres jako działający login (
   `findByProviderAndSubject` dalej go znajduje). Subject przepinamy w tej samej transakcji.
3. **Anty-enumeracja (PR-4).** Adres należący do kogoś innego: `start` i tak zwraca 200,
   ale **maila nie wysyłamy**, a `verify` oddaje neutralne „Invalid or expired code". Front nie
   odróżni „zajęty" od „zły kod" — i o to chodzi.
   ⚠️ Od 2026-09-06 dla takiego adresu **kod jednak powstaje w bazie**, tylko nikt go nie dostaje.
   Bez tego wiersza `codeExpired` (niżej) zdradzałby, które adresy są wolne: adres wolny po
   dziesięciu minutach odpowiadałby „wygasł", a zajęty „zły kod". Reguła „zajęty adres nie dostaje
   maila" zostaje bez zmian.

**Co dokładnie wraca z `verify`** (2026-09-06 — wcześniej trzeba było to wyczytać z kodu):
401 `ProblemDetail` z dwoma dodatkowymi członami, **oba zadeklarowane w schemacie**:

| Człon | Znaczenie |
|---|---|
| `attemptsLeft` | ile prób zostało, od 5 w dół. Liczy się dla **każdego** adresu, także takiego, do którego świadomie nie wysłaliśmy kodu — inaczej samo pole zdradzałoby istnienie konta |
| `codeExpired` | `true` = kod był, ale minęło jego 10 minut → „poproś o nowy". `false` = cyfry są złe → „popraw". Dwie różne czynności dla gracza, więc dwa różne komunikaty |

Ekran kodu ma więc **jeden** stan błędu z licznikiem, a nie sześć wymyślonych.

**Limit wysyłek jest podwójny** (2026-09-06): 20 zapytań na minutę z jednego IP na wszystko pod
`/api/auth/` i `/api/me/account/email/`, **oraz 5 wysyłek na godzinę na adres** (`app.auth.code-sends`).
Ten drugi jest nowy — wcześniej jednym adresem dało się zasypać czyjąś skrzynkę, rozkładając
wysyłki w czasie. Oba odpowiadają `429` z nagłówkiem **`Retry-After`** (sekundy) i oba są dziś
zadeklarowane w kontrakcie, więc odliczanie na ekranie ma czym się zasilić. Licznik chodzi per
adres niezależnie od tego, czy konto istnieje.

### `A4` — Zmiana awatara 🔒 ❌

`users.avatar_url` **jest w bazie od `V2`, ale nikt go nie zapisuje** — kolumnę czytają tylko
trzy `UsersDirectoryAdapter`. Brakuje **całej ścieżki zapisu i storage'u**; w projekcie nie ma
żadnego magazynu plików. Do decyzji (`O-4`): upload własnego zdjęcia (S3/dysk + limit rozmiaru,
walidacja typu, skalowanie) czy zestaw gotowych awatarów (`PUT /api/me/account/avatar {key}`,
zero infrastruktury). Makieta nie rozstrzyga — pokazuje samo „Zmień awatar".

### `A5` — Eksport danych (RODO) 🔒 ❌

Makieta obiecuje wprost: **JSON, link mailem na adres konta, w ciągu 48 h**, zakres „Dane konta
i profil / Historia typów i punktacja / Rangi, statystyki i osiągnięcia / Grupy i wiadomości".

```
POST /api/me/account/export → 202 { requestedAt }
```

Zadanie asynchroniczne: zebranie danych **z kilku modułów** (a więc przez ich API, nie SQL-em po
cudzych tabelach — §2a.1), zapis pliku, mail z linkiem o ograniczonej ważności. Wymaga storage'u
(ten sam problem co `A4`) i decyzji o retencji linku (`O-5`).

⚠️ **„Grupy i wiadomości" — wiadomości w projekcie nie istnieją.** Nie ma czatu, encji ani
modułu. Albo to zapowiedź funkcji, albo tekst do poprawy w Figmie. Do potwierdzenia.

### `A6` — Usunięcie konta 🔒 ✅

Makieta: wpisz „Potwierdzam" → `Usuń konto`.

```
DELETE /api/me/account   { confirmation }   → 204
```

**Zrobione 2026-08-22, wariant „B + A" (decyzja usera, `D-10`).**

Co robi backend: `status = DELETED`, anonimizacja `login`/`email`/`avatar_url`, **kasacja
`user_identities`** (żaden dostawca nie wejdzie już na to konto), rewokacja wszystkich refresh
tokenów. `user_predictions` i punkty **zostają** (PR-5).

**Sprzątanie w innych modułach idzie zdarzeniem, nie zapytaniem.** `users` nie może zapytać
`groups`, czy usuwany jest gdzieś właścicielem — `groups` już zależy od `users`, więc odwrotna
strzałka to cykl i czerwone `ModularityTests`. Dlatego `users` publikuje `UserDeletedEvent`,
a dalej: `groups` **rozwiązuje grupy, w których usunięty był właścicielem** i kasuje pozostałe
członkostwa, `notifications` kasuje device-tokeny i ustawienia.

**Świadoma ochrona jest po stronie klienta:** `GET /api/me/groups` zwraca odtąd `owner`, więc
aplikacja mówi „jesteś właścicielem 2 grup, przekaż je albo rozwiąż", zanim w ogóle pokaże sheet.
Zdarzenie to **siatka bezpieczeństwa** na wypadek pominięcia frontu — grupa-widmo, której nikt nie
może prowadzić, jest gorsza niż grupa rozwiązana.

**Potwierdzenie: flaga, nie słowo.** Makieta każe wpisać „Potwierdzam", ale to guard aplikacji;
API bierze `{ "confirm": true }`, bo aplikacja jest lokalizowana (`U2`) i polskie słowo przestałoby
pasować po przełączeniu języka.

⚠️ **Świadoma luka:** access token żyje do 15 minut, więc usunięte konto może jeszcze przez ten
czas wołać API. Refresh jest już rewokowany, więc sesja się nie przedłuży. Zamknięcie tego wymaga
listy unieważnionych tokenów — osobna decyzja, gdy ktoś uzna, że warto.

---

## 5. Ustawienia

### `U1` — Powiadomienia ✅ — **kontrakt wyrównany z makietą 2026-08-22**

Makieta to **jedna lista radio**: `Włącz` / `Wyłącz na 15 / 45 / 90 minut` / `12 godzin` /
`24 godziny` / `na czas nieokreślony`. Kod miał **dwa przełączniki kategorii**
(`match_goals`, `match_results`), których makieta w ogóle nie pokazuje — doszło więc wyciszenie
jako **druga oś**, a nie zamiast nich.

```
GET    /api/me/notification-settings        → { matchGoals, matchResults, muted, mutedUntil }
PUT    /api/me/notification-settings        { matchGoals, matchResults }
PUT    /api/me/notification-settings/mute   { minutes }   (null = bezterminowo)
DELETE /api/me/notification-settings/mute                  (= „Włącz")
```

**Kategorie zostają** — makieta ich nie usuwa, tylko nie rysuje; wyrzucenie działającej funkcji
z powodu ekranu, który jej nie pokazuje, byłoby regresją.
**Termin wyciszenia liczy serwer** z `minutes` — klient nie podaje daty, bo jego zegar nie jest
naszym źródłem prawdy. Model: `muted BOOLEAN` + `muted_until TIMESTAMPTZ NULL`
(`muted && (mutedUntil == null || now < mutedUntil)`), więc wyciszenie **wygasa samo**, bez joba.

### `U2` — Zmień język ❌

Polski / Angielski / **Automatyczny (polski)**. Pushe idą kluczami lokalizacyjnymi, więc renderuje
je klient ✅ — ale **maile z kodem generujemy my i są po angielsku** („Your sign-in code").
Jeśli mają iść w języku usera: kolumna `users.language` + wybór szablonu. Jeśli nie — to ustawienie
jest w całości frontowe i backend nie robi nic (`O-7`).

### `U3` — Zasady punktacji rankingowej ❌

`point_rulesets` istnieje (jeden wiersz `Default`), ale nie jest nigdzie wystawiony.
Do decyzji: statyczny tekst w aplikacji czy `GET /api/scoring-rules` 🌐 (wtedy front nie rozjedzie
się z faktyczną punktacją po zmianie rulesetu).

### `U4` — Zgłoś błąd / Podziel się opinią / O nas / Regulamin ❌

Jeśli to linki (mailto, store, strona) — backend nie robi nic i tak to zostawiamy.
Jeśli „Zgłoś błąd" ma trafiać do nas: endpoint + rate-limit + zero PII w logach.
Domyślnie zakładamy **linki** i nie budujemy nic (`O-8`).

### `U5` — „Made in Poland – v1.0.1"

Wersja aplikacji, w całości front.

---

## 6. Co ta plansza mówi o istniejącym kodzie

- **Piąta kopia `CurrentUserPort`.** Konto potrzebuje `sub` z JWT, a `users` jako jedyny moduł
  nie ma dziś adaptera. `architektura-przeglad.md` §3 prosił, żeby zapisać decyzję **zanim dojdzie
  piąta kopia** — właśnie doszła. Na razie idziemy **wariantem A** (kopia + jawna nazwa beana,
  spójnie z resztą), ale to zostaje na stole (`O-9`).
- **`SportController.SPORTS` to lista jednoelementowa**, a profil ma przełącznik sportu i podpisy
  „Piłka nożna" pod każdą sekcją. Parametr `sport` przyjmujemy od razu (i walidujemy),
  żeby dołożenie drugiego sportu nie łamało kontraktu.
- **`email_login_codes` nie zna celu ani właściciela kodu** — patrz `A3`.
- **Nic nie zapisuje `avatar_url`** — patrz `A4`.

---

## 7. Decyzje

### Przyjęte przy pisaniu tego dokumentu (2026-08-22)

| # | Decyzja | Dlaczego |
|---|---|---|
| `D-1` | Konto pod **`/api/me/account`**, nie `/api/me` | goły `/api/me` zagarnia cudze podścieżki (PR-2) |
| `D-2` | Kod zmiany maila leci **na nowy adres**, ma własny `purpose` i `user_id` | inaczej kod zmiany = kod logowania (`A3`) |
| `D-3` | Zajęty adres → `start` 200 bez maila, `verify` neutralne 401 | PR-4, ta sama własność co `/api/auth/email/start` |
| `D-4` | Wyciszenie: `muted` + `muted_until`, termin liczy **serwer** z `minutes` | zegar klienta nie jest źródłem prawdy; wygasa bez joba |
| `D-5` | Kategorie powiadomień **zostają** obok wyciszenia | makieta ich nie usuwa, tylko nie rysuje |
| `D-6` | Skuteczność per rozgrywka przez **bulk-port do `football`**, nie przez denormalizację ligi | liga meczu należy do `football`; kopia rozjedzie się przy przepięciu meczu |
| `D-7` | Odznaki i osiągnięcia to **osobny moduł**, nie dokładka do `predictions` | `predictions` ma już 5 zależności (`architektura-przeglad.md` §2) |
| `D-8` | **Skuteczność liczymy per zakład, a VOID wypada z mianownika** (decyzja usera 2026-08-22) | mecz odwołany nie jest błędem gracza; „trafione" = `result = WON`, czyli `EXACT_HIT`, `WINNER_HIT` i `HIT` razem |
| `D-9` | **Historia typów sortowana po dacie meczu** (decyzja usera 2026-08-22), stronicowana keysetem po stronie `football` | „historia" znaczy dla gracza kolejność rozgrywania, nie kolejność klikania; kickoff zostaje w module, który nim włada |
| `D-10` | **Usunięcie konta: front blokuje, zdarzenie sprząta** (decyzja usera 2026-08-22) | nikt nie traci grupy przez cudze kliknięcie, a API i tak nie zostawia grupy bez właściciela, gdy front zostanie pominięty |
| `D-11` | **Ranga z okna 50 ostatnich typów** (decyzja usera 2026-08-22); od 2026-09-29 pasek dywizji i sezony rang zamiast progów z wzoru | ranga ma mówić o formie, nie o stażu; skoro może spaść, historia zmian jest osobnym bytem, a parametry w konfiguracji pozwalają stroić balans bez migracji |

### Otwarte — dopytaj przed implementacją

> **Wszystkie rozstrzygnięte 2026-08-29.** Odpowiedzi i uzasadnienia: `CLAUDE.md` §11, sekcja
> „Rozstrzygnięte 2026-08-29"; co z nich wynika do napisania: `todo.md` §4. Lista niżej zostaje
> jako zapis tego, **o co pytaliśmy** — nie zaczynaj od niej pracy.

- ~~**`O-1` Model rang**~~ — **ROZSTRZYGNIĘTE 2026-08-22**, patrz `D-11`.
- ~~**`O-2` Definicja „skuteczności"**~~ — **ROZSTRZYGNIĘTE 2026-08-22**, patrz `D-8`.
- **`O-3` Lista osiągnięć i odznak.** Co dokładnie, jakie progi, czy odznaka = ukończone
  osiągnięcie, czy osobny byt (makieta pokazuje dwie sekcje).
- **`O-4` Awatar:** upload własny (storage!) czy zestaw gotowych.
- **`O-5` Eksport danych:** gdzie ląduje plik, jak długo żyje link, co dokładnie obejmuje
  (i co z „wiadomościami", których nie ma).
- ~~**`O-6` Usunięcie konta a własność grupy**~~ — **ROZSTRZYGNIĘTE 2026-08-22**, patrz `D-10`.
- **`O-7` Język:** kolumna w `users` (maile w języku usera) czy ustawienie czysto frontowe.
- **`O-8` „Zgłoś błąd":** link czy endpoint.
- **`O-9` `CurrentUserPort`:** piąta kopia zostaje (wariant A) czy przenosimy do `config`/`shared`
  (wariant B, `architektura-przeglad.md` §3). **Piąta kopia już powstała** — `users` dostał własny
  adapter przy `A1`, bo bez niego konto nie zna zalogowanego gracza.
- ~~**`O-10` Historia typów — po czym sortujemy**~~ — **ROZSTRZYGNIĘTE 2026-08-22**: po dacie
  meczu, patrz `D-9`.

---

## 8. Kolejność robót

Etapy dobrane tak, żeby **nic w pierwszym nie czekało na decyzję produktową**.

1. ~~**Konto — rdzeń** (`A1`, `A2`, `A3`) + **wyciszenie powiadomień** (`U1`)~~ —
   **ZROBIONE 2026-08-22.**
2. ~~**Statystyki profilu** (`P3`, `P4`, `P5`)~~ — **ZROBIONE 2026-08-22** (`D-8`, `D-6`, `D-9`).
3. ~~**Ranga** (`P1`, `P2`)~~ — **ZROBIONE 2026-08-22** (`D-11`), razem z historią rang.
4. **Odznaki i osiągnięcia** (`P6`, `P7`) — po `O-3`, nowy moduł. ⬅ **następne w kolejce**
5. **Usunięcie konta** (`A6`) — **ZROBIONE 2026-08-22** (`D-10`).
6. **Awatar i eksport danych** (`A4`, `A5`) — po `O-4` i `O-5`; oba wymagają magazynu plików,
   którego projekt nie ma.

*Podstawa: `api-widoki-profil.pdf` (plansza „FLOW WIĘCEJ") + cross-reference z kodem
gałęzi `feature/passwordless-auth`, 2026-08-22.*

# architektura-przeglad.md — przegląd architektoniczny, 2026-08-02

> **Dokument archiwalny.** Wszystko poza jedną pozycją zostało zrobione; otwarty został tylko
> `CurrentUserPort` (§3), i ten wisi w `todo.md`. Trzymamy to jako zapis *dlaczego* struktura
> wygląda, jak wygląda, i gdzie przebiegają linie cięcia, gdyby przyszło dzielić moduły.

> **Po co to jest.** Przegląd całego projektu pod kątem **struktury**, nie poprawności
> pojedynczych zmian. Diff-review tego nie złapie: każdy commit z osobna był sensowny,
> a problemy poniżej powstały z **sumy** dobrych decyzji.
>
> **Jak czytać.** Każda pozycja ma: co jest, dlaczego to problem (albo dlaczego NIE jest),
> i co konkretnie zrobić. Pozycje **P** = zrób, **R** = rozważ, **OK** = zbadane, nic nie rób.
> Nie rób wszystkiego naraz — kolejność w §7.
>
> **Czego tu nie ma:** przeglądu poprawności linii po linii. Na to jest `/code-review ultra`
> na diffie gałęzi. Ten dokument i tamten przegląd się **uzupełniają**, nie zastępują.

---

## 1. Stan faktyczny (zmierzony, nie z pamięci)

| moduł | pliki | linie | zależy od |
|---|--:|--:|---|
| `football` | 129 | 5365 | `shared` |
| `predictions` | 69 | 2807 | `shared`, `football`, `groups`, `users`, `notifications` |
| `users` | 46 | 1270 | `shared` |
| `groups` | 33 | 829 | `shared`, `users` |
| `notifications` | 22 | 544 | `shared` |
| `leaderboard` | 16 | 387 | `shared`, `users`, `groups` |
| `scoring` | 11 | 201 | `shared`, `predictions`, `football`, `groups` |
| `shared` | 11 | 83 | — |
| `config` | 8 | 222 | (nie jest modułem Modulitha) |

Kod produkcyjny: **346 plików / 11 721 linii**. Testy: **67 plików / 6 280 linii**, 358 testów.

Graf zależności (strzałka = „zależy od"):

```
scoring ────► predictions ────► football
   │               ├──────────► groups ────► users
   │               ├──────────► users
   │               └──────────► notifications
   └───────────► football, groups

leaderboard ──► users, groups
wszyscy ──────► shared
```

Graf jest **acykliczny** i `ApplicationModules.verify()` jest zielony. To nie jest bałagan —
to jest struktura, która zaczyna się przechylać w jedną stronę.

---

## 2. P1 — `predictions` jest hubem i rośnie najszybciej

**Co jest.** `predictions` zależy od **pięciu** modułów (wszystkich poza `scoring`
i `leaderboard`) i trzyma dziewięć serwisów:

```
PredictionCommandService        zapis typu meczowego
PredictionQueryService          mój typ, lista meczów, liczniki, dni kalendarza, wynik
PredictionDistributionService   rozkład % + marker live
MatchRankingService             ranking meczu
PredictionComparisonService     porównanie head-to-head
SeasonMarketService             lista rynków sezonowych + zakładka „Długoterminowe"
SeasonPredictionCommandService  zapis typów sezonowych
SeasonMarketResolver            rozliczanie rynków sezonowych
PredictionNotifier              decyzja, kogo powiadomić
```

**Dlaczego to problem.** `CLAUDE.md` §2a mówi: *projektuj każdy moduł tak, jakby jutro miał
wyjechać na własny serwis*. `predictions` dziś **nie wyjedzie** — pociągnąłby za sobą pół
aplikacji. Każda z pięciu zależności z osobna była uzasadniona (i wciąż jest), ale suma
oznacza, że `predictions` stał się miejscem, gdzie ląduje wszystko, co „dotyczy usera i meczu".

**Dlaczego NIE panikować.** Nie ma tu cyklu, granice są egzekwowane testem, a każda zależność
idzie przez port z lokalnym rekordem widoku (§2a.3). To jest *dobrze zbudowany* hub. Problem
jest trajektorią, nie stanem.

**Co zrobić.** Nie rozbijać teraz. Zamiast tego **postawić granicę na przyszłość**:

- Zanim dołożysz `predictions` **szóstą** zależność — zatrzymaj się i zapytaj, czy ta
  funkcja nie należy do nowego modułu.
- Naturalna linia cięcia, gdy przyjdzie czas: **warstwa społeczna** (`MatchRankingService`,
  `PredictionComparisonService`, `PredictionDistributionService`) to osobny moduł `social`.
  Potrzebowałby dostępu do typów — i tu jest haczyk: to ten sam problem, dla którego
  odrzuciliśmy wariant „ranking w `leaderboard`" (patrz `CLAUDE.md` §2). Cięcie ma sens
  **tylko** razem z przeniesieniem tam reguły widoczności, nie samego odczytu.
- Druga linia cięcia: **rynki sezonowe** (`SeasonMarketService`, `SeasonMarketResolver`,
  `SeasonPredictionCommandService`). Logika jest rozłączna z typami meczowymi, ale **wspólna
  jest baza**: te trzy serwisy dzielą z resztą modułu `UserPrediction`, `UserPredictionRepository`,
  `PredictionResult`, `CurrentUserPort` i `GroupContextPort` — własny tylko `CompetitionPort`.
  To znaczy, że cięcie **zaczyna się od rozdzielenia tabeli `user_predictions`**
  (dziś jedna tabela z `scope=MATCH|SEASON` i dwoma partial unique), bo §2a.1 zabrania joinów
  do cudzych tabel. Łatwiejsza od `social`, ale nie darmowa.

---

## 3. P2 — ta sama klasa istnieje w dwóch–czterech modułach

Zmierzone duplikaty (ta sama nazwa i to samo zadanie, różne pakiety):

| klasa | gdzie | ocena |
|---|---|---|
| `CurrentUserPort` + `JwtCurrentUserAdapter` | `predictions`, `groups`, `leaderboard`, `notifications` | **×4** |
| `UserDirectoryPort` + `UsersDirectoryAdapter` | `predictions`, `groups`, `leaderboard` | **×3** |
| `ApiError` | `football`, `predictions`, `users` | ×3 (kopia w `users` ma dodatkowy overload z `details`) |
| `InvalidCursorException` + `offset(cursor)`/`pageSize(limit)` + `DEFAULT_LIMIT`/`MAX_LIMIT` | `predictions` (`MatchRankingService`), `leaderboard` (`LeaderboardQueryService`) | ×2 (**co do znaku**) |
| `FixtureNotFoundException` | `football`, `predictions` | ×2 (**celowe**, różne znaczenie) |

**To jest świadoma cena Modulitha, nie przypadek.** Port zdefiniowany w module wołającym to
wprost §2a.3 — dzięki temu moduł da się wydzielić bez ruszania logiki. Gdyby te porty żyły
w `shared`, każdy moduł byłby przywiązany do wspólnego typu i wydzielenie byłoby trudniejsze.

**Ale ×4 to już sygnał.** `JwtCurrentUserAdapter` to **dokładnie ten sam kod** cztery razy,
włącznie z pułapką z §13 (kolizja nazw beanów — dlatego każdy ma jawną nazwę
`@Component("...")`). Cztery kopie znaczą, że poprawka bezpieczeństwa w odczycie `sub`
z JWT wymaga czterech identycznych zmian, a piąty moduł skopiuje piątą.

**Co zrobić — do rozstrzygnięcia, nie oczywiste:**

- **Wariant A (zachowawczy, zgodny z dzisiejszą doktryną):** zostawić. Zapisać w `CLAUDE.md`,
  że to świadoma duplikacja, i **dodać test**, który pilnuje, że wszystkie `JwtCurrentUserAdapter`
  czytają `sub` tak samo (np. wspólny test parametryzowany po beanach implementujących
  jakikolwiek `CurrentUserPort`).
- **Wariant B:** uznać „kto jest zalogowany" za **infrastrukturę**, nie domenę, i przenieść
  jeden `CurrentUserPort` do `config` albo `shared`. Łamie literę §2a.3, ale `sub` z JWT to
  fakt techniczny, nie wiedza domenowa — moduł po wydzieleniu i tak będzie czytał JWT.
- `ApiError` — tu duplikacja jest **bezcelowa**. Trzy niemal identyczne rekordy błędu, przy czym
  inne handlery zwracają już `ProblemDetail` (RFC 9457). **Ujednolicić na `ProblemDetail`**
  i skasować `ApiError`. To jednocześnie porządkuje kontrakt błędów dla frontu, który dziś
  dostaje **dwa różne kształty** zależnie od endpointu. ← to jest realny problem dla klienta.

---

## 4. ~~P3 — kontrakt błędów jest niespójny~~ ✅ ZAMKNIĘTE 2026-08-02

> **Zrobione.** Wszystkie siedem handlerów zwraca dziś `ProblemDetail` (`application/problem+json`),
> trzy rekordy `ApiError` skasowane, kontrakt zapisany w `CLAUDE.md` §7d. Dołożone asercje
> w `AuthControllerTest` (status/title/detail + `errors` przy walidacji) i `PredictionControllerTest`
> — czyli w dwóch różnych modułach, żeby test pilnował **unifikacji**, a nie jednego handlera.
> Zero zmian w testach poza tym: nic nie asertowało na starym kształcie, co samo w sobie było luką.
> Diagnoza poniżej zostaje jako zapis, dlaczego to trzeba było zrobić przed integracją z frontem.

Dwa różne kształty odpowiedzi błędu w tym samym API. Podział szedł **po handlerach**, a jest ich
siedem:

- `ApiError` (własny rekord: `status`, `error`, `message`, `details`, `timestamp`) —
  `FootballExceptionHandler`, `PredictionExceptionHandler`, `SeasonMarketExceptionHandler`,
  `AuthExceptionHandler`
- `ProblemDetail` (RFC 9457) — `GroupExceptionHandler`, `LeaderboardExceptionHandler`
  oraz `config/GlobalExceptionHandler` (catch-all)

Czyli **cały `predictions` jest po stronie `ApiError`** — oba jego handlery, także ten od rynków
sezonowych. Nowsze moduły (`groups`, `leaderboard`) poszły w `ProblemDetail`, starsze zostały
przy `ApiError`, i tak to się rozjechało.

Kwaśny szczegół: catch-all zwraca `ProblemDetail`, więc **ten sam endpoint** oddaje raz jeden
kształt, raz drugi — `ApiError`, gdy trafi w handler modułowy, a `ProblemDetail`, gdy wyjątek
przeleci do `GlobalExceptionHandler`. Front musi obsłużyć oba na każdej ścieżce. To nie jest
kosmetyka — to **kontrakt**.

**Co zrobić.** Wybrać `ProblemDetail` (standard, wspierany przez Spring, catch-all już go zwraca)
i przepisać cztery handlery + skasować trzy rekordy `ApiError` = **7 plików**. Testy się nie
ruszą — **żaden test nie asertuje dziś na kształcie ciała błędu** (zero odwołań do `$.status`,
`$.detail` itp.), więc zmiana jest naprawdę mechaniczna. Przy okazji dopisz asercje na nowy
kształt, żeby nie rozjechał się drugi raz.
**Zrobić to ZANIM front zacznie kodować przeciw temu API** — potem to zmiana łamiąca.

---

## 5. Zbadane — nic nie rób

- **OK1. `shared` jest czysty.** 11 plików, 83 linie: pięć zdarzeń, pięć enumów gry
  i `package-info`. Zero logiki domenowej, zero przecieków. Dokładnie tak, jak wymaga §2a.5.
- **OK2. `scoring` jest wzorcowy.** 201 linii, cztery zależności, zero encji własnych —
  czysty orkiestrator. Jeśli szukasz przykładu „modułu gotowego do wydzielenia", to ten.
- **OK3. `notifications` ma dobrze ustawiony kierunek zależności.** Zależy tylko od `shared`;
  to `predictions` decyduje, kogo powiadomić. Odwrotny kierunek wymusiłby wystawienie cudzych
  typów publicznym API (uzasadnienie w `CLAUDE.md` §7c). **Nie odwracaj tego.**
- **OK4. `football` jest duży (5365 linii), ale spójny.** Te 129 plików to w większości małe,
  płaskie rekordy: 31 DTO klienta (`internal/client/dto/**`), 26 klas domeny, 19 syncu,
  ~18 publicznych rekordów widoku w korzeniu modułu, 9 gateway, 9 web, 6 mapperów. Żadna
  pojedyncza grupa nie dominuje — to liczne drobiazgi, nie jedna puchnąca warstwa. Zależy tylko
  od `shared` i pozostaje pierwszym kandydatem do wydzielenia, zgodnie z §2.
- **OK5. Graf jest acykliczny**, granice egzekwowane testem, każda zależność przez port.

---

## 6. Miejsca wrażliwe — obejrzyj je świeżym okiem

Cztery endpointy ujawniają dane **innych użytkowników**. Błąd w którymkolwiek psuje grę,
a nie tylko wyświetlanie:

| endpoint | reguła | gdzie egzekwowana |
|---|---|---|
| `GET /api/fixtures/{id}/predictions/compare/{userId}` | **po locku ORAZ tylko współczłonek grupy** | `PredictionComparisonService` — oba sprawdzenia **przed** odczytem z bazy |
| `GET /api/fixtures/{id}/ranking` | po locku; tylko uczestnicy meczu; tylko współczłonkowie | `MatchRankingService` |
| `GET /api/fixtures/{id}/predictions/distribution` | po locku (agregat, nie dane osobowe) | `PredictionDistributionService` |
| `GET /api/leaderboard?groupId=` | tylko członek tej grupy | `LeaderboardQueryService` |

**Co sprawdzić przy przeglądzie:** czy sprawdzenie uprawnień jest **przed** odczytem
(sprawdzenie po odczycie już wypuściło to, czego pilnuje) i czy `SecurityRulesTest` pokrywa
każdy z nich. Dziś oba warunki są spełnione dla **wszystkich czterech** — ścieżki są
w `SecurityRulesTest`, a `PredictionComparisonServiceTest`, `MatchRankingServiceTest`,
`LeaderboardQueryServiceTest` i `PredictionDistributionServiceTest` dowodzą, że przy odmowie
repozytorium **w ogóle nie jest wołane**.

Luka w czwartym teście została zamknięta 2026-08-02: `PredictionDistributionServiceTest` ma
`verifyNoInteractions(repository)` na ścieżce przed lockiem i na ścieżce nieznanego meczu.
Świadomie **`verifyNoInteractions`, nie wyliczanka `never()`** po trzech metodach — obroni też
czwartą, którą ktoś dopisze. Test zweryfikowany mutacją: przeniesienie odczytu przed sprawdzenie
locka wywala go. To jest miejsce, gdzie regresja jest najdroższa, więc test musi realnie gryźć.

**Pułapka matcherów (`CLAUDE.md` §7) jest wciąż aktualna.** `SecurityConfig` ma **15 wpisów
`permitAll`**, w tym `/api/fixtures/*`. Każda nowa ścieżka **jednosegmentowa** pod `/api/fixtures/`
stanie się publiczna po cichu. Dlatego kalendarz siedzi pod `/api/me/fixtures/days`.
**Trzymaj nowe user-scoped endpointy pod `/api/me/**`** — to jest bezpieczne z konstrukcji.

✅ ~~`DeviceController` ma `@RequestMapping("/api/me")`~~ — **zawężone 2026-08-02** do
`/api/me/devices`, a ustawienia wyprowadzone do `NotificationSettingsController`
(`/api/me/notification-settings`). **Ścieżki zewnętrzne bez zmian**, więc front nic nie zauważy;
zniknęło tylko najszersze mapowanie w projekcie i zaproszenie do cichej kolizji.

---

## 7. Kolejność, gdybym miał to robić

1. ~~**§4 — ujednolicić błędy na `ProblemDetail`**~~ — **ZROBIONE 2026-08-02**, przed integracją
   z frontem, czyli zanim stałoby się zmianą łamiącą.
2. ~~**§6 — zawęzić `DeviceController`**~~ — **ZROBIONE 2026-08-02.**
3. ~~**§6 — dołożyć `never()` w `PredictionDistributionServiceTest`**~~ — **ZROBIONE 2026-08-02.**
4. ~~**§3 — `ApiError` do kasacji**~~ — **ZROBIONE 2026-08-02** (wypadło z punktu 1).
5. **§3 — decyzja o `CurrentUserPort`** (wariant A czy B) — **jedyna pozycja otwarta.**
   Nie pilne, ale zapisz decyzję, zanim dojdzie piąta kopia. To decyzja architektoniczna,
   nie zadanie — należy do usera (§11 `CLAUDE.md`).
6. **§2 — nic nie rób z hubem**, tylko trzymaj regułę: szósta zależność `predictions` =
   sygnał do rozmowy o nowym module.

**Czego bym NIE robił:** rozbijania `predictions` teraz. Za wcześnie, ryzyko wysokie,
korzyść odroczona. To decyzja na moment, w którym pojawi się drugi zespół albo drugi powód
do skalowania osobno.

---

## 8. Rzeczy spoza architektury, o których nie zapomnieć

- **Klucz Firebase (`secrets/fcm.json`) NIE wyciekł do gita** — sprawdzone: żaden commit na
  żadnej gałęzi nie dodał pliku service-accountu ani nie niósł `private_key_id`, a `secrets/`
  jest w `.gitignore` i nieśledzony. Leżał wyłącznie w katalogu roboczym. **Rotacja z powodu
  wycieku jest więc niepotrzebna** — zostaje zwykła higiena: na produkcji montuj plik
  read-only albo podaj `FCM_CREDENTIALS_B64`, nie kopiuj tego pliku na serwer ręcznie.
- **`AUTH_COOKIE_SECURE=true`** na produkcji — po HTTP przeglądarka cicho odrzuci ciastko.
- **`docker compose down -v`** przy pierwszym starcie po tej sesji (numeracja migracji się zmieniła).
- **Weryfikacja pusha na urządzeniu** — potwierdzone jest tylko uwierzytelnienie w FCM
  (odpowiedź 400 na błędny token, nie 401/403). Dostarczenie i kasowanie tokenów po
  `UNREGISTERED` wymaga prawdziwego telefonu.
- **Dwa mecze w bazie dev mają ręcznie nadpisane wyniki** (`2480082`, `2480111`) z prób
  wymuszenia zdarzeń. Znikną przy `down -v`.
- **Makiet nie mają trzy zakładki: Grupy, Ranking i Profil** (`widoki.pdf` to wyłącznie flow
  „Typy" — `todo.md`). Backend Grup i Rankingu i tak stoi, bo ich zakres dało się wyprowadzić
  z reszty. **Profil jest jedyną bez makiety, bez zakresu i bez kodu** — nie zaczynaj bez ustaleń.

---

*Podstawa: pomiary na `feature/passwordless-auth` (2026-08-02), 346 plików kodu produkcyjnego,
358 testów zielonych. Uzasadnienia decyzji, do których się odwołuję, są w `CLAUDE.md`
(§2 granice, §2a kryteria wydzielenia, §7 bezpieczeństwo, §7c powiadomienia, §13 pułapki).*

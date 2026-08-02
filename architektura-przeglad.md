# architektura-przeglad.md — przegląd architektoniczny, 2026-08-02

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
scoring ──► predictions ──► football
   │            │  │  └───► groups ──► users
   │            │  ├──────► users
   │            │  └──────► notifications
   └────────────┴─────────► groups, football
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
- Druga linia cięcia, łatwiejsza: **rynki sezonowe** (`SeasonMarket*`, 3 serwisy) prawie nie
  dzielą kodu z typami meczowymi — wspólny jest tylko `UserPrediction` i `CurrentUserPort`.

---

## 3. P2 — ta sama klasa istnieje w trzech–czterech modułach

Zmierzone duplikaty (identyczna treść, różne pakiety):

| klasa | gdzie | ocena |
|---|---|---|
| `CurrentUserPort` + `JwtCurrentUserAdapter` | `predictions`, `groups`, `leaderboard`, `notifications` | **×4** |
| `UserDirectoryPort` + `UsersDirectoryAdapter` | `predictions`, `groups`, `leaderboard` | **×3** |
| `ApiError` | `football`, `predictions`, `users` | ×3 |
| `InvalidCursorException` + parsowanie kursora + `DEFAULT_LIMIT`/`MAX_LIMIT` | `predictions`, `leaderboard` | ×2 |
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
- `ApiError` — tu duplikacja jest **bezcelowa**. Trzy identyczne rekordy błędu, przy czym
  część handlerów używa już `ProblemDetail` (RFC 9457). **Ujednolicić na `ProblemDetail`**
  i skasować `ApiError`. To jednocześnie porządkuje kontrakt błędów dla frontu, który dziś
  dostaje **dwa różne kształty** zależnie od endpointu. ← to jest realny problem dla klienta.

---

## 4. P3 — kontrakt błędów jest niespójny (to boli front, nie nas)

Dwa różne kształty odpowiedzi błędu w tym samym API:

- `ApiError` (własny rekord) — `football`, `predictions` (część), `users`
- `ProblemDetail` (RFC 9457) — `groups`, `leaderboard`, `predictions` (`SeasonMarket*`)

Front musi obsłużyć oba. To nie jest kosmetyka — to **kontrakt**.

**Co zrobić.** Wybrać `ProblemDetail` (standard, wspierany przez Spring, `GlobalExceptionHandler`
już go zwraca) i przepisać pozostałe handlery. Zmiana mechaniczna, ~6 plików.
**Zrobić to ZANIM front zacznie kodować przeciw temu API** — potem to zmiana łamiąca.

---

## 5. Zbadane — nic nie rób

- **OK1. `shared` jest czysty.** 11 plików, 83 linie: pięć zdarzeń i pięć enumów gry.
  Zero logiki domenowej, zero przecieków. Dokładnie tak, jak wymaga §2a.5.
- **OK2. `scoring` jest wzorcowy.** 201 linii, cztery zależności, zero encji własnych —
  czysty orkiestrator. Jeśli szukasz przykładu „modułu gotowego do wydzielenia", to ten.
- **OK3. `notifications` ma dobrze ustawiony kierunek zależności.** Zależy tylko od `shared`;
  to `predictions` decyduje, kogo powiadomić. Odwrotny kierunek wymusiłby wystawienie cudzych
  typów publicznym API (uzasadnienie w `CLAUDE.md` §7c). **Nie odwracaj tego.**
- **OK4. `football` jest duży (5365 linii), ale spójny.** 129 plików to głównie DTO klienta
  API-Football (`internal/client/dto/**`) — z natury liczne i płaskie. Zależy tylko od `shared`
  i pozostaje pierwszym kandydatem do wydzielenia, zgodnie z §2.
- **OK5. Graf jest acykliczny**, granice egzekwowane testem, każda zależność przez port.

---

## 6. Miejsca wrażliwe — obejrzyj je świeżym okiem

Trzy endpointy ujawniają dane **innych użytkowników**. Błąd w którymkolwiek psuje grę,
a nie tylko wyświetlanie:

| endpoint | reguła | gdzie egzekwowana |
|---|---|---|
| `GET /api/fixtures/{id}/predictions/compare/{userId}` | **po locku ORAZ tylko współczłonek grupy** | `PredictionComparisonService` — oba sprawdzenia **przed** odczytem z bazy |
| `GET /api/fixtures/{id}/ranking` | po locku; tylko uczestnicy meczu; tylko współczłonkowie | `MatchRankingService` |
| `GET /api/fixtures/{id}/predictions/distribution` | po locku (agregat, nie dane osobowe) | `PredictionDistributionService` |
| `GET /api/leaderboard?groupId=` | tylko członek tej grupy | `LeaderboardQueryService` |

**Co sprawdzić przy przeglądzie:** czy sprawdzenie uprawnień jest **przed** odczytem
(sprawdzenie po odczycie już wypuściło to, czego pilnuje) i czy `SecurityRulesTest` pokrywa
każdy z nich. Dziś tak jest i są testy `never()` na repozytorium — ale to jest miejsce,
gdzie regresja jest najdroższa.

**Pułapka matcherów (`CLAUDE.md` §7) jest wciąż aktualna.** `SecurityConfig` ma **15 wpisów
`permitAll`**, w tym `/api/fixtures/*`. Każda nowa ścieżka **jednosegmentowa** pod `/api/fixtures/`
stanie się publiczna po cichu. Dlatego kalendarz siedzi pod `/api/me/fixtures/days`.
**Trzymaj nowe user-scoped endpointy pod `/api/me/**`** — to jest bezpieczne z konstrukcji.

⚠️ `DeviceController` ma `@RequestMapping("/api/me")` — **najszersze mapowanie w projekcie**.
Dziś nie koliduje (ma konkretne podścieżki), ale to zaproszenie do kolizji. **Zawęź do
`/api/me/devices`** i wystaw ustawienia osobnym kontrolerem.

---

## 7. Kolejność, gdybym miał to robić

1. **§4 — ujednolicić błędy na `ProblemDetail`.** Jedyna pozycja, która jest **łamiąca dla
   frontu, jeśli zrobiona później**. Mechaniczne, ~6 plików, zrób przed integracją.
2. **§6 — zawęzić `DeviceController`** z `/api/me` do `/api/me/devices`. Pięć minut.
3. **§3 — `ApiError` do kasacji** (wypada samo z punktu 1).
4. **§3 — decyzja o `CurrentUserPort`** (wariant A czy B). Nie pilne, ale zapisz decyzję,
   zanim dojdzie piąta kopia.
5. **§2 — nic nie rób z hubem**, tylko trzymaj regułę: szósta zależność `predictions` =
   sygnał do rozmowy o nowym module.

**Czego bym NIE robił:** rozbijania `predictions` teraz. Za wcześnie, ryzyko wysokie,
korzyść odroczona. To decyzja na moment, w którym pojawi się drugi zespół albo drugi powód
do skalowania osobno.

---

## 8. Rzeczy spoza architektury, o których nie zapomnieć

- **Rotacja klucza Firebase** przed produkcją (leżał chwilę niezabezpieczony w repo, jest
  w `secrets/`, gitignored).
- **`AUTH_COOKIE_SECURE=true`** na produkcji — po HTTP przeglądarka cicho odrzuci ciastko.
- **`docker compose down -v`** przy pierwszym starcie po tej sesji (numeracja migracji się zmieniła).
- **Weryfikacja pusha na urządzeniu** — potwierdzone jest tylko uwierzytelnienie w FCM
  (odpowiedź 400 na błędny token, nie 401/403). Dostarczenie i kasowanie tokenów po
  `UNREGISTERED` wymaga prawdziwego telefonu.
- **Dwa mecze w bazie dev mają ręcznie nadpisane wyniki** (`2480082`, `2480111`) z prób
  wymuszenia zdarzeń. Znikną przy `down -v`.
- **Zakładka Profil** — jedyny ekran bez makiet i bez zakresu. Nie zaczynaj bez ustaleń.

---

*Podstawa: pomiary na `feature/passwordless-auth` (2026-08-02), 346 plików kodu produkcyjnego,
358 testów zielonych. Uzasadnienia decyzji, do których się odwołuję, są w `CLAUDE.md`
(§2 granice, §2a kryteria wydzielenia, §7 bezpieczeństwo, §7c powiadomienia, §13 pułapki).*

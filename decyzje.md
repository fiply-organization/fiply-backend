# Brief decyzyjny — §4 `todo.md`

> **Plik jednorazowy.** Odpowiedzi trafiają do `CLAUDE.md` (reguła) albo `todo.md` (robota),
> a to zniknie. Nie dopisuj tu niczego trwałego.
>
> **Jak odpowiadać:** przy każdej pozycji jest **rekomendacja**. Jeśli się zgadzasz, wystarczy
> „1–17 tak". Jeśli nie, podaj tylko numery, które zmieniasz: „5 → B, 9 → zostaw".

---

## A. Blokują największe kawałki roboty

### 1. `O-3` Odznaki i osiągnięcia

Makieta pokazuje **dwie sekcje** (odznaki i osiągnięcia) i nie wiadomo, czy odznaka to ukończone
osiągnięcie, czy osobny byt. `D-7` przesądził, że to **osobny moduł** karmiony zdarzeniami —
`predictions` ma już pięć zależności i nie uniesie szóstej.

- **A. Wypada z MVP.** Zakładka profilu pokazuje rangi, statystyki i historię — to już działa.
- **B. Minimalny zestaw teraz** — 5–8 osiągnięć liczonych z danych, które już mamy (pierwszy dokładny
  wynik, 10 rozliczonych typów, wejście do rangi, seria trafień). Nowy moduł, ale bez nowych źródeł.
- **C. Pełny system** — progi, poziomy, nagrody. Największy pojedynczy kawałek na całej liście.

**Rekomendacja: A.** To jedyna pozycja, która sama w sobie jest wielkością osobnego etapu, a nic
innego od niej nie zależy poza #17. Odkładając ją, nie blokujesz niczego; robiąc ją teraz, blokujesz
wszystko inne na tydzień. → **odblokowuje: nic (to liść)**

### 2. Różne rulesety per grupa

Kontrakt oddaje `pointsPerGroup`, co zakłada, że grupy mogą mieć własną punktację. W bazie jest
**jeden wiersz `Default`** i nie ma CRUD-u. Z tego wisi też wybór rulesetu przy tworzeniu grupy.

- **A. Jeden ruleset w MVP.** `pointsPerGroup` zostaje w kontrakcie i zwraca punkty domyślnego —
  front się nie łamie, a fallback już działa (`Group.rulesetId` null → `isDefault`).
- **B. CRUD rulesetów** — ekran tworzenia grupy dostaje wybór, dochodzi walidacja i migracja.

**Rekomendacja: A.** Mechanika liczenia per ruleset **już jest** (§5, punkty grupowe liczone na
odczyt), brakuje tylko możliwości tworzenia własnych — czyli funkcji, o którą nikt jeszcze nie
prosił. → **odblokowuje: ekran tworzenia grupy**

### 3. `O-4` Awatar

- **A. Zestaw gotowych** (np. 12 obrazków, front wysyła identyfikator).
- **B. Upload własny** — potrzebny storage obiektowy, skalowanie, limity rozmiaru i moderacja
  treści, bo avatar jest widoczny publicznie w rankingach.

**Rekomendacja: A.** `users.avatar_url` już istnieje, więc B jest później **dodatkiem, nie migracją**.
B wciąga cię w moderację obrazków, czego w projekcie nie ma nigdzie indziej. → **odblokowuje: profil**

### 4. `O-5` Eksport danych (RODO)

Makieta obiecuje „Grupy i wiadomości", a **wiadomości w produkcie nie istnieją**.

- **A. Synchroniczny JSON** z chronionego endpointu, bez pliku na dysku i bez linku.
- **B. Zadanie w tle + podpisany link** z terminem ważności — potrzebny storage i sprzątanie.

**Rekomendacja: A**, plus wykreślenie „wiadomości" z makiety. Dane jednego gracza to konto, typy,
punkty i członkostwa — kilkadziesiąt kilobajtów. B jest architekturą pod problem, którego nie ma.
→ **odblokowuje: zgodność RODO, wymagana przed publicznym startem**

---

## B. Reguły bezpieczeństwa czekające na rozstrzygnięcie

### 5. Model przejęcia urządzenia (przegląd PR #8)

`PUT /api/me/devices` przepina istniejący token na wołającego — bez dowodu, że ma to urządzenie.
Kto zdobędzie cudzy token, przejmuje kanał push. Ale przepięcie **jest potrzebne**, gdy dwie osoby
logują się na jednym telefonie.

- **A. Zostaje.** Token nie wychodzi już query stringiem (naprawione), więc realny wyciek jest
  trudniejszy. Dokładam log przy przejęciu.
- **B. Potwierdzenie** — przejęcie wymaga akcji na urządzeniu.
- **C. Token związany z sesją**, która go zarejestrowała — przejęcie niemożliwe, wspólny telefon
  wymaga wyrejestrowania.

**Rekomendacja: A.** B i C łamią jedyny scenariusz, dla którego to powstało, a atak wymaga wycieku
tokenu FCM, którego po naprawie nie ma już gdzie podejrzeć.

### 6. Odwoływalność zaproszenia do grupy (przegląd PR #8)

`removeMember` kasuje członkostwo, ale `join` nie ma listy wykluczonych, a **id grupy jest
zaproszeniem i nigdy się nie zmienia** — wyrzucony wraca tym samym linkiem.

- **A. Krótki kod zaproszenia z rotacją** (patrz #7) — wyrzucenie może unieważnić kod.
- **B. Lista wykluczonych** — prosta, ale rośnie i wymaga „odbanuj".
- **C. Właściciel zatwierdza wejścia** — najbezpieczniejsze, najwięcej tarcia.

**Rekomendacja: A**, bo i tak jest w makiecie (#7) i załatwia obie rzeczy naraz.

### 7. Krótki kod zaproszenia (`FIPLY-7X3K`)

Dziś zaproszenie to UUID grupy w linku.

- **A. Tak** — nowa kolumna, unikalność, ręczna rotacja, opcjonalne wygasanie.
- **B. Nie** — zostaje sam link z UUID.

**Rekomendacja: A**, powiązane z #6. Jeśli #6 → B lub C, to tu można spokojnie dać **B**.

### 8. Polityka `INVALID_ARGUMENT` przy kasowaniu tokenów push

`CLAUDE.md` §7c mówi „kasujemy na `UNREGISTERED`/`INVALID_ARGUMENT`". Ten drugi **nie jest błędem
per token** — FCM zwraca go też za wadliwy payload, więc jedna zła wysyłka mogłaby wyrejestrować
całą paczkę 500 urządzeń.

- **A. Zostaje jak jest.**
- **B. Tylko `UNREGISTERED`.**
- **C. Kasujemy po N kolejnych odrzuceniach tego samego tokenu** — potrzebny licznik.

**Rekomendacja: B.** Koszty są skrajnie niesymetryczne: nieskasowany token kosztuje jedno zapytanie
na mecz, a masowe skasowanie **wycisza wszystkim push do czasu ponownej instalacji**. To zmiana
zapisanej reguły w §7c, więc potrzebuję Twojego „tak".

---

## C. Kontrakt widoków — drobne, ale front na nich stoi

### 9. Co znaczy „zwycięzca" i „spadkowicz" w rozgrywkach grupowych

Dostępność rynków wynika z obecności tabeli, a rozgrywka grupowa tabelę ma — dostaje więc komplet
6 rynków, w tym „spadkowicza", który w fazie grupowej nic nie znaczy.

- **A. Węższy zestaw**: jeśli tabela ma etykiety grup, oferujemy tylko 4 rynki zawodnicze —
  dokładnie tak jak puchar bez tabeli.
- **B. Redefinicja** obu rynków dla fazy grupowej.

**Rekomendacja: A.** Reguła „nie ma sensownej tabeli → mniej rynków" już istnieje, tu ją tylko
rozszerzamy o wykrywanie grup.

### 10. Filtr `RESOLVED`

Pokazuje mecze, **których gracz nie obstawiał** — asymetria wobec `PLACED` (test przypina obecne
zachowanie, więc zmiana jest świadoma).

- **A. Tylko moje rozstrzygnięte** — symetrycznie do `PLACED`.
- **B. Wszystkie rozstrzygnięte.**

**Rekomendacja: A.** To zakładka „Typy"; filtr, który pokazuje cudze mecze, czyta się jak błąd.

### 11. Porównanie dwóch graczy na sumie punktów

Dziś `compare/{userId}` działa tylko w obrębie meczu.

- **A. Tylko współczłonkowie moich grup** — jak reguła „znajomi = członkowie moich grup" (§11).
- **B. Dowolny gracz.**

**Rekomendacja: A**, spójnie z regułą widoczności, która już obowiązuje na poziomie meczu.

### 12. `U3` Zasady punktacji

- **A. Tekst w aplikacji.**
- **B. `GET /api/scoring-rules`** czytane z rulesetu.

**Rekomendacja: B.** Tanie, a zostaje prawdziwe, gdy punktacja się zmieni — i jest warunkiem
sensowności #2, jeśli kiedyś wejdzie.

### 13. `O-7` Język

- **A. Ustawienie czysto frontowe.**
- **B. Kolumna w `users`** — używana wyłącznie do maili z kodem logowania.

**Rekomendacja: B, minimalnie.** Mail z kodem to jedyny tekst, jaki serwer wysyła do człowieka;
bez tej kolumny zawsze pójdzie po angielsku, niezależnie od ustawień aplikacji.

### 14. `O-8` „Zgłoś błąd"

- **A. Link** (`mailto:` albo formularz zewnętrzny).
- **B. Endpoint** przyjmujący zgłoszenia.

**Rekomendacja: A.** B oznacza tabelę, spam i kogoś, kto to czyta — nie ma panelu admina.

### 15. Zgłoszenie i wyciszenie użytkownika

Nie ma czatu ani żadnej treści od innych graczy. Jedyne, co gracz widzi od innych, to **nick
i awatar**.

- **A. Wypada z MVP**, wraca gdy pojawi się treść tworzona przez graczy.
- **B. „Zgłoś nick"** — ten sam kanał co #14.

**Rekomendacja: A.** Nie ma czego moderować ani kto by to robił.

---

## D. Wewnętrzne — nie dotyczą produktu

### 16. Czy mock ma symulować odwołania, brak wyniku i korekty w dół (przegląd PR #12)

Dziś **nie da się w dev uruchomić** ścieżek VOID z §5 ani strażnika „gol tylko gdy suma wzrosła"
z §7c — świat mocka nigdy nie odwołuje meczu i nigdy nie cofa gola.

- **A. Za flagą `MOCK_CHAOS`, domyślnie wyłączone.**
- **B. Włączone na stałe** — mecze zaczną się odwoływać także przy demonstrowaniu aplikacji.
- **C. Nie robimy** — te ścieżki testujemy wyłącznie testami integracyjnymi.

**Rekomendacja: A.** Demo zostaje spokojne, a ścieżki, które dwa razy okazały się źródłem realnych
błędów, dają się włączyć jednym przełącznikiem.

### 17. `O-9` `CurrentUserPort` skopiowany w sześciu modułach

- **A. Zostaje kopiowany.**
- **B. Ląduje w `shared` albo `config`.**

**Rekomendacja: A, i to nie jest lenistwo.** §2a.3 mówi, że port definiuje **moduł wołający**,
właśnie po to, żeby dało się go wydzielić bez ruszania cudzego kodu. Sześć kopii sześciolinijkowego
interfejsu to cena tej własności; przeniesienie do `shared` złamałoby regułę, która czyni moduły
wydzielalnymi — a `shared` ma być bez logiki (§2).

### 18. `Achievement.rewardPoints` → punkty rankingowe czy waluta

**Rekomendacja: odłożyć razem z #1.** Bez listy osiągnięć nie ma czego nagradzać, a waluty
w projekcie nie ma (`CurrencyTransaction` to tabela planowana, nieistniejąca).

---

## Podsumowanie rekomendacji

| # | Temat | Rekomendacja |
|---|---|---|
| 1 | Odznaki `O-3` | **A** — poza MVP |
| 2 | Rulesety per grupa | **A** — jeden ruleset |
| 3 | Awatar `O-4` | **A** — zestaw gotowych |
| 4 | Eksport RODO `O-5` | **A** — synchroniczny JSON |
| 5 | Przejęcie urządzenia | **A** — zostaje + log |
| 6 | Odwołanie zaproszenia | **A** — przez rotację kodu |
| 7 | Krótki kod zaproszenia | **A** — tak |
| 8 | `INVALID_ARGUMENT` | **B** — tylko `UNREGISTERED` |
| 9 | Rynki w fazie grupowej | **A** — węższy zestaw |
| 10 | Filtr `RESOLVED` | **A** — tylko moje |
| 11 | Porównanie na totalach | **A** — współczłonkowie |
| 12 | Zasady punktacji `U3` | **B** — endpoint |
| 13 | Język `O-7` | **B** — kolumna, tylko maile |
| 14 | „Zgłoś błąd" `O-8` | **A** — link |
| 15 | Zgłoszenie gracza | **A** — poza MVP |
| 16 | Chaos w mocku | **A** — za flagą |
| 17 | `CurrentUserPort` `O-9` | **A** — zostaje kopiowany |
| 18 | `rewardPoints` | odłożone z #1 |

Przy komplecie rekomendacji do zbudowania zostaje: **krótki kod zaproszenia z rotacją** (#6, #7),
**eksport RODO** (#4), **zestaw awatarów** (#3), **`GET /api/scoring-rules`** (#12), **kolumna
języka** (#13), **węższy zestaw rynków w fazie grupowej** (#9), **filtr `RESOLVED`** (#10),
**porównanie na totalach** (#11) i **flaga chaosu w mocku** (#16). Reszta odpada albo zostaje bez zmian.

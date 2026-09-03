# Hunch — Strona „Typowanie" · opis techniczny dla backendu

> **Zakres:** wyłącznie strona **Typowanie** z pliku Figma (`FLOW TYPY`, node `131:4667`) — typowanie meczów, typowanie długoterminowe, nawigacja (sport → rozgrywki → mecze) i filtrowanie. **Nie obejmuje** Grup, Rankingów, Profilu, Czatu ani onboardingu (osobne dokumenty).
>
> **Cel:** dla każdego ekranu/komponentu opisać *co wyświetla*, *jakie dane musi dostarczyć backend*, *jakie akcje/eventy* generuje user i *jakie stany* trzeba obsłużyć. Na końcu zbiorczy model danych i lista wymaganych zasobów API.
>
> Fixtures/statystyki pochodzą z zewnętrznego dostawcy danych sportowych (**dostawca = TBD** — np. Sportradar / API-Football / Opta). Konkretne pola zależą od wybranego API.

---

## 0. Legenda pól

- **Wyświetla** — co user widzi na ekranie.
- **Backend dostarcza** — dane wymagane, by wyrenderować ekran.
- **Akcje** — interakcje usera generujące zapis/zdarzenie.
- **Stany** — warianty ekranu do obsłużenia (loading / empty / error / warianty biznesowe).

---

## 1. Architektura nawigacji (Typowanie)

```
Sport (dropdown)  →  Rozgrywki (akordeon per liga/puchar, single-expand)
     →  [tab] Mecze | Długoterminowe
          Mecze:          lista spotkań danej ligi na wybraną datę  →  szczegół meczu (typowanie)
          Długoterminowe: lista rynków sezonowych danej ligi        →  wybór typu (przez picker)
```

- **Poziom 1 — Sport:** dropdown wybiera dyscyplinę (obecnie tylko „Piłka nożna"; inne = „Wkrótce"/nieaktywne).
- **Poziom 2 — Rozgrywki:** akordeon, ligi/puchary pogrupowane po kraju. **Single-expand** (rozwinięcie jednej ligi zwija poprzednią; pozostałe ligi zostają widoczne jako zwinięte nagłówki). **To logika runtime — w Figmie pokazany jest tylko stan rozwinięty.**
- **Tab Mecze/Długoterminowe** — przełącza kontekst listy w obrębie rozwiniętej ligi. Licznik przy lidze aktualizuje się kontekstowo (liczba spotkań vs liczba rynków).
- **Poziom 3 — Szczegół meczu:** ekran „Spotkanie" z zakładkami Typowanie / Forma / Składy / (Statystyki).

---

## 2. Nawigacja — ekrany

### 2.1. `sport-sheet` — wybór sportu
- **Wyświetla:** listę sportów w sekcjach (Sport / E-sport). Aktywne = „Piłka nożna"; reszta oznaczona jako niedostępna.
- **Backend dostarcza:** listę sportów z flagą dostępności.
  - `Sport { id, name, category: "sport"|"esport", available: bool, order }`
- **Akcje:** wybór sportu → ustawia kontekst całej strony Typy.
- **Stany:** dostępny / „Wkrótce" (disabled).

### 2.2. `Widok ligi` / `Widok meczów` — akordeon rozgrywek
- **Wyświetla:** dropdown sportu (góra), tab Mecze/Długoterminowe, stepper daty (tylko Mecze), ikonę filtra; listę rozgrywek pogrupowaną po kraju. Każdy wiersz (`league-cell`) = nazwa rozgrywki + podtytuł (kraj/region) + **licznik zdarzeń** + chevron rozwijania.
- **Backend dostarcza:**
  - listę rozgrywek dla wybranego sportu, pogrupowaną (Europa/kraje);
  - dla trybu **Mecze**: liczbę spotkań danej rozgrywki **na wybraną datę**;
  - dla trybu **Długoterminowe**: liczbę aktywnych rynków sezonowych danej rozgrywki.
  - `Competition { id, name, country, region: "european"|country, type: "league"|"cup"|"european_cup", sportId, order }`
  - `CompetitionCount { competitionId, date, matchCount, marketCount }`
- **Akcje:** rozwinięcie ligi (single-expand) → ładuje spotkania/rynki tej ligi; zmiana daty; zmiana tabu; otwarcie filtra/sportu/kalendarza.
- **Stany:** zwinięta / rozwinięta; liga z 0 zdarzeń (**decyzja: wyszarzyć czy ukryć — TBD**); loading listy; empty („brak rozgrywek").

> **Nazewnictwo:** licznik obecnie mówi „Wydarzenia" — do zmiany na kontekstowe: **„spotkania"** (Mecze) / **„typy"** lub **„rynki"** (Długoterminowe). Etykieta jednostki powinna być **zmienną per sport** (piłka=„spotkania", F1=„wyścigi" itd.) — trzymać w konfiguracji, nie hardkodować.

### 2.3. `match-card` — karta spotkania (na liście i w szczególe)
- **Wyświetla:** herb + nazwa gospodarzy, herb + nazwa gości, oraz w zależności od stanu: godzina + dzień („16:00 · Dziś") / wynik live + minuta („1:1 ● 63'") / wynik końcowy + status („3:2 · Skończony"). Pod spodem: postęp typu („0 z 4 – Postawiono" albo „3:1 – Twój typ"). Po prawej: pill blokady (odliczanie / minuta live / „Koniec").
- **Backend dostarcza:**
  - `Fixture { id, competitionId, homeTeam{id,name,crest}, awayTeam{id,name,crest}, kickoffTime, lockTime, status: "scheduled"|"live"|"finished"|"postponed"|"cancelled", liveMinute?, score{home,away}? }`
  - podsumowanie typu usera dla tego fixture: `UserPredictionSummary { fixtureId, betsPlaced, betsTotal, exactScoreLabel?, resolved?, points? }`
- **Stany:** nadchodzący / live / zakończony / odwołany / przełożony; z typem usera / bez typu.

### 2.4. `calendar-sheet` — kalendarz
- **Wyświetla:** wybór daty (miesiąc, dni).
- **Backend dostarcza:** (opcjonalnie) dni z dostępnymi spotkaniami do podświetlenia.
- **Akcje:** wybór daty → przeładowuje listy spotkań i liczniki.

---

## 3. Typowanie meczu — szczegół (zakładka „Typowanie")

Ekran „Spotkanie": `match-card` + `tab-component` (Typowanie/Forma/Składy/Statystyki) + `score-card` + 3× `match-bet-card` + informacja o grupach + dolny pasek.

### 3.1. `score-card` — dokładny wynik
- **Wyświetla:** „Dokładny wynik meczu" + steppery (− wartość +) dla gospodarzy i gości; pill blokady.
- **Backend dostarcza:** nazwy/herby drużyn (z Fixture), `lockTime`. Wartości = input usera.
- **Akcje:** ustawienie wyniku (wymagane minimum, by zapisać typ).
- **Punktacja:** dokładny wynik = **3 pkt**; sam poprawny zwycięzca = **1 pkt**; pudło = 0.

### 3.2. `match-bet-card` — typy dodatkowe (bonusy)
Trzy karty. **Poprawne nagłówki** (uwaga na bug — w stanach zwiniętych bywają zdublowane):
- „Kto strzeli gola w meczu?" (strzelec)
- „Kto zaliczy asystę w meczu?" (asysta)
- „Sędzia pokaże…" (kartki)

- **Wyświetla:** 3 szybkie opcje + „Wybierz innego piłkarza ›" + etykieta („Ostaw strzelca") + pill blokady.
- **Backend dostarcza:**
  - dla strzelca/asysty: listę zawodników obu drużyn + kandydatów do szybkich opcji (np. najbardziej prawdopodobni / top wg statystyk);
    - `Player { id, name, teamId, position, photo?, stat? (goals|assists) }`
  - dla kartek: opcje statyczne (Brak kartki / Mniej niż 3 / Więcej niż 3) — nie wymaga backendu.
- **Punktacja:** każdy trafiony bonus = **1 pkt**.
- **Stany:** edytowalny / zablokowany (read-only „Twój typ") / rozstrzygnięty (Trafiony/Nietrafiony).

> **BRAK do zaprojektowania i wpięcia: `player-picker-sheet`.** „Wybierz innego piłkarza ›" nie prowadzi do żadnego ekranu. Wymagany sheet: search + lista zawodników per drużyna (foto, nazwa, pozycja, statystyka), single-select. Współdzielony z długoterminowymi (tam też wybór zawodnika/zespołu).

### 3.3. Informacja o grupach
- **Wyświetla:** „Ten typ liczy się w takich grupach jak: [Ekipa z pracy] [Studia]".
- **Backend dostarcza:** grupy usera, w których dana rozgrywka/fixture jest punktowana.
  - `UserGroupContext { fixtureId, groups: [{ id, name }] }`

### 3.4. Dolny pasek — zależny od stanu
- **Edytowalny:** przycisk „Zapisz typy" (disabled, dopóki nie ma min. dokładnego wyniku).
- **Zablokowany/live:** brak akcji zapisu (karty read-only).
- **Rozstrzygnięty:** **podsumowanie punktów** zamiast przycisku (patrz 3.6).

> **Bez osobnego stanu „edycji":** po zapisaniu karty pozostają interaktywne do blokady; zmiana dowolnej opcji ponownie pokazuje „Zapisz typy". Zwinięcie do „Twój typ" następuje dopiero po blokadzie.

### 3.5. Cykl życia typu (stany ekranu)
| Stan | Frame (Figma) | Opis | Dane z backendu |
|---|---|---|---|
| Edytowalny (pusty) | `Typowanie` 149:2514 | steppery/opcje aktywne | Fixture, kandydaci |
| Wypełniony | `Typowanie` 149:3668 | + „Zapisz typy" | — |
| Zapisany | `Typy zapisane` 159:20894 | + snackbar potwierdzenia | zapis Prediction |
| Live / zablokowany | `Mecz w trakcie` 159:3996 | read-only „Twój typ", minuta live | Fixture.live, score |
| Rozstrzygnięty – trafiony | `Trafione` 156:5878 | wszystko trafione + punkty | wynik + punkty per grupa |
| Rozstrzygnięty – nietrafiony | `Nietrafione` 159:53432 | 0 pkt | j.w. |
| Rozstrzygnięty – częściowy | `Połowa trafionych` 196:9962 | część trafiona (najczęstszy) | j.w. |
| Odwołany / VOID | `Odwołany` 257:4251 | typy unieważnione/zwrócone | Fixture.status=cancelled |
| Deadline minął | `Czas minął` 196:9436 | blokada w trakcie edycji | Fixture.lockTime |

### 3.6. Podsumowanie punktów (stany rozstrzygnięte)
- **Wyświetla:** `info-box` na górze: nagłówek („Zdobyłeś punkty za to spotkanie") + wiersze `group-summary` per grupa z punktami („Ekipa z pracy +6 pkt", „Studia +2 pkt"). Poniżej karty zwinięte z inline „Trafiony/Nietrafiony" per typ.
- **Backend dostarcza:** wynik każdego typu (trafiony/nietrafiony) + **punkty policzone per kontekst grupy** (punktacja może różnić się między grupami).
  - `PredictionResult { fixtureId, bets: [{ type, predicted, actual, hit: bool, points }], pointsPerGroup: [{ groupId, name, points }] }`

---

## 4. Zakładka „Forma"

- **Wyświetla:** dla obu drużyn: forma z ostatnich 5 (W/R/P), pozycja w tabeli, bramki zdobyte/stracone, ostatnie mecze (przeciwnik + wynik). *(Docelowo: badge rozgrywek per mecz + H2H bezpośrednie starcia + filtr zakresu rozgrywek — patrz uwagi.)*
- **Backend dostarcza:**
  - `TeamForm { teamId, last5: ["W"|"R"|"P"], leaguePosition, goalsFor, goalsAgainst, recentMatches: [{ opponentName, opponentCrest, score, competition, homeAway: "H"|"A", result }] }`
  - **H2H:** `HeadToHead { fixtureId, meetings: [{ date, competition, homeAway, score, winnerSide }], summary{ homeWins, draws, awayWins, avgGoals } }`
- **Stany:** read-only; empty („brak danych/starć"); loading.

---

## 5. Zakładka „Składy"

- **Wyświetla:** wyjściowa jedenastka każdej drużyny + rezerwowi + trener. Stan przedmeczowy: „Przewidywane składy / oficjalny ~1h przed meczem". Stan pusty: „Składy pojawią się bliżej meczu".
- **Backend dostarcza:**
  - `Lineup { fixtureId, confirmed: bool, availableFrom, home{ starting: Player[], subs: Player[], coach }, away{ ... } }`
- **Stany:** oficjalny / przewidywany / pusty (info-box); loading; niedostępny (niższe ligi).

---

## 6. Zakładka „Statystyki" (do wpięcia jako osobny tab)

> **Uwaga:** w pliku treść statystyk (paski % posiadania, gole/kartki/zmiany) występuje wewnątrz frame'u oznaczonego „Składy" (260:4392). Do rozdzielenia: **Statystyki jako osobna zakładka**, Składy osobno.

- **Wyświetla:** filtr połowy (Wszystkie / 1. / 2.); „Podsumowanie meczu" — wiersze statystyk z paskiem porównawczym (gospodarze zielony / goście niebieski): posiadanie, xG, sytuacje bramkowe, strzały, strzały celne, interwencje bramkarza, rzuty rożne, faule, kartki, spalone. Opcjonalnie timeline zdarzeń.
- **Backend dostarcza:**
  - `MatchStats { fixtureId, perHalf: { all|first|second }, possession, xG, bigChances, shots, shotsOnTarget, saves, corners, fouls, yellowCards, redCards, offsides }` (wartości home/away)
  - `MatchEvents { fixtureId, events: [{ minute, type: "goal"|"card"|"sub", playerId, teamId }] }`
- **Stany:** live (aktualizacja) / zakończony / przedmeczowy (empty „statystyki po rozpoczęciu") / loading / niedostępny.
- **Reguła:** brak zakładki „Kursy" (bukmacherskie) — Hunch jest free-to-play, bez kursów.

---

## 7. Typowanie długoterminowe

### 7.1. `season-bet-card` — rynek sezonowy
- **Wyświetla:** tytuł rynku (Król strzelców, Zwycięzca rozgrywek, Najsłabszy spadkowicz, Król asyst, Najwięcej czystych kont…), rozgrywka, 3–4 szybkie opcje + „Wybierz innego piłkarza ›" / „Wybierz inny zespół ›", **deadline („do 30.08")**, metoda rozstrzygnięcia.
- **Backend dostarcza:**
  - `SeasonMarket { id, competitionId, type: "topScorer"|"winner"|"relegation"|"topAssists"|"cleanSheets"|"bestXI"|"playerOfSeason"|..., title, candidates: (Player|Team)[], deadline, resolutionMethod: "auto"|"manual", status: "open"|"closed"|"resolved" }`
  - dla rynków zawodniczych → kandydaci = Player[]; dla drużynowych (Zwycięzca/Spadkowicz) → Team[].
- **Punktacja:** trafiony rynek długoterminowy = **5 pkt** (do strojenia).
- **Deadline:** rynki rozstrzygają się na koniec sezonu — **format „do DD.MM", nie odliczanie minutowe.**

### 7.2. Cykl życia (stany)
| Stan | Frame | Opis |
|---|---|---|
| Do wytypowania | `Widok długoterminowych typów` 203:5956 | opcje wybieralne, „Zapisz typ" |
| Obstawione | 284:12584 (`status-prediction`) | „Twój typ: …", edytowalny do deadline |
| Rozstrzygnięty | 284:13263 | trafiony/nietrafiony + punkty; przy pudle pokazać zwycięzcę |

- **Backend (rozstrzygnięcie):** `SeasonMarketResult { marketId, userPick, actualWinner, hit, points, pointsPerGroup }`
- **Uwaga:** do potwierdzenia, czy stan rozstrzygnięty pokazuje **zdobyte punkty** i faktycznego zwycięzcę (jak w meczach).

### 7.3. Współdzielony `player-picker` / `team-picker`
Ten sam brakujący sheet co w meczu (3.2): dla rynków zawodniczych — lista zawodników; dla drużynowych — lista drużyn (herb + pozycja w tabeli). Search + single-select.

---

## 8. Filtrowanie

### 8.1. Filtr — Mecze (`filter-sheet`)
- **Status** (single-select, radio — jedna oś cyklu życia): Wszystkie / Do wytypowania / Trwające / Obstawione / Rozstrzygnięte.
- **Grupa** (single-select): nazwy grup usera. **BUG do naprawy:** komponent pokazuje wartości statusów zamiast nazw grup — podpiąć realne grupy.
- **Poza sheetem:** stepper daty (na pasku).
- **Backend dostarcza:** listę grup usera. Filtrowanie = parametry zapytania o listę spotkań.

### 8.2. Filtr — Długoterminowe (`filter-sheet`, wariant)
- **Status** (single-select): Wszystkie / Do wytypowania / Obstawione / Rozstrzygnięte. **(bez „Trwające" — rynki sezonowe nie mają minuty meczu.)**
- **Typ rynku** (multi-select): Król strzelców / Zwycięzca / Król asyst / Spadkowicz / Najlepsza 11 / Czyste konta…
- **Rozgrywki** (multi-select).
- **Sortowanie:** Termin rozstrzygnięcia / Liga / Typ rynku.
- **Bez kalendarza** (brak daty dziennej).
- **Reguła wygaszania (ważne):** niektóre typy rynku nie istnieją w niektórych rozgrywkach — „Spadkowicz" i „Najlepsza 11" **nie występują w pucharach** (Liga Mistrzów, Puchar Polski, Liga Europy). Gdy wybrany zakres czyni typ niemożliwym → **wyszarzyć** ten typ (i odwrotnie). Nigdy nie dopuszczać kombinacji dającej zawsze zero wyników.

---

## 9. Zbiorczy model danych (wyprowadzony z UI)

```
Sport { id, name, category, available, order }

Competition { id, sportId, name, country, region, type, order }
CompetitionCount { competitionId, date, matchCount, marketCount }

Team { id, name, crest, competitionId, leaguePosition? }
Player { id, name, teamId, position, photo?, seasonStat? }

Fixture {
  id, competitionId, homeTeamId, awayTeamId,
  kickoffTime, lockTime,
  status,            // scheduled | live | finished | postponed | cancelled
  liveMinute?, score{home,away}?
}

Prediction {                        // typ meczowy usera
  id, userId, fixtureId,
  exactScore{home,away},
  scorerPlayerId?, assistPlayerId?, cardsBucket?,
  status,                           // draft | saved | locked | resolved | void
  createdAt, updatedAt
}
PredictionResult { fixtureId, bets:[{type,predicted,actual,hit,points}], pointsPerGroup:[{groupId,points}] }

SeasonMarket {
  id, competitionId, type, title,
  candidates,                       // Player[] | Team[]
  deadline, resolutionMethod, status
}
SeasonPrediction { id, userId, marketId, pick, status, createdAt }
SeasonMarketResult { marketId, userPick, actualWinner, hit, points, pointsPerGroup }

TeamForm { teamId, last5, leaguePosition, goalsFor, goalsAgainst, recentMatches[] }
HeadToHead { fixtureId, meetings[], summary }
Lineup { fixtureId, confirmed, availableFrom, home{starting,subs,coach}, away{...} }
MatchStats { fixtureId, perHalf, possession, xG, shots, ... }
MatchEvents { fixtureId, events[] }

UserGroupContext { fixtureId, groups:[{id,name}] }   // w których grupach liczy się typ
```

**Zasada punktacji (istotne dla rozliczeń):**
- dokładny wynik = 3 pkt, sam zwycięzca = 1 pkt, każdy bonus (strzelec/asysta/kartki) = 1 pkt, rynek długoterminowy = 5 pkt;
- pudło = 0 (nigdy ujemne);
- punkty liczone i przechowywane **per kontekst grupy** (`pointsPerGroup`) — ta sama akcja typu, różne konteksty punktowania.

---

## 10. Wymagane zasoby / endpointy (propozycja)

| Ekran | Zasób / endpoint (koncepcyjnie) |
|---|---|
| Wybór sportu | `GET /sports` |
| Akordeon rozgrywek | `GET /sports/{id}/competitions` + `GET /competitions/counts?date=` |
| Lista spotkań ligi | `GET /competitions/{id}/fixtures?date=` |
| Szczegół meczu | `GET /fixtures/{id}` + `GET /fixtures/{id}/my-prediction` |
| Kandydaci (strzelec/asysta) | `GET /fixtures/{id}/players` |
| Zapis typu | `POST/PUT /fixtures/{id}/prediction` |
| Rozstrzygnięcie meczu | `GET /fixtures/{id}/prediction/result` |
| Forma | `GET /fixtures/{id}/form` + `GET /fixtures/{id}/h2h` |
| Składy | `GET /fixtures/{id}/lineups` |
| Statystyki | `GET /fixtures/{id}/stats` + `GET /fixtures/{id}/events` |
| Rynki długoterminowe | `GET /competitions/{id}/season-markets` |
| Zapis typu długoterminowego | `PUT /competitions/{id}/season-predictions` (batch na całą rozgrywkę; endpointu per rynek **nie ma**, decyzja 2026-08-01) |
| Grupy usera (filtr + kontekst) | `GET /me/groups` |

---

## 11. Otwarte kwestie / braki (do decyzji)

1. **`player-picker` / `team-picker` sheet** — nie istnieje w Figmie; blokuje strzelca/asystę (mecz) i wszystkie rynki długoterminowe. Do zaprojektowania i wpięcia.
2. **Zakładka „Statystyki"** — do wydzielenia jako osobny tab (obecnie zmieszana ze „Składy").
3. **Dostawca danych sportowych** — wybór API przesądza dostępność pól (xG, składy, strzelcy). TBD.
4. **Stan „nie wytypowano + rozstrzygnięty"** w liście spotkań (mecz, którego user nigdy nie otworzył).
5. **Bug etykiet** — w stanach zwiniętych nagłówki asysta/kartki bywają zdublowane jako „Kto strzeli gola".
6. **Bug filtra „Grupa"** — wartości statusów zamiast nazw grup.
7. **Nazewnictwo licznika** — „Wydarzenia" → „spotkania"/„typy" (zmienna per sport).
8. **Liga z 0 zdarzeń** w danym dniu — wyszarzyć czy ukryć?
9. **Single-expand akordeonu** — logika runtime, nie widać jej w statycznych frame'ach; wymaga implementacji per opis.
10. **Stany loading/empty/error** dla list — do uzupełnienia w designie.
11. **Długoterminowe rozstrzygnięte** — potwierdzić, że pokazują zdobyte punkty + faktycznego zwycięzcę.

---

*Dokument wyprowadzony ze struktury strony „Typowanie" (Figma `131:4667`) oraz ustaleń projektowych. Nazwy encji i endpointów są propozycją do uzgodnienia z backendem; źródłem prawdy dla treści pozostaje plik Figma.*

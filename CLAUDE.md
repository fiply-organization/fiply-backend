# CLAUDE.md — kontekst projektu dla agenta

Ten plik mówi **jak** budujemy. Zapisane tu i w `docs/agent/` decyzje są **już podjęte** —
nie podważaj ich bez wyraźnej prośby użytkownika. Decyzje **otwarte** są na początku
`docs/agent/decyzje.md` — dopytaj, zanim zaimplementujesz.

**Ten plik jest celowo krótki** (odchudzony 2026-12-22): niżej jest streszczenie reguł,
których nie wolno złamać, a pełne uzasadnienia leżą w `docs/agent/`. **Zanim ruszysz obszar,
przeczytaj jego plik** — „dlaczego" stoi tam, a bez niego łatwo „naprawić" coś, co jest celowe.
Nie dopisuj tu kroniki ani inwentarza klas i endpointów — to wyczytasz z kodu. Nowe ustalenie
trafia do pliku swojego obszaru; tutaj co najwyżej jedna linijka streszczenia.

## Mapa dokumentów

| § | Obszar | Plik |
|---|---|---|
| §2, 2a, 2b | moduły, zależności, URL-e, gotowość do wydzielenia, ponawianie zdarzeń, pula async | `docs/agent/architektura.md` |
| §4, §6 | tabele i migracje, model domeny, konwencje warstwy danych, cache katalogu | `docs/agent/model-i-dane.md` |
| §5 | punktacja, rynki sezonowe, rozliczanie, VOID/ABD/PST, skuteczność, blokada punktów | `docs/agent/scoring.md` |
| §7, 7a–7g, §8 | security, auth passwordless, push, OpenAPI, błędy, RODO, usunięcie konta, petycje, sekrety, logi | `docs/agent/bezpieczenstwo.md` |
| §9 | docker-compose, produkcja, Caddy, mock API-Football, mail | `docs/agent/infra.md` |
| §10 | klient API-Football, limity, flagi `covers_*`, synchronizacje | `docs/agent/api-football.md` |
| §11 | otwarte decyzje i wszystkie „Rozstrzygnięte …" (duży plik: szukaj po `K<nr>` albo haśle, nie czytaj w całości) | `docs/agent/decyzje.md` |
| §13 | pułapki stacku z pełnym opisem | `docs/agent/pulapki.md` |

Pozostałe źródła prawdy:

| Pytanie | Plik |
|---|---|
| Co zostało do zbudowania: status zadań | [projekt Fiply na GitHubie](https://github.com/orgs/fiply-organization/projects/1) (`gh issue list`); kontekst w `docs/todo.md` |
| Co człowiek musi ustawić sam: zmienne, reset bazy, zmiany w aplikacji, czekające decyzje | `docs/DO-USTAWIENIA.md` |
| Jak działa auth, jakie decyzje za nim stoją | `docs/agent/auth-plan.md` |
| Czego oczekuje front | `BACKEND-NEEDS.md` w repo aplikacji (`fiply-app`) |
| Co jest zaimplementowane | **kod** |
| Kolekcja Postmana (requesty ręczne) | `postman/` — **generowana** z kontraktu: `./gradlew test`, potem `python postman/generate_collection.py`; nie edytuj JSON-a ręcznie |

---

## 1. Czym jest projekt

Aplikacja typerska piłkarska (prediction game). Użytkownik typuje wyniki meczów
i rynki sezonowe; za trafienia dostaje punkty. Gra toczy się w grupach.
Dane piłkarskie pochodzą z **API-Football** (źródło prawdy, my cache'ujemy).

Klienci: web (React), iOS + Android (React Native + Expo). To repo = **backend**.

## 2. Architektura w skrócie

**Modularny monolit** na Spring Boot 4.1 + **Spring Modulith** (Java 25). Moduły
(`com.fiply.<moduł>`) komunikują się **wyłącznie przez publiczne API modułu i zdarzenia**,
nigdy przez wspólne tabele ani cudze klasy wewnętrzne — `ApplicationModules.verify()` pilnuje
tego w testach. Kolumna „zależy od" to `allowedDependencies` z `package-info.java`; zmieniasz
jedno — zmień oba (i tabelę w `docs/agent/architektura.md`).

| moduł | zależy od | odpowiedzialność |
|---|---|---|
| `football` | `shared` | sync i odczyt API-Football; pierwszy kandydat do wydzielenia — trzymaj najczyściej |
| `users` | `shared`, `config` | profil, konto, tożsamość passwordless; maile wysyła przez `config.mail` |
| `groups` | `shared`, `users`, `notifications`, `blocks` | grupy, członkostwo, sezony grupy, `PointRuleset` |
| `predictions` | `shared`, `football`, `groups`, `users`, `notifications` | typy, deadline, widoczność cudzych typów, ranking meczu |
| `scoring` | `shared`, `predictions`, `football`, `groups` | rozliczanie po meczu |
| `leaderboard` | `shared`, `users`, `groups`, `friends`, `predictions`, `ranks` | ranking punktowy grupy, tabela rangi (globalnie i wśród znajomych) |
| `friends` | `shared`, `users`, `notifications`, `blocks` | znajomi — dają wyłącznie zakładkę „Znajomi" w rankingu |
| `notifications` | `shared` | **wyłącznie dostarczanie** pushy i rejestr urządzeń |
| `ranks` | `shared`, `predictions`, `notifications` | drabinka 27 progów, pasek dywizji, sezony rang, zdarzenia i pushe rang |
| `achievements` | `shared`, `predictions` | odznaki, bez punktów i bez pusha |
| `moderation` | `shared`, `users`, `config` | zgłoszenia graczy, ich podgląd dla ADMIN-a i mail o nowym zgłoszeniu (przez `config.mail`); kary: ostrzeżenia (`/api/me/warnings`), blokada czasowa jest w `users` |
| `blocks` | `shared`, `users` | blokowanie graczy (Apple 1.2): blokada działa w obie strony i zamyka zaproszenia do znajomych i do grup |
| `petitions` | `shared`, `config` | petycje kibiców ze strony: licznik i podpis z double opt-in; podpisujący to nie konta |
| `appversion` | `shared` | wersja aplikacji w sklepach per platforma (`GET /api/app-version`, publiczne), zmieniana z panelu bez wdrożenia |
| `audit` | `shared`, `users` | dziennik akcji admina: zapisuje `AdminActionEvent` z każdego modułu, lista dla ADMIN-a |
| `shared` | — | typy bazowe i zdarzeń, interfejsy odwracające zależności; **bez logiki domenowej** |

`config` to konfiguracja aplikacji, nie moduł. Kto włada którymi URL-ami — `docs/agent/architektura.md`.

## 3. Stack

- Spring Boot 4.1.0 (Spring Framework 7) + Spring Modulith, **Java 25**, **Gradle**
- PostgreSQL 16, Flyway, `ddl-auto: validate`
- Redis 7 — rate-limit, cache
- **Auth passwordless** — backend **sam wystawia i waliduje JWT** (§7a), brak zewnętrznego IdP
- Mail: dev Mailpit, prod Amazon SES SMTP
- Docker Compose (cała infra lokalnie), springdoc-openapi 2.8.6

---

## Reguły, których nie wolno złamać

Streszczenie — uzasadnienia i wyjątki w plikach z mapy.

**Architektura (§2)**
- Zależność od `users` jest **wyłącznie prezentacyjna** (nick, avatar, `isActive`, `hasChosenNickname`).
  Tożsamość zalogowanego = `sub` z JWT (`sub` **jest** `users.id`). `notifications` i `scoring` nie zależą od `users`.
- Endpoint katalogowy, który zaczyna znać usera, **przenosi się do `predictions`** — nie dokładaj zależności do `football`.
- Gdy strzałka zależności tworzyłaby cykl, odwracamy ją interfejsem (`PersonalDataContributor`, `PlayerActivity`,
  `LedGroups`, `CompetitionCalendar` w `shared`; `GroupRankProvider` w `groups`). Sprawdź też cykl **beanów**, nie tylko typów.
- Port definiuje **moduł wołający**; `CurrentUserPort` jest celowo kopiowany w każdym module — nie konsoliduj.
- Do rejestru publikacji trafiają tylko `@ApplicationModuleListener`; są ponawiane (`EventPublicationResubmitter`),
  więc listener musi być **idempotentny**, a ze skutkiem zewnętrznym — odrzucać spóźnione wejście.
- Listenery async chodzą na `config/AsyncConfig` (bean nazwany też `taskExecutor`, kolejka nieograniczona).
  **Nie** zastępuj tego `simple.concurrency-limit` (zakleszczenie).

**Dane (§4, §6)**
- **Wdrożonych migracji NIE edytujemy** — produkcja ma dane od 2026-10-12, a Flyway sprawdza sumy kontrolne.
  Każda zmiana schematu to nowy plik na końcu, nazwany modułem (`V16__ranks_…`), zgodny wstecz (§9).
- Zero joinów i FK między modułami; referencje po `apiId` football; sezon = `(league_api_id, season_year)`, nie `seasons.id`.
- Pieniądze/kursy: `NUMERIC` + `BigDecimal`. Statystyki nullowalne — **brak danej to `null`, nie `0`** (wyjątek: `clean_sheets`).
- Snapshot kolumny z innego modułu: źródło niezmienne → wystarczy snapshot; zmienne → snapshot **ze zdarzeniem**.
- Tabel `season_markets` i katalogu odznak **nie ma i nie powinno być** — katalogiem są enumy.
- Predykcja nie ma kolumny statusu — stan jest pochodny.

**Scoring (§5)**
- Punktacja **stała i jedna dla wszystkich** (4/2/2/2/1, rynki sezonowe z `SeasonMarketScoring`); zmienia ją tylko migracja.
  Punktacji grupy nie ma — jedyny endpoint to publiczny `GET /api/scoring-rules`.
- Jedna predykcja na `(user, mecz/sezon, typ)`, **nie per grupa**. 4 zakłady meczowe niezależne; pole pominięte w zapisie
  zostawia zakład bez zmian; typu nie da się wycofać (brak `DELETE`).
- Rozliczenie **idempotentne**, tylko na `FINISHED`, z wyniku 90 minut; karny z serii się nie liczy; nieznany wynik → `VOID`
  (gole jako `Integer`, nie `int`). `ABD` czeka 3 dni; `PST` **wstrzymuje** typy (`held_at`), nie unieważnia.
- `scoring` nie pisze po tabelach `predictions` — woła `PredictionScoringApi`. Reguła dokładnego wyniku żyje w `predictions.ExactScoreRule`.
- Każdy, kto publikuje `UserPointsRecalculatedEvent`, liczy sumę **pod `pg_advisory_xact_lock(hashtext('points-settlement'))`**.
- Wartownik kolejności zdarzeń (porównanie znacznika + zapis) w **jednej instrukcji** (SQL / Lua).

**Bezpieczeństwo (§7, §8)**
- Nowy endpoint = adnotacje springdoc + reguła w `SecurityConfig` + test w `SecurityRulesTest`.
  **Pułapka `*`**: łapie dokładnie jeden segment, także literalne rodzeństwo `{id}` (stąd `/api/me/fixtures/days`).
- Reguły ról stawiaj w `SecurityConfig`, nie `@PreAuthorize`. ADMIN-a nadaje inny admin w panelu, potwierdzając kodem
  ze **swojego** maila (`AdminRoleService`); `/api/admin/**` sprawdza rolę w bazie przy każdym żądaniu (`AdminRoleFilter`).
- Refresh: rotacja + reuse-detection; **nie zdejmuj** `noRollbackFor` na `rotate`, `PESSIMISTIC_WRITE` na `findByTokenHash`
  ani blokady wiersza gracza (`lockOwner*`) przed rotacją i masowym unieważnianiem.
- Bez `@Transactional` wokół wywołań zdalnych (JWKS, SMTP, FCM); push idzie **po commicie**.
- Adres e-mail normalizuj tam, gdzie wchodzi; endpointy kodów nie zdradzają istnienia konta.
- Akcja stawiająca gracza przed innymi sprawdza `hasChosenNickname` (409 `NICKNAME_REQUIRED`).
- Każdy błąd to `ProblemDetail`; catch-all jest **jeden** (globalny), advice modułowe mają jawne `@Order`; własnego typu błędu nie wprowadzaj.
- Logi bez PII i tokenów — `LogMasking.describe(e)`. Sekrety tylko przez `${ZMIENNA}`, nigdy w repo.
- Nowy moduł z danymi per user: **kontrybutor RODO**, sprzątanie na `UserDeletedEvent`, a gdy zostawia trwały ślad — `PlayerActivity`.
- Publiczny endpoint dostaje pusty `@SecurityRequirements`; nie dodawaj `produces` do kontrolerów;
  nie dopisuj ręcznie `@ApiResponse(200)` (robi to `OpenApiConfig`); kolidujące rekordy → `@Schema(name = ...)`.
- Pole rekordu odpowiedzi, które bywa `null`, nosi JSpecify `@Nullable` (w razie wątpliwości też); `required` dokłada `RecordSchemaNullability`.

**API-Football (§10)**
- Zasób listowy → **zawsze `getAllPages`**; pierwsza strona bez `page`.
- `ApiFootballBackoffException` łap **osobno i wcześniej** niż `ApiFootballException`; nowe błędy rozpoznawaj po kluczach `errors`.
- Dławik jest na kliencie — **żadnego `Thread.sleep` w pętlach syncu**. Nie loguj `account` z `/status`.
- `covers_*`: brak bloku znaczy „pokryte" (fail-open), filtr stoi w zapytaniu, nie w pętli.

**Infra (§9)** — wdrożenie przez `deploy/deploy.sh` (bez przestoju): migracje **zgodne wstecz**, każde `@Scheduled` z `@SchedulerLock`. Produkcja: `COMPOSE_PROFILES=proxy`, wzór `.env.production.example`, `SPRING_PROFILES_ACTIVE=prod`
(walidator `ProductionConfigurationCheck`). Porty wiązane do `127.0.0.1`. Zajęty port hosta → zmień port, nie wiązanie.

---

## 12. Styl pracy z tym repo

- **ŻADNYCH komentarzy w kodzie** — zero `//`, `/* */`, `/** */`. Kod ma być samoopisowy.
  Tekst nieunikniony w kodzie (logi, komunikaty wyjątków, identyfikatory, nazwy testów)
  → **po angielsku**. Proza, dokumentacja, ten plik → **po polsku**.
- Dokumentacja API = **adnotacje springdoc**, nie Javadoc.
- Trzymaj kod w odpowiednim module; nie przeciekaj logiki do `shared`.
- Zmiana schematu → **nowy plik migracji na końcu** (§6), nigdy edycja wdrożonego.
- Każda zmiana w modelu pieniędzy/kursów → sprawdź, czy to `BigDecimal`/`NUMERIC`.
- **Nowy endpoint = adnotacje springdoc + reguła w `SecurityConfig` + wpis
  w `SecurityRulesTest`.** Request ręczny daje generowana kolekcja Postmana.
- Po zmianach `./gradlew test` — pilnuje też granic modułów. Liczbę przejść czytaj
  z `build/test-results/test/*.xml`: Gradle drukuje podsumowanie **tylko przy porażce**, więc
  „BUILD SUCCESSFUL" nie mówi, ile testów faktycznie się wykonało.
- **CI/CD: testy lokalnie, GitHub tylko wdraża** (szczegóły i bramka SSH w `docs/agent/infra.md`). Hook `pre-push`
  testuje wypychany commit i ustawia status `tests`; bez niego `deploy.yml` nie wdroży. Push na `master` = **dev**,
  **prod tylko ręcznie** („Run workflow” → `prod`). Push bez hooka: ręcznie `ci.yml`. Push samej dokumentacji
  (`*.md`, `docs/`, `http/`, `postman/`) nic nie odpala.
- **Hook `pre-push` leży w `.githooks/` i każdy klon musi go włączyć raz:**
  `git config core.hooksPath .githooks` (Git nie wersjonuje `.git/hooks`). Potrzebuje zalogowanego `gh`.
  ⚠️ **Gdy Docker nie działa, hook blokuje push** — bez Dockera wywala się ~76 testów integracyjnych (§13),
  a CI już tego za hook nie łapie.
- ⚠️ **Pliki mają CRLF, więc skryptowana podmiana z `\n` cicho nie trafia**, a build zostaje zielony. Używaj
  `\r?\n` i **asercji na liczbę podmian**.
- **Seedy `@Sql` w testach są współdzielone i nie resetują się same** (`ON CONFLICT DO NOTHING`).
  Test, który modyfikuje zaseedowany wiersz, sprząta po sobie w `@AfterEach` — inaczej wywraca
  **inne** testy w tej samej klasie, i to takie, które z jego zmianą nie mają nic wspólnego.
- Po domkniętej pozycji zamknij jej ticket (`Fixes #nr` w PR); punkt bez ticketu odhacz w `docs/todo.md`. **Nie dopisuj tu kroniki „co zrobione"** —
  ten plik ma zostać krótki, żeby dało się go czytać w całości przed pracą.

### Jak pracować

- **Działaj samodzielnie** w granicach prośby. Pytaj, gdy decyzja jest otwarta (`docs/agent/decyzje.md`), prośba ma
  dwa istotnie różne znaczenia albo krok jest nieodwracalny lub dotyka produkcji. Drobne założenie przyjmij i nazwij.
- **Najprostsze rozwiązanie, najmniejszy diff**: bez funkcji, abstrakcji i konfiguracji, o które nikt nie prosił.
  Sprzątaj tylko po swojej zmianie; cudzy martwy kod zgłoś, nie kasuj. Widzisz prostszą drogę, powiedz.
- **Błąd zaczynaj od testu, który go odtwarza.** W trakcie puszczaj testy swojej klasy lub modułu
  (`./gradlew test --tests '...'`), pełny zestaw raz na końcu.
- Status z dokumentu sprawdź w kodzie, zanim oprzesz na nim plan.

---

## 13. Pułapki stacku (pełny opis: `docs/agent/pulapki.md`)

- **Jackson 3** (`tools.jackson`), w testach `JacksonJsonHttpMessageConverter`. **Health** w `org.springframework.boot.health.contributor`.
  `UNPROCESSABLE_CONTENT` zamiast `UNPROCESSABLE_ENTITY`.
- Nowy `@ControllerAdvice` → jawny `@Order(HIGHEST_PRECEDENCE)`, inaczej catch-all robi z 404 → 500.
- `application.yaml`: drugi blok o tym samym kluczu nie pozwala wstać kontekstowi.
- Bliźniacze `@Component` w różnych modułach → jawne nazwy beanów.
- `contextLoads` i ~76 testów integracyjnych wymagają **Dockera**; bez niego padają i to nie błąd w kodzie.
- Czas przez bean `Clock`, nie `Instant.now()`.
- Dane, które pojawiają się z czasem: **200 z pustą treścią + `available`/`availableFrom`**, nie 404.
- Dzień liczy się w strefie z `zone`, domyślnie `app.display-zone`, nigdy w UTC; koniec dnia to początek następnego, nie `+24 h`.
- Hibernate robi INSERT-y **przed** DELETE-ami → `flush()` po kasowaniu.
- `@Modifying` omija kontekst persystencji → `findById` w tej samej transakcji zwraca stary stan.

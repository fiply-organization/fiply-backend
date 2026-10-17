# Instrukcje Copilota dla Fiply Backend

## Build i testy

Projekt wymaga JDK 25. Gradle jest dostarczany przez wrapper; nie instaluj osobnej wersji Gradle.

```bash
./gradlew test
./gradlew test --tests "com.fiply.users.internal.AuthServiceTest"
./gradlew test --tests "com.fiply.users.internal.AuthServiceTest.theEmailCodePathGetsTheSameSecondChance"
```

Na Windows użyj `.\gradlew.bat` zamiast `./gradlew`. Testy integracyjne korzystają z Testcontainers i wymagają działającego Dockera. Sam wynik `BUILD SUCCESSFUL` nie podaje liczby testów; raporty znajdują się w `build/test-results/test/*.xml`.

Mock API-Football ma osobny zestaw testów (Node.js 20 lub nowszy):

```bash
cd mock-api-football
npm test
```

Repozytorium nie konfiguruje osobnego lintera. `./gradlew test` jest podstawową weryfikacją. Testy uruchamia lokalny hook `pre-push` (włączany raz: `git config core.hooksPath .githooks`): testuje wypychany commit (backend i mock), wymaga zalogowanego `gh` oraz Dockera i ustawia na commicie status GitHuba `tests`. GitHub Actions nie testuje przy pushu: `deploy.yml` tylko wdraża commit z tym statusem, a `ci.yml` uruchamia się wyłącznie ręcznie.

## Architektura

To modularny monolit Spring Boot 4.1 / Java 25 z Spring Modulith: jeden backend, ale z egzekwowanymi granicami modułów. Główne moduły domenowe w `src/main/java/com/fiply` to:

- `football` — synchronizuje i udostępnia dane API-Football; API-Football jest źródłem prawdy, backend przechowuje lokalny cache.
- `predictions` — typy meczowe i sezonowe, terminy oraz reguły widoczności cudzych typów.
- `scoring` — rozlicza typy po meczu; `leaderboard` udostępnia rankingi, a `ranks` obsługuje drabinkę rang.
- `groups`, `friends`, `users`, `notifications` — grupy, znajomości, konta passwordless i dostarczanie pushy.
- `moderation`, `achievements` — zgłoszenia graczy oraz odznaki.
- `shared` — wspólne typy bazowe, zdarzenia i porty; bez logiki domenowej. `config` to konfiguracja aplikacji, nie moduł Modulitha.

Moduły komunikują się przez publiczne API i zdarzenia Springa, nie przez klasy wewnętrzne ani tabele innych modułów. Zależności modułów deklaruje `allowedDependencies` w `package-info.java`; granice sprawdza test Modulitha. Port definiuje moduł, który go wywołuje. Gdy potrzeba nowej zależności tworzącej cykl, preferuj port lub zdarzenie zamiast poszerzania zależności.

PostgreSQL i migracje Flyway przechowują trwały stan; Redis służy m.in. rate limitingowi, cache i migawkom. Szczegóły modelu, właścicieli endpointów oraz przepływów zdarzeń są w `docs/agent/architektura.md` i `docs/agent/model-i-dane.md`.

## Konwencje specyficzne dla repozytorium

- Przed zmianą przeczytaj odpowiedni dokument w `docs/agent/`: architektura, dane, scoring, bezpieczeństwo, infrastruktura i integracja API-Football mają tam wiążące decyzje oraz uzasadnienia. `CLAUDE.md` zawiera ich mapę i najważniejsze reguły.
- Otwarte decyzje są na początku `docs/agent/decyzje.md`; przed implementacją, która zależy od jednej z nich, zapytaj użytkownika. Nie zmieniaj rozstrzygniętych decyzji bez wyraźnej prośby.
- Moduły nie współdzielą tabel ani kluczy obcych. Referencje do danych piłkarskich między modułami używają `apiId`; nie łącz bezpośrednio tabel różnych modułów.
- Produkcja korzysta już z Flyway: nie edytuj wdrożonych migracji. Zmianę schematu dodaj jako nową migrację na końcu, nazwaną modułem i zgodną wstecz ze starą wersją aplikacji.
- Zdarzenia mogą być dostarczane ponownie i poza kolejnością. Listenery rejestrowane przez `@ApplicationModuleListener` muszą być idempotentne; przy skutkach zewnętrznych uwzględnij też spóźnione zdarzenia.
- Każdy nowy endpoint wymaga adnotacji springdoc, jawnej reguły w `SecurityConfig` oraz testu w `SecurityRulesTest`. Reguły dostępu do ról definiuj centralnie, nie przez `@PreAuthorize`.
- Błędy API zwracaj jako `ProblemDetail`; modułowe `@ControllerAdvice` muszą mieć jawne `@Order`. Nowy cykliczny job wymaga `@SchedulerLock`.
- Czas w logice deadline'ów pobieraj przez wstrzyknięty `Clock`. Dla dat kalendarzowych uwzględniaj strefę `zone` albo domyślną strefę aplikacji — nie zakładaj UTC.
- Nie dodawaj komentarzy do kodu. Teksty w kodzie (np. logi i komunikaty) pisz po angielsku; dokumentację po polsku.
- Testy z `@Sql` mogą współdzielić seedowane wiersze. Jeśli test je modyfikuje, przywróć stan po teście, zwykle w `@AfterEach`.

Wdrażanie opisują `docs/agent/infra.md` oraz `.github/workflows/`. Kolekcja Postmana jest generowana z kontraktu — nie edytuj jej JSON-a ręcznie.

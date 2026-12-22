# Pułapki stacku (§13)

Wydzielone z `CLAUDE.md` 2026-12-22 bez zmian treści; w `CLAUDE.md` §13 zostało streszczenie.

## 13. Pułapki tego stacku (kosztowały czas, nie odkrywaj ponownie)

- **Jackson 3.** Boot 4.1 ma główny databind `tools.jackson:jackson-databind` (Jackson 2 tylko
  tranzytywnie). W testach MockMvc używaj `JacksonJsonHttpMessageConverter`, nie przestarzałego
  `MappingJackson2…`. Jackson 3 domyślnie serializuje daty jako ISO-8601 — nie trzeba wyłączać
  timestampów.
- **Boot 4 przeniósł health z actuatora do własnego artefaktu.** `HealthIndicator` i `Health`
  mieszkają w `org.springframework.boot.health.contributor` (jar `spring-boot-health`), **nie**
  w `org.springframework.boot.actuate.health`. Import z tutoriali pod Boot 3 się nie skompiluje.
- **Spring 7 deprecations.** `HttpStatus.UNPROCESSABLE_ENTITY` → `UNPROCESSABLE_CONTENT`,
  `status().isUnprocessableEntity()` → `isUnprocessableContent()` (RFC 9110).
- **`@ControllerAdvice` bez `@Order` ma `LOWEST_PRECEDENCE` — tyle samo co globalny catch-all.**
  Przy remisie kolejność rozstrzyga się przypadkiem, więc `handleAnythingElse(Exception)`
  potrafi przechwycić modułowe 404 i zamienić je w 500. Handlery modułowe mają
  `@Order(HIGHEST_PRECEDENCE)`, globalny `LOWEST_PRECEDENCE` — **dodając nowy advice, nadaj mu
  kolejność jawnie.**
- **Dwa bloki o tym samym kluczu w `application.yaml` to twardy błąd startu**
  (`DuplicateKeyException` ze snakeyaml, kontekst w ogóle nie wstaje). `server:` występuje raz —
  dopisuj do istniejącego bloku, nie twórz drugiego.
- **Kolizja nazw beanów.** Dwie klasy `@Component` o tej samej nazwie w różnych modułach
  (np. bliźniacze `JwtCurrentUserAdapter`) → `ConflictingBeanDefinitionException`.
  Nadaj jawne nazwy: `@Component("...")`. Łapie to `contextLoads` **przed** Dockerem.
- **`contextLoads` wymaga Dockera** (Testcontainers). Bez Docker Desktop padają testy
  integracyjne, reszta przechodzi — to nie jest błąd w kodzie.
- **Deadline testowalny przez bean `Clock`** (`config/ClockConfig`), nie `Instant.now()`
  rozsiane po serwisach.
- **Empty-state to kontrakt, nie 404.** Endpointy, których dane pojawiają się w czasie
  (składy, statystyki), zwracają **200 z pustą treścią + `available`/`availableFrom`**.
- **Parametr `date`/`month`** (lista meczów rozgrywek, liczniki, kalendarz) liczy dzień w strefie
  z parametru **`zone`** (IANA, zegar telefonu — decyzja 2026-09-24, K55), a bez niego w
  `app.display-zone` (default `Europe/Warsaw`), nigdy w UTC. Strefę domyślną zna wyłącznie `football`
  (`FootballApiImpl.dayZone`), `predictions` przekazuje `null` dalej. Koniec dnia to **początek
  następnego dnia w tej strefie**, nie `+24 h` — w dzień zmiany czasu doba ma 23 albo 25 godzin.
  Nieznana strefa to 400 (`TypeMismatch`), nie cichy powrót do Warszawy.
- **`groups` to poprawna nazwa tabeli** w Postgresie — zarezerwowane jest `GROUP`, nie `GROUPS`.
- **Hibernate porządkuje INSERT-y PRZED DELETE-ami.** „Skasuj wiersze i wstaw nowe" w jednej
  transakcji (`replaceLeagues` w grupach) wywala się na unique, mimo że kod czyta się poprawnie —
  bo delete poleci dopiero na commicie. Wymuś kolejność `flush()` po kasowaniu. Ta sama rodzina
  pułapek co niżej: **kolejność instrukcji w kodzie ≠ kolejność SQL-a**.
- **Bulk update JPQL (`@Modifying`) omija kontekst persystencji.** `UserRepository.applyPointsIfNewer`
  pisze prosto do bazy, więc `findById` **w tej samej transakcji** zwróci encję sprzed zapisu
  (dostaniesz ją z cache'u 1. poziomu, nie z bazy). Listener punktów nic po zapisie nie czyta,
  więc jest bezpieczny — ale jeśli kiedyś dopiszesz odczyt, zrób go w osobnej transakcji albo
  po `flush()`+`clear()`. Ta sama pułapka wywróciła pierwszą wersję testu.
- **Wartownik kolejności zdarzeń trzymaj w JEDNEJ instrukcji.** `UserPointsRecalculatedEvent`
  niesie **total absolutny**, a zdarzenia bywają nie po kolei i przychodzą at-least-once.
  Sprawdzenie „czy nowszy" w Javie, a potem zapis, to klasyczny lost update przy dwóch
  równoległych listenerach. `users` (warunkowy `UPDATE ... WHERE points_calculated_at <`) porównuje
  znacznik i pisze **atomowo**; nowy odbiorca tego zdarzenia ze stanem musi robić tak samo.

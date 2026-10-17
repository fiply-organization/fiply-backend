# Fiply — backend

Backend aplikacji typerskiej Fiply: modularny monolit Spring Boot 4.1 + Spring Modulith (Java 25),
PostgreSQL, Redis, dane piłkarskie z API-Football. Klienci (React Native + Expo, web) żyją w repo `fiply-app`.

Zasady pracy, mapa dokumentów i reguły, których nie wolno łamać: **`CLAUDE.md`**.

## Start

```bash
cp .env.example .env
docker compose up -d --build
./gradlew test
git config core.hooksPath .githooks
```

Compose stawia całe środowisko dev (Postgres, Redis, mock API-Football, Mailpit, backend).
Testy integracyjne potrzebują Dockera (Testcontainers). Hook `pre-push` testuje wypychany commit
i ustawia status `tests`, bez którego `master` się nie wdroży (`docs/agent/infra.md`).

## Układ repo

| Ścieżka | Co tam jest |
|---|---|
| `src/` | kod i testy; moduły w `src/main/java/com/fiply/<moduł>` |
| `docs/agent/` | wiążące decyzje i uzasadnienia per obszar (architektura, dane, scoring, bezpieczeństwo, infra, API-Football, auth) |
| `docs/todo.md` | kontekst prac; status zadań jest w projekcie Fiply na GitHubie |
| `docs/prod-readiness.md` | co naprawić przed pierwszym wdrożeniem |
| `docs/DO-USTAWIENIA.md` | co człowiek musi ustawić sam |
| `docs/raporty/` | jednorazowe raporty: audyt, test obciążeniowy, zgodność z aplikacją |
| `deploy/` | wdrożenie blue/green, Caddy, kopie bazy |
| `.github/workflows/` | wdrożenie dev/prod i ręczne CI |
| `.githooks/` | hook `pre-push` z testami |
| `mock-api-football/` | mock API-Football dla dev i testów |
| `postman/` | kolekcja generowana z kontraktu OpenAPI |
| `audit/` | skrypty pomiarów i testów obciążeniowych |
| `dev/` | narzędzia lokalne: seed grup, strona logowania Google |
| `data/team-kits/` | domyślne stroje drużyn: eksport z prod, CSV i skrypt ładujący do `team_season_kits` |

# Testy i pokrycie

Testy: 1013, pominięte: 0, porażki: 0, błędy: 0, klasy: 153, suma czasu klas: 125 s

## Najwolniejsze klasy testowe

| klasa | testy | s |
|---|---:|---:|
| `FiplyApplicationTests` | 1 | 29.9 |
| `config.EventPublicationResubmitterIntegrationTest` | 1 | 9.8 |
| `ranks.internal.RankIntegrationTest` | 12 | 8.0 |
| `users.EmailCodeAuthIntegrationTest` | 5 | 6.9 |
| `users.CodeSpacingIntegrationTest` | 1 | 6.7 |
| `predictions.internal.SettlementFanOutIntegrationTest` | 2 | 6.1 |
| `users.internal.AccountExportIntegrationTest` | 4 | 5.9 |
| `notifications.internal.NotificationDeliveryIntegrationTest` | 10 | 5.9 |
| `football.CatalogCacheTest` | 5 | 5.7 |
| `OpenApiContractTest` | 10 | 3.3 |
| `predictions.internal.ConcurrentSettlementIntegrationTest` | 1 | 3.3 |
| `scoring.internal.PointsEventChainIntegrationTest` | 3 | 2.7 |
| `groups.internal.GroupLifecycleIntegrationTest` | 24 | 1.7 |
| `football.internal.FootballApiImplBracketTest` | 9 | 1.5 |
| `SecurityRulesTest` | 5 | 1.5 |

## Pokrycie per moduł (linie, gałęzie)

| moduł | linie | gałęzie |
|---|---:|---:|
| `achievements` | 91% (72/79) | 83% (10/12) |
| `com/fiply` | 33% (1/3) | – |
| `config` | 99% (274/278) | 86% (67/78) |
| `football` | 78% (2417/3095) | 66% (1000/1519) |
| `friends` | 86% (174/203) | 79% (44/56) |
| `groups` | 90% (434/481) | 84% (122/146) |
| `leaderboard` | 93% (302/323) | 82% (129/158) |
| `moderation` | 88% (52/59) | 88% (7/8) |
| `notifications` | 54% (138/254) | 46% (35/76) |
| `predictions` | 92% (1487/1618) | 83% (608/736) |
| `ranks` | 94% (444/473) | 78% (146/186) |
| `scoring` | 86% (49/57) | 81% (21/26) |
| `shared` | 100% (73/73) | 100% (8/8) |
| `users` | 88% (797/904) | 76% (171/224) |

## Klasy krytyczne (rozliczenie, auth, deadline) — gałęzie poniżej 80%

| klasa | linie | gałęzie | metody bez pokrycia |
|---|---:|---:|---|
| `users/internal/identity/token/JwtKeyConfig` | 55% (18/33) | 50% (2/4) | fromPem |
| `scoring/internal/adapter/FootballResultsAdapter` | 100% (8/8) | 50% (1/2) | – |
| `users/internal/identity/social/JwksIdentityVerifier` | 62% (18/29) | 0% (0/12) | verify, emailVerified |
| `users/internal/identity/social/SocialVerifiers` | 50% (4/8) | 0% (0/2) | verify |
| `users/internal/identity/EmailCodeSendBudget` | 78% (14/18) | 60% (6/10) | – |
| `users/internal/identity/OAuthClientProperties` | 100% (3/3) | 50% (2/4) | – |
| `users/internal/identity/EmailChangeTicket` | 77% (10/13) | 50% (3/6) | – |
| `users/internal/identity/EmailCodeAttemptBudget` | 89% (8/9) | 50% (1/2) | – |
| `predictions/internal/PredictionScoringApiImpl` | 96% (52/54) | 76% (16/21) | – |
gradle exit 0

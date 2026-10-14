## Przebieg w przedziałach 60 s

| min | VU | RPS | p50 ms | p95 ms | p99 ms | błędy % | statusy ≠2xx | CPU backend % | CPU PG % | CPU k6 rdzeń % | RSS backend MB | Hikari aktywne (max) | Hikari czekające (max) | async kolejka (max) | PG czeka na lock (max) | zdarzenia w kolejce (max) |
|---:|---:|---:|---:|---:|---:|---:|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| -1 | 1 | 40 | 7 | 11 | 16 | 0.00 | – | 32 | 11 | 18 | 1349 | 2 | 0 | 0 | 0 | 0 |
| 0 | 2 | 114 | 7 | 10 | 15 | 0.00 | – | 51 | 17 | 16 | 1349 | 2 | 0 | 0 | 0 | 0 |
| 1 | 3 | 229 | 6 | 10 | 16 | 0.00 | – | 88 | 30 | 22 | 1349 | 6 | 0 | 0 | 0 | 0 |
| 2 | 37 | 456 | 7 | 20 | 79 | 0.00 | – | 143 | 51 | 37 | 1349 | 20 | 80 | 0 | 0 | 0 |
| 3 | 531 | 760 | 145 | 796 | 1340 | 0.00 | – | 203 | 78 | 69 | 1350 | 20 | 493 | 0 | 0 | 0 |
| 4 | 1092 | 306 | 772 | 3092 | 4761 | 0.00 | – | 208 | 77 | 61 | 1350 | 20 | 1088 | 0 | 0 | 0 |

## Endpointy przy szczycie (1092 VU, 1 przedziałów)

| endpoint | żądań | p50 ms | p95 ms | p99 ms | max ms |
|---|---:|---:|---:|---:|---:|
| `POST /api/auth/refresh` | 18344 | 772 | 3092 | 4761 | 11835 |

# Opóźnienia zdarzenie → NotificationsApi.send, mecz 14933221

Zdarzenie = zapis wyniku w `fixtures` (ta sama transakcja publikuje zdarzenie); wysyłka = log `LoggingPushSender` (pierwszy i ostatni z paczki).

| zdarzenie | czas zdarzenia (UTC) | pushy | pierwszy po (s) | ostatni po (s) |
|---|---|---:|---:|---:|
| gol 1:0 | 14:01:00.301 | 2000 | 0.04 | 0.17 |
| gol 1:1 | 14:11:01.973 | 2000 | 0.09 | 0.24 |
| gol 1:2 | 14:16:02.636 | 2000 | 0.05 | 0.22 |
| koniec meczu (rozliczenie) | 14:17:56.988 | 2000 | 38.19 | 38.30 |

## Rozliczenie i skutki w tle

| co | wierszy | od (s po gwizdku) | do (s po gwizdku) |
|---|---:|---:|---:|
| settled | 4000 | 1.5 | 1.5 |
| ranks | 2000 | 10.3 | 38.2 |
| points | 2000 | 1.7 | 1.7 |

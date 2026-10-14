# Połączenie z bazą w fazie AFTER_COMMIT

Aktywne połączenia przed transakcją: 0, po wszystkim: 0.

| zapytanie w listenerze | aktywne na wejściu do listenera | EntityManager wciąż związany z wątkiem | aktywne po zapytaniu |
|---|---:|---|---:|
| nie | 1 | true | 1 |
| tak | 1 | true | 1 |

Klasa beana: com.fiply.AfterCommitConnectionProbeTest$Probe$$SpringCGLIB$$0

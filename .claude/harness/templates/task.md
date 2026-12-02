<!-- Cuerpo de un issue type:task (analyst) o type:cr (reviewer).
     Etiquetas: type:task|type:cr + agent:<owner>. Título: "<capa>: <frase corta>".
     El bloque harness es lo que lee task.py: sin él no se puede abrir ninguna fase. -->
Parte de #<feature>

```harness
feature: #<feature>
owner: domain-engineer
depends: []
criteria: [CA-1]
tests:
  - src/test/java/com/simulator/domain/engine/ExampleTest.java
files:
  - src/main/java/com/simulator/domain/engine/Example.java
```

## Objetivo
Una o dos frases.

## Casos de test (para test-designer)
- `returns_...` — entrada, salida esperada, por qué. Semilla fija si hay aleatoriedad.
- Propiedades/invariantes a cubrir (OHLC, volumen ≥ 0, determinismo).

## Pistas de implementación (para el owner)
Fórmulas, firmas públicas esperadas, dónde encaja. Sin código completo.

## Fuera de alcance de esta tarea
Ficheros y comportamientos que NO se tocan.

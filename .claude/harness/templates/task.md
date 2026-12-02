---
id: T01
title: Frase corta
owner: domain-engineer   # domain-engineer | api-engineer | ui-designer
depends: []
criteria: [CA-1]
tests:
  - src/test/java/com/simulator/domain/engine/ExampleTest.java
files:
  - src/main/java/com/simulator/domain/engine/Example.java
---

# T01 — Frase corta

## Objetivo
Una o dos frases.

## Casos de test (para test-designer)
- `returns_...` — entrada, salida esperada, por qué. Semilla fija si hay aleatoriedad.
- Propiedades/invariantes a cubrir (p. ej. OHLC, volumen ≥ 0, determinismo).

## Pistas de implementación (para el owner)
Fórmulas, firmas públicas esperadas, dónde encaja. Sin código completo.

## Fuera de alcance de esta tarea
Ficheros y comportamientos que NO se tocan.

## Notas de ejecución
(Las rellena el orquestador: evidencia de RED, de GREEN y de verify.)

# 0003 — Dominio en Java puro y determinista

- **Estado:** Aceptada
- **Fecha:** 2026-11-25
- **Decisores:** @javier

## Contexto

El valor del simulador está en la reproducibilidad: dos ejecuciones con la misma semilla deben
producir exactamente las mismas velas. Si el motor depende de Spring, del reloj del sistema o de
aleatoriedad global, perdemos esa garantía y la capacidad de hacer golden tests.

## Decisión

El paquete `domain` no depende de Spring, Jackson, JPA ni del reloj del sistema. Toda aleatoriedad
se inyecta mediante `RandomProvider` con semilla explícita.

## Alternativas consideradas

- **Motor dentro de `service`:** cómodo al principio, pero acopla la simulación al framework y
  dificulta tests rápidos y reproducibles.

## Consecuencias

- Tests del motor en milisegundos, sin contexto de Spring.
- Golden tests estables entre máquinas y versiones de la JVM.
- ArchUnit prohíbe imports de framework en `domain`.
- Un test de pureza prohíbe `Math.random()`, `new Random()`, `Instant.now()`, etc.

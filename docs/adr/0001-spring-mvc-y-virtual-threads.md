# 0001 — Spring MVC con virtual threads en lugar de WebFlux

- **Estado:** Aceptada
- **Fecha:** 2026-11-25
- **Decisores:** @javier

## Contexto

El backend ejecuta simulaciones Monte Carlo, una carga **CPU-bound**. Necesitamos además exponer
SSE para progreso y una API REST convencional.

## Decisión

Usar **Spring MVC** con virtual threads (`spring.threads.virtual.enabled=true`) y Java 25.

## Alternativas consideradas

- **WebFlux:** excelente para muchas conexiones I/O concurrentes, pero aquí el cuello de botella es
  la CPU. Obligaría a hacer offload a un pool igualmente y a contaminar el dominio con tipos reactivos.

## Consecuencias

- Código síncrono, simple y fácil de testear.
- SSE mediante `SseEmitter`; suficiente para este producto.
- **No migrar a WebFlux sin un ADR nuevo.** Si algún día hace falta, será un endpoint aislado, no
  una reescritura del backend.

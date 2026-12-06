# 0004 — Usar TA4j para indicadores técnicos, aislado tras un puerto del dominio

- **Estado:** Aceptada
- **Fecha:** 2026-12-03
- **Decisores:** @javier

## Contexto

La feature #1 introduce estrategias de trading evaluadas mediante backtest sobre las velas
simuladas. La primera estrategia, «Cruce de medias», necesita medias móviles (SMA y EMA), y las
siguientes necesitarán más indicadores técnicos. Escribir y mantener cada indicador a mano tiene
coste y riesgo de errores. El dominio debe seguir siendo Java puro y determinista (ADR 0003).

## Decisión

Usamos `org.ta4j:ta4j-core` como librería de indicadores. Solo el paquete
`com.simulator.service.indicators` puede importar `org.ta4j..`; el dominio define sus propios
puertos con tipos del JDK y del dominio (empezando por `domain.indicator.MovingAverageCalculator`),
y ese paquete los implementa con TA4j.

- El cálculo usa `DoubleNum` para mantener `double` en el bucle (AGENTS.md, regla 4).
- La semántica de cada indicador la fijan nuestros tests y las features, no los valores por
  defecto de TA4j. Por ejemplo, una media no existe antes de su vela n y la EMA se siembra con la
  SMA(n); el adaptador corrige lo que TA4j haga distinto.
- ArchUnit verifica que `domain` no depende de `org.ta4j..` y que ningún paquete fuera de
  `service.indicators` lo hace.

## Alternativas consideradas

- **Implementar los indicadores a mano en `domain`.** Sin dependencias, pero cada indicador nuevo
  supone escribir y validar fórmulas que la librería ya ofrece probadas.
- **Usar TA4j directamente en `domain`.** Menos código, pero acopla el modelo a tipos de terceros
  (`BarSeries`, `Num`, `Rule`) y contradice el espíritu de ADR 0003.
- **Adaptador dentro de `domain` (`domain.indicator.ta4j`).** Descartado: rompería la regla de
  que `domain` solo depende del JDK.

## Consecuencias

- El dominio sigue dependiendo solo del JDK: ADR 0003 no cambia.
- Cambiar de librería o de versión solo afecta a `service.indicators` y a sus tests.
- Entran como dependencias transitivas de compilación `commons-math3` y `gson`, además de
  `slf4j-api`, que ya estaba.
- Los tests del adaptador comprueban valores calculados a mano, de modo que una actualización de
  TA4j que cambie la semántica se detecta en el build.
- **No** debe usarse TA4j fuera de `service.indicators`, ni exponer sus tipos en puertos del
  dominio, sin un ADR nuevo.

# 0007 — Guardar los tickers reales en SQLite con Spring JDBC y Flyway

- **Estado:** Aceptada
- **Fecha:** 2026-12-09
- **Decisores:** @javier

## Contexto

La watchlist vive en memoria: al reiniciar el backend se pierden los tickers reales importados y hay
que volver a descargarlos, gastando cuota de Twelve Data (ADR 0006). Hace falta una persistencia
local, sin servidor, que devuelva exactamente las mismas velas (los backtests son deterministas) y
cuyo esquema pueda evolucionar. `docs/conventions.md` excluye JPA e Hibernate del dominio.

## Decisión

- Dependencias, con versiones del BOM de Spring Boot: `spring-boot-starter-jdbc` (`JdbcClient`,
  `DataSourceTransactionManager`, HikariCP), `spring-boot-starter-flyway` (en Spring Boot 4 la
  autoconfiguración de Flyway vive en `spring-boot-flyway`; el starter trae `flyway-core`, que ya
  incluye SQLite) y `org.xerial:sqlite-jdbc` en `runtime`.
- Base de datos SQLite en un fichero local: `./data/simulator.db` por defecto, configurable con
  `simulator.database.file`. `config` crea el directorio y `data/` está en `.gitignore`.
- Solo se guardan los activos con origen importado: id, posición en la watchlist, símbolo, nombre
  guardado, nombre, moneda y velas. Las acciones simuladas siguen en memoria.
- `persistence.WatchlistRepository` implementa `SimulationRepository`: las simuladas van a memoria y
  las reales a SQLite y a memoria (primero a disco). Al construirse carga las reales, antes de que el
  servidor acepte peticiones. `SimulationService` no cambia.
- `persistence.sqlite` accede con `JdbcClient` y `TransactionOperations`: sustituir un ticker
  (cabecera, borrado e inserción de velas) es atómico.
- Una fila por vela con precios `REAL` (double de 8 bytes): los valores vuelven idénticos bit a bit.
  Se aparta de la preferencia de `docs/conventions.md` por blobs para resultados de «caminos × velas»
  porque aquí hay un solo camino de unas 5100 velas como máximo, y las filas dan integridad (clave
  por fecha) sin un formato de serialización propio.
- Esquema con migraciones de Flyway en `src/main/resources/db/migration`. Una migración publicada no
  se edita: los cambios van en una nueva.
- Tests con SQLite temporal: `@TempDir` en los tests de persistencia y un fichero por contexto de
  Spring en `target/test-data/`.
- ArchUnit: solo `com.simulator.persistence.sqlite..` y `com.simulator.config..` pueden depender de
  `java.sql..`, `javax.sql..`, `org.springframework.jdbc..`, `org.flywaydb..` y `org.sqlite..`.

## Alternativas consideradas

- **Fichero JSON propio**: sin dependencias, pero sin transacciones ni migraciones, con más código a
  mano para escrituras atómicas y versiones del formato.
- **H2 en fichero**: también es una dependencia, con un formato de fichero menos estable entre
  versiones.
- **JPA o Hibernate**: excesivo para dos tablas y contrario a las convenciones del proyecto.
- **PostgreSQL**: exige un servidor; fuera de alcance de la feature.
- **Liquibase**: más pesado que Flyway para migraciones SQL simples.
- **Un blob JSON por ticker**: una escritura por ticker, pero añade un formato que versionar y no
  aporta nada con un solo camino.

## Consecuencias

- Los tickers reales sobreviven a los reinicios con las mismas velas; repetir un backtest no vuelve
  a llamar a Twelve Data.
- SQLite admite un solo escritor: basta, porque `SimulationService` ya serializa las escrituras.
- Si el fichero está dañado o una fila incumple el invariante de vela, el arranque falla con un
  error claro en vez de cargar datos corruptos.
- Hay que actualizar la sección «Persistencia» de `docs/architecture.md`.
- **No** deben guardarse simulaciones, backtests ni resultados de estrategias, usar otra base de datos
  ni introducir JPA sin un ADR nuevo.

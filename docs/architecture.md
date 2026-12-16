# Arquitectura

## Vista general

```mermaid
flowchart LR
  Web["web/ · Vite + TypeScript"] -->|"HTTP / SSE"| Api

  subgraph Backend["Spring Boot 4 · Java 25"]
    Api["api · controllers + DTOs"]
    Service["service · casos de uso"]
    Domain["domain · motor Java puro"]
    Persistence["persistence · repositorios"]
    Config["config · wiring"]

    Api --> Service
    Service --> Domain
    Service --> Persistence
    Persistence --> Domain
    Config -.-> Api
    Config -.-> Service
    Config -.-> Persistence
  end
```

## Capas y reglas de dependencia

| Paquete | Responsabilidad | Puede depender de |
|---|---|---|
| `api` | HTTP: controllers, DTOs, validación de entrada, errores | `service`, `domain` |
| `service` | Casos de uso, orquestación, transacciones | `domain`, `persistence` |
| `domain` | Modelo, motor Monte Carlo, eventos, calendario | **nada** (solo JDK) |
| `persistence` | Implementaciones de repositorios y adaptadores de salida (ADR 0005) | `domain` |
| `config` | `@Configuration`, properties, beans | todas |

Reglas que ArchUnit hace cumplir:

1. `domain` no importa Spring, Hibernate, JPA ni Jackson.
2. `api` no accede directamente a `persistence`.
3. `persistence` no accede a `service` ni a `api`.
4. Las dependencias apuntan siempre hacia dentro (`api → service → domain`).

## Flujo de una simulación

```text
POST /api/v1/simulations
        │
        ▼
api.SimulationController        valida el DTO de entrada
        │
        ▼
service.SimulationService       aplica reglas de negocio y límites
        │
        ▼
domain.SimulationEngine         bucle diario determinista:
        │                         difusión → eventos → vela OHLCV
        ▼
service guarda el resultado
        │
        ▼
persistence.SimulationRepository
```

El motor recibe una semilla y un `RandomProvider`; nunca lee el reloj ni genera aleatoriedad global.

## Dónde va cada cosa

| Si estás añadiendo… | Va en… |
|---|---|
| Un endpoint REST | `api/controllers` + DTO en `api/request` o `api/response` |
| Un mapeo DTO ↔ dominio | `api/mappers` |
| Un `@ExceptionHandler` | `api/handlers` |
| Una regla de negocio o caso de uso | `service` |
| Una excepción de negocio | `service/exceptions` |
| Unas `@ConfigurationProperties` | `service/properties` |
| Una fórmula, proceso estocástico o tipo del modelo | `domain/engine` o `domain/model` |
| Un `@Bean`, property o filtro web | `config` |
| Un repositorio (JPA, in-memory) | `persistence` |
| Un cliente de un servicio externo (ADR 0006) | `persistence/<proveedor>` |
| Un esquema de base de datos (ADR 0007) | `src/main/resources/db/migration` (Flyway) |
| Un test de arquitectura | `src/test/java/com/simulator` |

## Contrato de API

Fuente única: los controllers y DTOs. No existe documentación de endpoints escrita a mano.

```text
Controller/DTO → springdoc → /v3/api-docs → docs/api/openapi.json
                                   │
                                   ├─ Swagger UI (/swagger-ui.html)
                                   └─ web/src/api/schema.d.ts (tipos TS)
```

- `docs/api/openapi.json` es un snapshot generado y versionado.
- `OpenApiSnapshotTest` compara el contrato vivo con el snapshot. Si cambia y no lo regeneras,
  `verify` falla.
- Regenerar: `./scripts/api-docs.sh`.
- En CI solo se compara: nunca se escribe.
- Versionado en la ruta: `/api/v1/...`.
- Errores con `ProblemDetail` (RFC 7807).

## Persistencia

El puerto se define en `domain` y el adaptador vive en `persistence`, de modo que cambiar de base de
datos no toque la lógica.

- Las acciones simuladas viven en memoria: se reproducen con su semilla y se pierden al reiniciar.
- Los tickers reales importados se guardan en SQLite (ADR 0007), con Spring JDBC (`JdbcClient`) y
  migraciones de Flyway en `src/main/resources/db/migration`. El fichero por defecto es
  `./data/simulator.db` (ignorado por git) y se cargan en la watchlist al arrancar.
- Los eventos programados de los tickers reales también se guardan en SQLite (ADR 0008, tabla
  `scheduled_event`); los calendarios de las simuladas viven en memoria.
- La curva de tipos (`IRX` y `FVX`) y las instantáneas de cadenas de opciones de mercado, usadas para
  valorar con r(T) y calibrar la superficie, también se guardan en SQLite (ADR 0009, migración V3).
  Se cargan a mano desde ficheros CSV; la aplicación no se conecta a Interactive Brokers.
- Solo `persistence` y `config` usan JDBC; ArchUnit lo verifica.

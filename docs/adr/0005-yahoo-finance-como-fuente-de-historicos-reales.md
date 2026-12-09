# 0005 — Importar históricos reales de Yahoo Finance con el HttpClient del JDK tras un puerto del dominio

- **Estado:** Reemplazada por 0006
- **Fecha:** 2026-12-08
- **Decisores:** @javier

## Contexto

La feature #37 importa velas diarias reales de un ticker para verlas y aplicarles estrategias. Es la
primera integración con un servicio externo. Restricciones: dominio puro y determinista (ADR 0003),
capas `api → service → domain`, `service → persistence → domain` (ADR 0002), sin dependencias
nuevas sin ADR (AGENTS.md, regla 6) y tests sin red. La API pública de gráficos de Yahoo Finance no
pide clave, pero no es oficial y sus condiciones solo admiten uso personal.

## Decisión

- El dominio declara el puerto `domain.port.MarketDataSource` con tipos propios (`MarketHistory`,
  `MarketSession`) y dos errores (`UnknownTickerException`, `MarketDataUnavailableException`).
- El adaptador vive en `persistence.yahoo`: `persistence` es la capa de adaptadores de salida que
  implementan puertos del dominio y solo depende de él.
- HTTP con `java.net.http.HttpClient` del JDK y JSON con Jackson 3 (`tools.jackson.databind`), que ya
  llega con `spring-boot-starter-webmvc`. No se añade nada a `pom.xml`.
- Endpoint `GET https://query1.finance.yahoo.com/v8/finance/chart/{símbolo}?period1&period2&interval=1d`,
  con User-Agent de navegador, timeout de 10 s y sin reintentos ni caché.
- Las velas se ajustan en el dominio y se guardan en el repositorio de la watchlist. Después nada
  vuelve a llamar a Yahoo: el ticker real es un dato fijo y los backtests son deterministas.
- Si Yahoo falla, cambia o limita el acceso, la importación responde 502 con un mensaje en español y
  el resto de la aplicación sigue funcionando.
- Tests: respuestas grabadas en `src/test/resources/yahoo/` y `com.sun.net.httpserver.HttpServer`
  del JDK en 127.0.0.1. Ningún test sale a internet.
- ArchUnit: solo `com.simulator.persistence.yahoo..` puede depender de `java.net.http..`.

## Alternativas consideradas

- **Librería cliente de Yahoo** (p. ej. yahoofinance-api): dependencia nueva, poco mantenida y
  frágil ante los mismos cambios de la API.
- **`RestClient` de Spring**: válido, pero acopla el adaptador a Spring sin ganar nada frente al
  cliente del JDK.
- **Adaptador en `service`** (como TA4j en ADR 0004): `service` haría I/O de red, y su cobertura
  obligatoria del 100 % forzaría tests de red en esa capa.
- **Paquete de primer nivel `integration`**: cambia ADR 0002 y las reglas de ArchUnit sin necesidad.
- **Descargar desde el front**: CORS, User-Agent no controlable y lógica de datos en `web/`.
- **Fuentes con clave** (Alpha Vantage, etc.): fuera de alcance de la feature.

## Consecuencias

- El dominio sigue dependiendo solo del JDK; ADR 0003 no cambia.
- Cambiar de proveedor solo toca `persistence.yahoo` y su cableado en `config`.
- Asumimos que la API no es oficial: puede romperse o limitar peticiones (HTTP 429) sin aviso.
- `persistence` pasa a alojar también adaptadores de salida remotos. Hay que actualizar la tabla
  «Dónde va cada cosa» de `docs/architecture.md`.
- **No** deben añadirse otros proveedores, clientes HTTP de terceros, reintentos, cachés ni datos
  intradía sin un ADR nuevo.

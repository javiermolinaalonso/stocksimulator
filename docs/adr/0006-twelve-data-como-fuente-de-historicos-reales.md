# 0006 — Importar históricos reales de Twelve Data con el HttpClient del JDK tras el puerto del dominio

- **Estado:** Aceptada
- **Fecha:** 2026-12-09
- **Decisores:** @javier
- **Reemplaza a:** 0005

## Contexto

La importación de tickers reales de #37 usa la API no oficial de gráficos de Yahoo Finance
(ADR 0005), que ahora rechaza las peticiones con HTTP 429: en la práctica no se puede importar nada.
Twelve Data ofrece una API oficial con clave personal. Su plan gratuito cubre acciones y ETFs de
EE. UU., admite 8 peticiones por minuto y devuelve como máximo 5000 valores por petición. Las
restricciones de 0005 siguen en pie: dominio puro y determinista (ADR 0003), capas de ADR 0002,
tests sin red y ninguna dependencia nueva sin ADR.

## Decisión

- Se mantiene el puerto `domain.port.MarketDataSource` con sus tipos (`MarketHistory`,
  `MarketSession`). Se añaden tres errores en `domain.market`: `MarketDataNotConfiguredException`
  (falta la clave), `MarketDataRateLimitedException` (cuota) y `TickerNotInPlanException` (el plan
  de la clave no cubre el ticker).
- El adaptador vive en `persistence.twelvedata`, con `java.net.http.HttpClient` del JDK y Jackson 3
  (`tools.jackson.databind`), que ya llega con `spring-boot-starter-webmvc`. Se retira
  `persistence.yahoo` con sus tests y fixtures.
- Petición: `GET https://api.twelvedata.com/time_series` con `interval=1day`, `adjust=all`,
  `order=ASC`, `outputsize=5000`, `start_date`, `end_date` (un día de margen; el recorte exacto lo
  hace `AdjustedCandles`) y `apikey`. Timeout de 10 s, sin reintentos, colas ni caché.
- Los periodos se trocean en ventanas de 5000 días naturales como máximo, que se piden una tras otra:
  ninguna ventana puede superar el límite de 5000 sesiones. Veinte años son dos peticiones. Si falla
  una ventana, falla la importación entera.
- Con `adjust=all` los OHLC ya vienen ajustados por splits y dividendos: el adaptador entrega
  `adjustedClose = close` (factor 1 exacto) y `AdjustedCandles` sigue recortando, descartando
  sesiones incompletas y ampliando high y low.
- `time_series` no trae el nombre de la empresa: se usa el símbolo. No se llama a `/profile` ni a
  `/symbol_search`, que gastarían cuota en cada importación.
- La clave se lee de la variable de entorno `TWELVEDATA_API_KEY`
  (`simulator.twelve-data.api-key`). Sin ella la aplicación arranca y la importación responde un
  error claro. La clave nunca se escribe en el repositorio, en logs, en motivos de excepción ni en
  respuestas; las propiedades no la muestran en `toString`.
- Errores, según el `code` del cuerpo (o el estado HTTP si no hay cuerpo de error): 404 «…available
  starting with…» → fuera del plan; otro 404 → ticker desconocido; 429 → cuota; 400 «No data is
  available…» → ventana sin sesiones; cualquier otro código, red, timeout o respuesta ilegible → no
  disponible (502).
- Tests: respuestas grabadas en `src/test/resources/twelvedata/` y `com.sun.net.httpserver.HttpServer`
  en 127.0.0.1; la configuración de test fuerza una clave vacía. Ningún test sale a internet.
- ArchUnit: solo `com.simulator.persistence.twelvedata..` puede depender de `java.net.http..`.

## Alternativas consideradas

- **Seguir con Yahoo Finance**: no oficial, solo para uso personal y hoy bloqueada con HTTP 429.
- **Otras fuentes con clave** (Alpha Vantage, etc.): límites diarios más bajos en el plan gratuito
  o ajuste por dividendos solo en planes de pago.
- **SDK de Twelve Data o cliente HTTP de terceros**: dependencia nueva sin ganancia frente al
  cliente del JDK.
- **`RestClient` de Spring**: acopla el adaptador a Spring sin ganar nada (como en 0005).
- **Ajustar nosotros** (`adjust=none` más los endpoints de splits y dividendos): más peticiones,
  más cuota y más lógica que mantener.
- **Pedir el nombre con `/profile` o `/symbol_search`**: una petición más por importación con un
  límite de 8 por minuto.

## Consecuencias

- El dominio sigue dependiendo solo del JDK; ADR 0003 no cambia.
- Importar exige una clave personal de Twelve Data; sin ella el resto de la aplicación funciona.
- Con 8 peticiones por minuto, varias importaciones seguidas pueden agotar la cuota: el usuario ve
  un mensaje y vuelve a intentarlo. Reintentos o colas requieren un ADR nuevo.
- El nombre mostrado de un ticker real es su símbolo.
- Los mercados no estadounidenses dependen del plan de la clave.
- El contrato cambia el origen `YAHOO_FINANCE` por `TWELVE_DATA`.
- **No** deben añadirse otros proveedores, clientes HTTP de terceros, reintentos, colas, cachés ni
  datos intradía sin un ADR nuevo.

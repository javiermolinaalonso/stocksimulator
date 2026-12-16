# 0009 — Guardar en SQLite la curva de tipos y las cotizaciones de opciones de mercado

- **Estado:** Aceptada
- **Fecha:** 2026-12-16
- **Decisores:** @javier

## Contexto

La feature #278 calibra la superficie de volatilidad implícita contra cadenas de opciones reales y
valora la prima con un tipo sin riesgo r(T) por plazo en lugar de un 4 % fijo. Para ello hacen falta
dos conjuntos de datos de mercado que hoy no se guardan: la curva de tipos de EE. UU. (cierres
diarios de los índices `IRX` y `FVX` de CBOE) y las instantáneas de cadenas de opciones públicas de
SPY, IWM, XLF y otras acciones. Se descargan a mano, en una sesión de desarrollo, con el conector de
Interactive Brokers. Los ADR 0007 y 0008 limitan lo que se persiste y exigen un ADR nuevo para
guardar otra cosa.

## Decisión

- Se guardan en SQLite, con una migración aditiva `V3` (no toca las tablas ni los datos
  existentes):
  - los puntos de la curva de tipos: fecha, plazo, tipo anual continuo y serie de origen;
  - las instantáneas de cadena: activo, fecha, spot y dividend yield del mercado (anulable);
  - los contratos de cada instantánea: tipo, strike, vencimiento, bid y ask.
- Solo son datos públicos de mercado. No se guarda nada de la cuenta (posiciones, saldos, órdenes,
  identificadores).
- La aplicación no se conecta a Interactive Brokers en ejecución. Los datos entran por un comando de
  importación desde ficheros CSV que prepara el orquestador; la renovación es manual.
- Adaptadores `SqliteRateCurveStore` y `SqliteMarketSnapshotStore` en `persistence.sqlite`, tras
  puertos definidos en `domain.port`. El dominio sigue siendo Java puro.
- La curva guardada se aplica al valorar la cadena: la última con fecha menor o igual a la sesión y,
  si no hay ninguna, el tipo configurado, de modo que sin datos el resultado es el actual.
- Sin dependencias nuevas: se reutilizan `JdbcClient`, Flyway y SQLite del ADR 0007, y el acceso JDBC
  sigue confinado a `persistence.sqlite` y `config`.

## Alternativas consideradas

- **Ficheros CSV en el repositorio**: sin transacciones ni consultas por fecha, y mezcla datos de
  mercado con el código.
- **Conectar la aplicación a Interactive Brokers**: exige sesión y credenciales en ejecución; queda
  fuera de alcance.
- **Guardar solo el informe de calibración**: impide recalibrar o auditar con otros parámetros.
- **Tipo fijo configurable**: no refleja que el tipo depende del plazo y de la fecha.

## Consecuencias

- La base de datos crece con las instantáneas descargadas; es regenerable desde el conector.
- La migración V3 es aditiva y no se puede editar una vez publicada: cualquier cambio de esquema va
  en una migración nueva.
- Importar las velas de un símbolo con `calibration import` sustituye la serie importada que ya
  hubiera con ese símbolo (por ejemplo, la de Twelve Data pasa a ser la de Interactive Brokers).
- Cualquier otro dato guardado, o cambiar de base de datos, requiere un ADR nuevo.

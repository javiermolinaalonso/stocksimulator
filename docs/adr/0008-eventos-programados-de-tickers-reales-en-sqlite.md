# 0008 — Guardar en SQLite los eventos programados de los tickers reales

- **Estado:** Aceptada
- **Fecha:** 2026-12-16
- **Decisores:** @javier

## Contexto

El calendario de eventos programados (#258) alimenta la cadena de opciones con la prima de eventos.
Las acciones simuladas llevan un calendario base determinista que se recalcula a partir de su id,
así que no hace falta guardarlo. En los tickers reales no existe calendario base: sus eventos los da
de alta el usuario a mano y, si no se guardan, se pierden al reiniciar. El ADR 0007 limita lo que se
guarda de un ticker real a su ficha y sus velas, y obliga a un ADR nuevo para persistir otra cosa.

## Decisión

- Se guardan en SQLite únicamente los eventos programados de los activos con origen importado, en
  una tabla nueva `scheduled_event` creada por la migración aditiva `V2__create_scheduled_events.sql`
  (no toca las tablas ni los datos existentes).
- Los calendarios de las acciones simuladas, base o editados, siguen en memoria y se pierden al
  reiniciar, igual que las simulaciones (ADR 0007).
- `persistence.EventCalendarStore` implementa `EventCalendarRepository`: escribe primero en disco y
  después en memoria, y carga los calendarios de los tickers reales al construirse.
- Un calendario editado hasta quedar vacío se distingue de uno «nunca editado» en memoria. En disco
  un ticker real sin eventos no deja filas.
- Sin dependencias nuevas: se reutilizan `JdbcClient`, Flyway y SQLite del ADR 0007, y el acceso JDBC
  sigue confinado a `persistence.sqlite` y `config`.

## Alternativas consideradas

- **No guardarlos**: los eventos de los tickers reales se perderían en cada reinicio y habría que
  volver a escribirlos a mano.
- **Guardar también los calendarios de las simuladas**: las simulaciones no sobreviven al reinicio,
  así que las filas quedarían huérfanas.
- **Fichero JSON aparte**: duplica la gestión de ficheros, sin transacciones ni migraciones.
- **Importarlos de un servicio externo**: exige una API con clave y una dependencia nueva; queda
  para una feature posterior con su propio ADR.

## Consecuencias

- Los eventos manuales de un ticker real sobreviven a los reinicios y siguen alimentando su cadena.
- La migración V2 se aplica sobre `./data/simulator.db` al arrancar; es aditiva y no se puede editar
  una vez publicada: cualquier cambio de esquema va en una migración nueva.
- No debe guardarse nada de las simulaciones ni de sus calendarios, ni cambiar la base de datos, sin
  un ADR nuevo.

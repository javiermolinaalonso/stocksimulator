# 0002 — Estructura de paquetes por capas

- **Estado:** Aceptada
- **Fecha:** 2026-11-25
- **Decisores:** @javier

## Contexto

Necesitamos límites claros para que cualquier persona o agente sepa dónde va cada cosa, y para que
el motor de simulación no dependa del framework.

## Decisión

Organizar el backend en cinco paquetes de primer nivel:

- `api` — controllers, DTOs y errores HTTP.
- `service` — casos de uso y orquestación.
- `domain` — modelo y motor, Java puro.
- `persistence` — adaptadores de persistencia.
- `config` — configuración y wiring.

## Alternativas consideradas

- **Por feature:** buena para dominios grandes, pero aquí el simulador es un único dominio y las
  capas comunican mejor la dirección de dependencias.
- **Todo en `service`:** mezcla HTTP, negocio y persistencia; imposible de testear en aislamiento.

## Consecuencias

- Dirección de dependencias única: `api → service → domain`.
- `domain` se puede testear sin levantar Spring.
- ArchUnit hace cumplir las reglas; una violación rompe el build.

# web/ — reglas del frontend

Hereda [`../AGENTS.md`](../AGENTS.md). Además:

- TypeScript estricto. Prohibido `any` (ESLint lo bloquea).
- Sin lógica de simulación: el front solo consume `/api` y pinta.
- Los tipos de la API se generan desde OpenAPI; no se escriben a mano.
- HTML + TypeScript. No introduzcas frameworks (React, Vue, etc.) sin un ADR.
- Antes de terminar: `npm --prefix web run lint`, `typecheck` y `test` en verde.

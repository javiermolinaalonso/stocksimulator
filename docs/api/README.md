# API

`openapi.json` es un **artefacto generado**. No se edita a mano.

- Regenerar: `./scripts/api-docs.sh`
- Explorar en vivo: `./mvnw spring-boot:run` → <http://localhost:8080/swagger-ui.html>
- Contrato crudo: <http://localhost:8080/v3/api-docs>

El test `OpenApiSnapshotTest` falla si un controller cambia el contrato y el snapshot no se
regenera. En CI no se escribe nada: solo se compara.

Los tipos TypeScript se generan desde este JSON en `web/src/api/schema.d.ts` y no se versionan.

# Convenciones

## Idioma

- Código, nombres de clases, métodos, variables y commits: **inglés**.
- Documentación, ADRs y comentarios de diseño: **español**.
- Mensajes de error expuestos al usuario: español, sin jerga técnica.

## Java

- Java 25. Usa `record` para DTOs y valores inmutables; clases solo cuando haya estado mutable.
- Sin Lombok. Sin campos públicos. Inmutabilidad por defecto.
- `Optional` solo como valor de retorno, nunca como campo ni parámetro.
- Excepciones de negocio propias en `domain` o `service`; no expongas excepciones de infraestructura.
- Prohibido `System.out`. Usa el logger (SLF4J).
- Formato: Spotless con google-java-format. No discutas el formato en revisiones.

## Dominio y persistencia

`domain` no usa Hibernate ni Spring Data JPA. Son detalles de infraestructura y acoplan el modelo
al esquema, a los proxies y al ciclo de vida de la sesión.

- En `domain`: records/POJOs **sin anotaciones**. Validación en constructores compactos o factorías.
- En `persistence`: entidades JPA (`@Entity`) y mappers entidad ↔ dominio.
- El puerto (por ejemplo `SimulationRepository`) devuelve tipos de dominio; el adaptador JPA lo
  implementa en `persistence`.
- Bean Validation se aplica en los DTOs de `api`, no en el dominio.

Duplicar modelo de dominio y modelo de persistencia es intencional: cada uno evoluciona por motivos
distintos. Para resultados grandes (caminos × velas), prefiere JSONB/Parquet antes que una fila por
vela.

## Servicio

- Casos de uso en `service`.
- Excepciones de negocio en `service/exceptions`; ninguna otra clase de `service` puede extender
  `Throwable`. ArchUnit lo verifica en ambos sentidos.
- `@ConfigurationProperties` en `service/properties`; ArchUnit exige que todo tipo anotado viva en
  un paquete `properties` y que ese paquete solo contenga propiedades.

## Números y determinismo

- `double` dentro del motor; `BigDecimal` solo al serializar dinero o precios de presentación.
- Toda aleatoriedad usa `RandomProvider` con semilla derivada (`seed + pathIndex`).
- El dominio no lee el reloj: recibe fechas y un `Clock` si hace falta.
- Mismo `seed` + misma configuración ⇒ mismo resultado, byte a byte. Hay golden tests.

## Modelo de velas

Toda vela generada debe cumplir, sin excepciones:

```text
low <= min(open, close) <= max(open, close) <= high
volume >= 0
```

Si una implementación puede violarlo, es un bug. Los tests de invariantes son obligatorios.

## Eventos

- Los tipos de evento son un `enum` en `domain`.
- Los parámetros (magnitud, multiplicador de volatilidad, duración) viven en configuración
  (`events.yml` o properties), no hardcodeados en el motor.
- Cada evento declara: alcance (`single`, `sector`, `market`), si es programado o de Poisson,
  si su impacto es permanente o transitorio, y si ocurre en la apertura.

## API

- Rutas versionadas: `/api/v1/...`.
- DTOs de entrada y salida separados del dominio. Nunca serialices entidades de dominio directamente.
- Paquetes: `api/controllers`, `api/request`, `api/response`, `api/mappers`, `api/handlers`.
- Todo objeto de transferencia termina en `Dto` y vive en `api/request` o `api/response`. ArchUnit
  falla si aparece un `*Dto` fuera de esos paquetes o un tipo sin sufijo dentro de ellos.
- Validación con Jakarta Bean Validation en los DTOs de entrada.
- Errores con `ProblemDetail` y un `@RestControllerAdvice` global.
- Cambios de contrato ⇒ actualizar OpenAPI y regenerar tipos del front.

## Comentarios

El código se explica por sí mismo. Un comentario que repite lo que hace la línea siguiente es ruido
y se elimina.

- Permitido: *por qué* no evidente, invariantes, workarounds, referencia a un ADR o a una regla.
- Prohibido: comentar el *qué*, código comentado, Javadoc que repite la firma, `TODO` sin issue.
- `package-info.java`: una frase por paquete; es documentación, no comentario.
- Si un bloque necesita explicación, primero extrae un método con nombre expresivo.

## Documentación

- API: generada por springdoc desde controllers/DTOs. `docs/api/openapi.json` es el snapshot y
  `./scripts/api-docs.sh` lo regenera. `OpenApiSnapshotTest` falla si hay drift.
- Tipos TS: `web/src/api/schema.d.ts` se genera desde el OpenAPI; no se edita ni se versiona.
- Arquitectura, convenciones y ADRs: manuales y cortos. Enlazan a la API, no la duplican.
- README: solo arranque y mapa; los detalles viven en `docs/`.
- Prohibido mantener tablas de endpoints a mano.

## Tests

- JUnit 5 + AssertJ.
- Un test por comportamiento, nombre descriptivo en inglés (`returns_candle_with_consistent_ohlc`).
- **Deterministas**: semilla fija, `Clock` inyectado, sin `Thread.sleep`, sin depender del orden de
  ejecución ni de estado compartido entre tests.
- Toda la lógica de `domain` y `service` tiene test unitario. JaCoCo exige 100 % de líneas y 90 % de
  ramas en esos paquetes.
- Fixtures y builders compartidos en `src/test/java/com/simulator/support/`; usa
  `@ParameterizedTest` en lugar de copiar casos.
- Tests de arquitectura con ArchUnit (se ejecutan en cada `verify`).
- Golden tests con semilla fija para el motor.
- Prohibido `@Disabled`. Si un test es lento, etiquétalo y justifícalo.

## Duplicación

- DRY se aplica al conocimiento, no a la sintaxis. Espera a la tercera repetición antes de abstraer.
- Fuente única para parámetros de eventos, fórmulas y constantes.
- En tests, comparte fixtures; no copies bloques de setup.
- jscpd se ejecuta en `verify` con umbral del 5 % y 70 tokens mínimos, sobre producción y tests.

## Configuración

- `application.yml` para configuración de Spring.
- `@ConfigurationProperties` (records) para configuración propia; nada de `@Value` disperso.
- Secretos por variables de entorno; nunca en el repositorio.

## Git

- Conventional Commits: `feat:`, `fix:`, `test:`, `docs:`, `refactor:`, `chore:`.
- Un cambio lógico por commit. No mezcles refactor y feature.
- Antes de commit: `./mvnw -q spotless:apply` y los tests de lo que cambias. `./scripts/verify.sh`
  lo ejecuta la CI en cada PR y debe estar en verde antes de fusionar.

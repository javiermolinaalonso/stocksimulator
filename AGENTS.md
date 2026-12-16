# AGENTS.md

> Fuente de verdad para cualquier agente o persona que escriba código en este repositorio.
> Si algo aquí contradice a `docs/`, gana este archivo; si el cambio es deliberado, abre un ADR.

## Proyecto

Simulador de acciones sintéticas: motor Monte Carlo **determinista** que genera velas diarias
(OHLCV) afectadas por eventos (earnings, noticias, macro, corporativos). Backend Java 25 +
Spring Boot 4 (Spring MVC) y frontend Vite + TypeScript.

## Mapa del repositorio

- `src/main/java/com/simulator/domain/` — modelo y motor de simulación. **Java puro**: prohibido
  Spring, Hibernate, JPA, Jackson y cualquier dependencia de infraestructura. Subpaquetes:
  `model` (tipos), `engine` (motor) y `port` (interfaces de salida).
- `src/main/java/com/simulator/service/` — casos de uso y orquestación. Subpaquetes: `exceptions`
  (excepciones de negocio) y `properties` (`@ConfigurationProperties`). ArchUnit impide sacarlos
  de ahí.
- `src/main/java/com/simulator/persistence/` — adaptadores de persistencia.
- `src/main/java/com/simulator/api/` — capa HTTP en subpaquetes: `controllers`, `request`,
  `response`, `mappers` y `handlers`. Todo DTO termina en `Dto` y vive en `request` o `response`;
  ArchUnit lo verifica.
- `src/main/java/com/simulator/config/` — `@Configuration`, `@ConfigurationProperties` y wiring.
- `web/` — frontend TypeScript. Sin lógica de simulación.
- `docs/` — arquitectura, convenciones y ADRs.
- Issues de GitHub — features (Type `Feature`) y tareas (Type `Task`; las del reviewer con la
  etiqueta `change-request`) del arnés de agentes en `.claude/`. Ningún agente trabaja sobre algo
  que no exista como issue.

## Comandos

- `./scripts/verify.sh` — formatea, compila, testea y analiza. **Lo ejecuta la CI de GitHub en cada PR
  (`--ci`) y debe estar en verde antes de fusionar**; no se ejecuta en local en el ciclo de
  `/deliver`. Antes de dar una tarea por terminada, en local: `./mvnw -q spotless:apply` y los tests
  de la tarea (`./mvnw -q test -Dtest=...`), sin contextos de Spring salvo los de la propia tarea.
- `./scripts/api-docs.sh` — regenera `docs/api/openapi.json` y los tipos TS tras cambiar la API.
- `./mvnw spring-boot:run` — backend en `http://localhost:8080`.
- `npm --prefix web run dev` — frontend en `http://localhost:5173` (proxy `/api` → `:8080`).
- `./mvnw test` — tests rápidos.

## Reglas no negociables

1. **Determinismo.** Toda aleatoriedad del dominio pasa por una semilla explícita
   (`seed + pathIndex`). Prohibido en `domain/`: `Math.random()`, `new Random()`,
   `ThreadLocalRandom`, `Instant.now()`, `LocalDate.now()`, `System.currentTimeMillis()`,
   `System.nanoTime()`. Hay tests que lo verifican.
2. **Dominio puro.** `domain/` no importa Spring, Hibernate, JPA, Jackson ni infraestructura.
   ArchUnit lo verifica.
3. **Capas.** `api → service → domain`; `service → persistence`; `persistence → domain`.
   `api` nunca accede a `persistence`.
4. **Números.** `double` en el bucle de simulación. `BigDecimal` solo en el borde de presentación.
5. **Invariantes de vela.** `low <= min(open, close) <= max(open, close) <= high` y `volume >= 0`.
6. **Dependencias nuevas.** Requieren aprobación humana y un ADR. No las añadas por iniciativa propia.
7. **Decisiones arquitectónicas.** No cambies nada de `docs/adr/` sin un ADR nuevo. Si crees que algo
   "sería mejor", propón; no lo implementes por tu cuenta.
8. **Tests.** No borres, desactives ni marques tests como `@Disabled`. Si algo falla, arréglalo o pregunta.
9. **Cambios pequeños.** Nada de refactors colaterales, reformateos masivos ni renombrados no pedidos.
10. **Comandos destructivos.** Nunca `git push --force`, `rm -rf`, migraciones que borren o reescriban
    datos existentes ni cambios de configuración de CI sin pedirlo explícitamente. Durante el piloto,
    las migraciones de Flyway que cambian el esquema sin perder datos (tablas o columnas nuevas, índices)
    no necesitan aprobación humana.
11. **Documentación de API.** No escribas tablas de endpoints a mano. La referencia se genera desde
    los controllers: `./scripts/api-docs.sh` actualiza `docs/api/openapi.json` y los tipos TS. Si
    cambias un endpoint, el build falla hasta que regeneres el snapshot.
12. **Comentarios.** Solo para explicar *por qué* algo no es evidente (invariantes, workarounds,
    restricciones externas). Prohibido comentar lo que el código ya dice, dejar código comentado o
    escribir Javadoc que repite la firma. Los `package-info.java` sí, una frase.
13. **Tests.** Toda la lógica de `domain` y `service` tiene tests unitarios JUnit 5,
    **deterministas**: semilla fija, sin reloj real, sin `Thread.sleep`, sin depender del orden.
    Cobertura mínima: 100 % de líneas y 90 % de ramas en esos paquetes; JaCoCo lo bloquea.
14. **Duplicación.** No copies fórmulas, parámetros de eventos ni lógica de tests. Extrae a
    `domain`, `config` o fixtures compartidos en `src/test/java/com/simulator/support/`. jscpd
    falla por encima del 5 %.

## Estilo

- Java: Spotless + google-java-format. Records para DTOs y valores. Sin Lombok.
- TypeScript: Prettier + ESLint, `strict: true`, prohibido `any`.
- Código, nombres y commits en inglés. Documentación y comentarios de diseño en español.
- Commits: Conventional Commits (`feat:`, `fix:`, `test:`, `docs:`, `chore:`).

## Definition of Done

- [ ] `./mvnw -q spotless:apply` ejecutado y los tests de la tarea en verde.
- [ ] CI de GitHub (`./scripts/verify.sh --ci`) en verde en el PR antes de fusionar.
- [ ] Tests unitarios deterministas para toda la lógica nueva; cobertura JaCoCo en verde.
- [ ] Si cambia la API: `./scripts/api-docs.sh` ejecutado y snapshot revisado.
- [ ] Sin duplicación nueva (jscpd).
- [ ] Sin `TODO` sin issue asociado.
- [ ] Sin secretos ni credenciales en el código.

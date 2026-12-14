# Stock Simulator

Simulador determinista de acciones sintéticas. Genera velas diarias (OHLCV) mediante un motor
Monte Carlo afectado por eventos (earnings, noticias, macro, corporativos).

- **Backend:** Java 25 + Spring Boot 4 (Spring MVC) + Maven.
- **Frontend:** Vite + TypeScript + HTML.
- **Reglas del proyecto:** [`AGENTS.md`](AGENTS.md).

## Arranque rápido

```bash
./scripts/verify.sh          # formatea, compila, testea y analiza
./scripts/verify.sh --ci     # CI: NO muta archivos; falla si algo no está formateado
./scripts/api-docs.sh        # regenera el OpenAPI y los tipos TS
./mvnw spring-boot:run       # backend en :8080
npm --prefix web run dev     # frontend en :5173
```

Documentación de la API: <http://localhost:8080/swagger-ui.html>.

## Interfaz web

Con el backend y el frontend arrancados, abre <http://localhost:5173>. Desde el formulario
«Nueva acción» se crean simulaciones con los mismos parámetros que la API; si no se toca nada se
generan **2520 sesiones (diez años bursátiles)** con una semilla aleatoria, nueva en cada
«Generar acción». El perfil y las sesiones están siempre a la vista; el resto de ajustes está en
el panel «Configuración avanzada».

- **Tickers repetidos:** no se sobrescriben. El segundo `ACME` se guarda como `ACME-001`, el
  siguiente como `ACME-002`, etc., y la respuesta devuelve el ticker final.
- **Caminos:** cada camino es un escenario Monte Carlo independiente que usa `seed + índice`.
  El gráfico muestra un escenario cada vez; si hay más de uno aparece el selector
  «Escenario».
- **Volumen:** tiene ruido persistente y sube con el gap nocturno y con el movimiento del día,
  así que los días con huecos o movimientos grandes negocian más.
- **Estadísticas:** el botón «Ver estadísticas», junto a «Aplicar estrategia», abre en otra
  pestaña `#/estadisticas/<id>` con los hechos estilizados de la acción, simulada o real:
  distribución, memoria, apalancamiento y gaps y volumen. Con varios caminos se elige uno o la
  media de todos, y la elección se guarda en la URL. Con menos de cinco años de sesiones aparece
  un aviso de muestra corta, y las métricas que no se pueden calcular salen como «—».
- **Regímenes de mercado:** cuando el modelo (Browniano o GJR-GARCH) usa los valores sin editar
  de un tipo de activo (índice global, índice sectorial, gran o pequeña capitalización), el
  precio alterna etapas ocultas (alcista tranquila, lateral y bajista volátil) que duran meses
  según el tipo. No se ven ni se configuran, y reparten la deriva y la volatilidad del perfil sin
  cambiar sus valores anuales. Con «Personalizado» (cualquier parámetro editado) no hay
  regímenes. Una petición a la API sin `model` usa los valores de gran capitalización y los
  lleva. Para esos perfiles, la misma semilla da velas (y métricas de estrategias) distintas a
  las de versiones anteriores; en «Ver estadísticas» las colas son algo más gruesas.

La esquina superior derecha permite cambiar entre tres diseños. La elección se guarda en
`localStorage`:

- **Terminal** — oscuro y denso, tres columnas: watchlist, gráfico y formulario.
- **Broker** — claro, con tarjetas, formulario lateral y listado en cuadrícula.
- **Studio** — editorial, portada grande y gráfico a todo el ancho.

El gráfico de velas se dibuja sobre `<canvas>` e incluye volumen, crosshair, tooltip y rangos
1M / 3M / 6M / 1A. Debajo incorpora un subgráfico con la **volatilidad realizada anualizada** de
las últimas 21 sesiones y una línea de referencia con la volatilidad del modelo.

## Estructura

```
src/main/java/com/simulator/
├── api/          # capa HTTP
│   ├── controllers/
│   ├── request/  # DTOs de entrada (*Dto)
│   ├── response/ # DTOs de salida (*Dto)
│   ├── mappers/
│   └── handlers/
├── service/      # casos de uso y orquestación
│   ├── exceptions/ # excepciones de negocio
│   └── properties/ # @ConfigurationProperties
├── domain/       # Java puro
│   ├── model/    # velas, caminos, configuración, resultados
│   ├── engine/   # GBM, calendario, intradía, motor
│   └── port/     # interfaces de salida
├── persistence/  # adaptadores de persistencia
└── config/       # configuración y wiring
web/              # frontend Vite + TypeScript
docs/             # arquitectura, convenciones, ADRs, OpenAPI generado
scripts/          # verify.sh y api-docs.sh
```

## Documentación

- [`docs/architecture.md`](docs/architecture.md)
- [`docs/conventions.md`](docs/conventions.md)
- [`docs/api/`](docs/api/) — contrato OpenAPI generado
- [`docs/adr/`](docs/adr/)

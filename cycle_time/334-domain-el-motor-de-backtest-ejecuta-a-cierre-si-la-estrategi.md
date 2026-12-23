# Tiempos de ciclo · #334 domain: el motor de backtest ejecuta a cierre si la estrategia lo declara

- Feature: #333
- Inicio: 2026-12-23T12:07:05.587Z
- Duración total (primera fase hasta la última verificación): 4 min 24 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 1 min 54 s | 43 % |
| GREEN · domain-engineer | 2 min 11 s | 50 % |
| VERIFY · orquestador (1 ejecución(es)) | 17 s | 7 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 2 s | 1 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 1 s | 1 % |
| Pensamiento | 17 s | 15 % |
| Escritura (el modelo genera código) | 18 s | 16 % |
| Redacción de comandos e informe | 32 s | 28 % |
| Lectura de código | 0 s | 0 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 31 s | 27 % |
| git y gh | 2 s | 2 % |
| Otros comandos | 5 s | 4 % |
| Relevo al orquestador (hasta cerrar la fase) | 6 s | 6 % |

- Llamadas a herramientas: 17 · ejecuciones de Maven: 3 (31 s) · tokens de salida: 12231

## Desglose de GREEN · domain-engineer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Pensamiento | 30 s | 23 % |
| Escritura (el modelo genera código) | 9 s | 7 % |
| Redacción de comandos e informe | 21 s | 16 % |
| Lectura de código | 0 s | 0 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 52 s | 39 % |
| git y gh | 4 s | 3 % |
| Otros comandos | 4 s | 3 % |
| Relevo al orquestador (hasta cerrar la fase) | 8 s | 6 % |

- Llamadas a herramientas: 25 · ejecuciones de Maven: 3 (52 s) · tokens de salida: 10140

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `./mvnw -q test -Dtest=BacktestEngineTest,BacktestGoldenTest,ArchitectureTest` | 17 s | verde |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

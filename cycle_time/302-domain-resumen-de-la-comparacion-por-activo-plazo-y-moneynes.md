# Tiempos de ciclo · #302 domain: resumen de la comparación por activo, plazo y moneyness con sesgo medio, MAE y exclusiones (ComparisonSummary)

- Feature: #278
- Inicio: 2026-12-16T11:55:44.016Z
- Duración total (primera fase hasta la última verificación): 4 min 11 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 1 min 50 s | 44 % |
| GREEN · domain-engineer | 2 min 03 s | 49 % |
| VERIFY · orquestador (1 ejecución(es)) | 15 s | 6 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 2 s | 1 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Pensamiento | 10 s | 9 % |
| Escritura (el modelo genera código) | 20 s | 18 % |
| Redacción de comandos e informe | 37 s | 34 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 23 s | 21 % |
| git y gh | 3 s | 3 % |
| Otros comandos | 8 s | 7 % |
| Relevo al orquestador (hasta cerrar la fase) | 8 s | 7 % |

- Llamadas a herramientas: 10 · ejecuciones de Maven: 3 (23 s) · tokens de salida: 12522

## Desglose de GREEN · domain-engineer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Pensamiento | 25 s | 20 % |
| Escritura (el modelo genera código) | 14 s | 12 % |
| Redacción de comandos e informe | 22 s | 17 % |
| Lectura de código | 0 s | 0 % |
| Escritura en disco | 1 s | 1 % |
| Maven (compilar y tests) | 42 s | 34 % |
| git y gh | 2 s | 1 % |
| Otros comandos | 8 s | 7 % |
| Relevo al orquestador (hasta cerrar la fase) | 9 s | 7 % |

- Llamadas a herramientas: 16 · ejecuciones de Maven: 3 (42 s) · tokens de salida: 9562

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `./mvnw -q test -Dtest='ErrorStatsTest,ComparisonSummaryTest'` | 15 s | verde |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

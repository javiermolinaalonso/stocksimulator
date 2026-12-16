# Tiempos de ciclo · #289 domain: curva de tipos vigente en una sesión con reserva del tipo configurado (RateCurveHistory)

- Feature: #278
- Inicio: 2026-12-16T10:43:47.549Z
- Duración total (primera fase hasta la última verificación): 10 min 29 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 5 min 15 s | 50 % |
| GREEN · domain-engineer | 4 min 56 s | 47 % |
| VERIFY · orquestador (1 ejecución(es)) | 14 s | 2 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 3 s | 0 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 4 s | 1 % |
| Pensamiento | 2 s | 1 % |
| Escritura (el modelo genera código) | 9 s | 3 % |
| Redacción de comandos e informe | 27 s | 8 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 2 min 01 s | 38 % |
| git y gh | 5 s | 2 % |
| Otros comandos | 1 min 19 s | 25 % |
| Relevo al orquestador (hasta cerrar la fase) | 1 min 09 s | 22 % |

- Llamadas a herramientas: 9 · ejecuciones de Maven: 2 (2 min 01 s) · tokens de salida: 6135

## Desglose de GREEN · domain-engineer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Pensamiento | 13 s | 4 % |
| Escritura (el modelo genera código) | 4 s | 1 % |
| Redacción de comandos e informe | 14 s | 5 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 2 min 37 s | 53 % |
| Otros comandos | 46 s | 16 % |
| Relevo al orquestador (hasta cerrar la fase) | 59 s | 20 % |

- Llamadas a herramientas: 8 · ejecuciones de Maven: 2 (2 min 37 s) · tokens de salida: 4782

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `./mvnw -q test -Dtest=RateCurveHistoryTest` | 14 s | verde |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

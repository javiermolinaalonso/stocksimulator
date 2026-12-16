# Tiempos de ciclo · #306 config: comando «calibration import|report» para cargar los datos descargados y regenerar el informe de calibración

- Feature: #278
- Inicio: 2026-12-16T12:19:46.268Z
- Duración total (primera fase hasta la última verificación): 5 min 29 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 2 min 48 s | 51 % |
| GREEN · api-engineer | 2 min 10 s | 39 % |
| VERIFY · orquestador (1 ejecución(es)) | 28 s | 8 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 4 s | 1 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Pensamiento | 43 s | 26 % |
| Escritura (el modelo genera código) | 26 s | 15 % |
| Redacción de comandos e informe | 54 s | 33 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 23 s | 14 % |
| git y gh | 3 s | 2 % |
| Otros comandos | 9 s | 5 % |
| Relevo al orquestador (hasta cerrar la fase) | 7 s | 4 % |

- Llamadas a herramientas: 18 · ejecuciones de Maven: 3 (23 s) · tokens de salida: 21547

## Desglose de GREEN · api-engineer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Pensamiento | 6 s | 4 % |
| Escritura (el modelo genera código) | 9 s | 7 % |
| Redacción de comandos e informe | 25 s | 19 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 1 min 10 s | 54 % |
| git y gh | 2 s | 1 % |
| Otros comandos | 7 s | 6 % |
| Relevo al orquestador (hasta cerrar la fase) | 9 s | 7 % |

- Llamadas a herramientas: 10 · ejecuciones de Maven: 3 (1 min 10 s) · tokens de salida: 6727

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `./mvnw -q test -Dtest='CalibrationCommandRunnerTest,CalibrationWiringTest,ArchitectureTest'` | 28 s | rojo (1) |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

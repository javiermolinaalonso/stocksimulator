# Tiempos de ciclo · #305 service: informe de calibración en Markdown, idéntico byte a byte con los mismos datos (CalibrationReportFormatter)

- Feature: #278
- Inicio: 2026-12-16T12:12:35.329Z
- Duración total (primera fase hasta la última verificación): 7 min 00 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 2 min 31 s | 36 % |
| GREEN · domain-engineer | 4 min 14 s | 61 % |
| VERIFY · orquestador (1 ejecución(es)) | 12 s | 3 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 2 s | 1 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Pensamiento | 37 s | 24 % |
| Escritura (el modelo genera código) | 19 s | 13 % |
| Redacción de comandos e informe | 44 s | 29 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 30 s | 20 % |
| git y gh | 3 s | 2 % |
| Otros comandos | 9 s | 6 % |
| Relevo al orquestador (hasta cerrar la fase) | 7 s | 5 % |

- Llamadas a herramientas: 12 · ejecuciones de Maven: 3 (30 s) · tokens de salida: 17117

## Desglose de GREEN · domain-engineer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Pensamiento | 44 s | 17 % |
| Escritura (el modelo genera código) | 24 s | 10 % |
| Redacción de comandos e informe | 37 s | 15 % |
| Lectura de código | 0 s | 0 % |
| Escritura en disco | 1 s | 1 % |
| Maven (compilar y tests) | 2 min 06 s | 50 % |
| git y gh | 3 s | 1 % |
| Otros comandos | 8 s | 3 % |
| Relevo al orquestador (hasta cerrar la fase) | 8 s | 3 % |

- Llamadas a herramientas: 28 · ejecuciones de Maven: 6 (2 min 06 s) · tokens de salida: 15798

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `./mvnw -q test -Dtest=CalibrationReportFormatterTest` | 12 s | verde |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

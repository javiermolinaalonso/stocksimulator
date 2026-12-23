# Tiempos de ciclo · #307 config: aplicar en application.yml los parámetros de superficie calibrados y comprobar las invariantes de la cadena

- Feature: #278
- Inicio: 2026-12-21T18:03:22.983Z
- Duración total (primera fase hasta la última verificación): 8 min 52 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 2 min 35 s | 29 % |
| RED (vuelta 2) · test-designer | 3 min 05 s | 35 % |
| GREEN · api-engineer | 1 min 50 s | 21 % |
| VERIFY · orquestador (1 ejecución(es)) | 1 min 17 s | 14 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 5 s | 1 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 3 s | 2 % |
| Pensamiento | 11 s | 7 % |
| Escritura (el modelo genera código) | 9 s | 6 % |
| Redacción de comandos e informe | 29 s | 19 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 1 min 16 s | 49 % |
| git y gh | 4 s | 3 % |
| Otros comandos | 8 s | 5 % |
| Relevo al orquestador (hasta cerrar la fase) | 16 s | 10 % |

- Llamadas a herramientas: 12 · ejecuciones de Maven: 3 (1 min 16 s) · tokens de salida: 8142

## Desglose de RED (vuelta 2) · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 3 s | 1 % |
| Pensamiento | 1 s | 1 % |
| Escritura (el modelo genera código) | 3 s | 2 % |
| Redacción de comandos e informe | 10 s | 5 % |
| Escritura en disco | 2 s | 1 % |
| Maven (compilar y tests) | 2 min 36 s | 84 % |
| Otros comandos | 2 s | 1 % |
| Relevo al orquestador (hasta cerrar la fase) | 8 s | 4 % |

- Llamadas a herramientas: 7 · ejecuciones de Maven: 3 (2 min 36 s) · tokens de salida: 2161

## Desglose de GREEN · api-engineer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Escritura (el modelo genera código) | 2 s | 2 % |
| Redacción de comandos e informe | 8 s | 8 % |
| Lectura de código | 0 s | 0 % |
| Escritura en disco | 1 s | 1 % |
| Maven (compilar y tests) | 1 min 07 s | 61 % |
| git y gh | 2 s | 2 % |
| Otros comandos | 4 s | 3 % |
| Relevo al orquestador (hasta cerrar la fase) | 25 s | 23 % |

- Llamadas a herramientas: 7 · ejecuciones de Maven: 1 (1 min 07 s) · tokens de salida: 1478

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `./mvnw -q test -Dtest=OptionWiringTest,CalibratedSurfaceTest,ArchitectureTest` | 1 min 17 s | verde |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

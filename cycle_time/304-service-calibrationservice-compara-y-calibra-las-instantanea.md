# Tiempos de ciclo · #304 service: CalibrationService compara y calibra las instantáneas guardadas y mide el efecto de la curva de tipos (CalibrationProperties)

- Feature: #278
- Inicio: 2026-12-16T12:05:49.244Z
- Duración total (primera fase hasta la última verificación): 6 min 36 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 3 min 30 s | 53 % |
| GREEN · domain-engineer | 2 min 47 s | 42 % |
| VERIFY · orquestador (1 ejecución(es)) | 16 s | 4 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 3 s | 1 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Pensamiento | 51 s | 24 % |
| Escritura (el modelo genera código) | 37 s | 17 % |
| Redacción de comandos e informe | 46 s | 22 % |
| Escritura en disco | 1 s | 1 % |
| Maven (compilar y tests) | 54 s | 26 % |
| git y gh | 3 s | 1 % |
| Otros comandos | 10 s | 5 % |
| Relevo al orquestador (hasta cerrar la fase) | 7 s | 3 % |

- Llamadas a herramientas: 22 · ejecuciones de Maven: 4 (54 s) · tokens de salida: 21230

## Desglose de GREEN · domain-engineer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Pensamiento | 44 s | 26 % |
| Escritura (el modelo genera código) | 14 s | 8 % |
| Redacción de comandos e informe | 44 s | 26 % |
| Lectura de código | 0 s | 0 % |
| Escritura en disco | 1 s | 0 % |
| Maven (compilar y tests) | 43 s | 26 % |
| git y gh | 3 s | 2 % |
| Otros comandos | 8 s | 5 % |
| Relevo al orquestador (hasta cerrar la fase) | 9 s | 5 % |

- Llamadas a herramientas: 20 · ejecuciones de Maven: 4 (43 s) · tokens de salida: 15963

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `./mvnw -q test -Dtest='CalibrationServiceTest,CalibrationPropertiesTest'` | 16 s | verde |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

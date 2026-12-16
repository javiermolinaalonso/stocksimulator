# Tiempos de ciclo · #303 domain: calibración determinista en rejilla de prima, κ y skew con q de mercado por instantánea y conjuntos de ajuste y validación (SurfaceCalibration)

- Feature: #278
- Inicio: 2026-12-16T12:00:06.266Z
- Duración total (primera fase hasta la última verificación): 5 min 32 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 2 min 47 s | 50 % |
| GREEN · domain-engineer | 2 min 27 s | 44 % |
| VERIFY · orquestador (1 ejecución(es)) | 15 s | 5 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 3 s | 1 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Pensamiento | 41 s | 25 % |
| Escritura (el modelo genera código) | 26 s | 16 % |
| Redacción de comandos e informe | 28 s | 17 % |
| Escritura en disco | 1 s | 0 % |
| Maven (compilar y tests) | 48 s | 29 % |
| git y gh | 4 s | 2 % |
| Otros comandos | 9 s | 5 % |
| Relevo al orquestador (hasta cerrar la fase) | 8 s | 5 % |

- Llamadas a herramientas: 16 · ejecuciones de Maven: 3 (48 s) · tokens de salida: 15588

## Desglose de GREEN · domain-engineer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Pensamiento | 41 s | 28 % |
| Escritura (el modelo genera código) | 12 s | 8 % |
| Redacción de comandos e informe | 30 s | 21 % |
| Escritura en disco | 1 s | 0 % |
| Maven (compilar y tests) | 43 s | 29 % |
| git y gh | 2 s | 2 % |
| Otros comandos | 8 s | 5 % |
| Relevo al orquestador (hasta cerrar la fase) | 9 s | 6 % |

- Llamadas a herramientas: 15 · ejecuciones de Maven: 3 (43 s) · tokens de salida: 13621

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `./mvnw -q test -Dtest='CalibrationGridTest,SurfaceCalibrationTest'` | 15 s | verde |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

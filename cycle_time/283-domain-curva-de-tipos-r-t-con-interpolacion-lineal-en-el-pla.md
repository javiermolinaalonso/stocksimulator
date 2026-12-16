# Tiempos de ciclo · #283 domain: curva de tipos r(T) con interpolación lineal en el plazo y tramos planos (RateCurve)

- Feature: #278
- Inicio: 2026-12-16T10:31:31.748Z
- Duración total (primera fase hasta la última verificación): 8 min 58 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 4 min 26 s | 49 % |
| GREEN · domain-engineer | 4 min 07 s | 46 % |
| VERIFY · orquestador (1 ejecución(es)) | 20 s | 4 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 5 s | 1 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 3 s | 1 % |
| Pensamiento | 5 s | 2 % |
| Escritura (el modelo genera código) | 10 s | 4 % |
| Redacción de comandos e informe | 26 s | 10 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 2 min 06 s | 47 % |
| Otros comandos | 59 s | 22 % |
| Relevo al orquestador (hasta cerrar la fase) | 37 s | 14 % |

- Llamadas a herramientas: 9 · ejecuciones de Maven: 3 (2 min 06 s) · tokens de salida: 6784

## Desglose de GREEN · domain-engineer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Pensamiento | 39 s | 16 % |
| Escritura (el modelo genera código) | 5 s | 2 % |
| Redacción de comandos e informe | 17 s | 7 % |
| Lectura de código | 0 s | 0 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 1 min 49 s | 44 % |
| Otros comandos | 32 s | 13 % |
| Relevo al orquestador (hasta cerrar la fase) | 42 s | 17 % |

- Llamadas a herramientas: 9 · ejecuciones de Maven: 2 (1 min 49 s) · tokens de salida: 8288

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `./mvnw -q test -Dtest=RateCurveTest` | 20 s | verde |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

# Tiempos de ciclo · #285 domain: tramos de plazo y de moneyness del informe de calibración (TenorBucket, MoneynessBucket)

- Feature: #278
- Inicio: 2026-12-16T10:31:39.528Z
- Duración total (primera fase hasta la última verificación): 10 min 06 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 4 min 30 s | 45 % |
| GREEN · domain-engineer | 5 min 05 s | 50 % |
| VERIFY · orquestador (1 ejecución(es)) | 12 s | 2 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 19 s | 3 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 3 s | 1 % |
| Pensamiento | 2 s | 1 % |
| Escritura (el modelo genera código) | 8 s | 3 % |
| Redacción de comandos e informe | 25 s | 9 % |
| Escritura en disco | 1 s | 0 % |
| Maven (compilar y tests) | 2 min 07 s | 47 % |
| Otros comandos | 50 s | 19 % |
| Relevo al orquestador (hasta cerrar la fase) | 54 s | 20 % |

- Llamadas a herramientas: 10 · ejecuciones de Maven: 3 (2 min 07 s) · tokens de salida: 5623

## Desglose de GREEN · domain-engineer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 1 % |
| Pensamiento | 13 s | 4 % |
| Escritura (el modelo genera código) | 8 s | 3 % |
| Redacción de comandos e informe | 26 s | 9 % |
| Lectura de código | 0 s | 0 % |
| Escritura en disco | 1 s | 0 % |
| Maven (compilar y tests) | 2 min 54 s | 57 % |
| Otros comandos | 20 s | 7 % |
| Relevo al orquestador (hasta cerrar la fase) | 1 min 00 s | 20 % |

- Llamadas a herramientas: 16 · ejecuciones de Maven: 4 (2 min 54 s) · tokens de salida: 7219

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `./mvnw -q test -Dtest='TenorBucketTest,MoneynessBucketTest'` | 12 s | verde |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

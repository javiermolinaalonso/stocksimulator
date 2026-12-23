# Tiempos de ciclo · #328 web: cliente de la predicción, tabla de parámetros y mensajes de error (forecast/report.ts)

- Feature: #312
- Inicio: 2026-12-23T09:53:06.119Z
- Duración total (primera fase hasta la última verificación): 2 min 59 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 1 min 18 s | 44 % |
| GREEN · ui-designer | 1 min 14 s | 41 % |
| VERIFY · orquestador (1 ejecución(es)) | 24 s | 13 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 3 s | 2 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 2 % |
| Pensamiento | 14 s | 18 % |
| Escritura (el modelo genera código) | 17 s | 22 % |
| Redacción de comandos e informe | 18 s | 23 % |
| Escritura en disco | 0 s | 0 % |
| Web (npm) | 15 s | 19 % |
| git y gh | 3 s | 3 % |
| Otros comandos | 4 s | 5 % |
| Relevo al orquestador (hasta cerrar la fase) | 6 s | 8 % |

- Llamadas a herramientas: 12 · ejecuciones de Maven: 0 (0 s) · tokens de salida: 8811

## Desglose de GREEN · ui-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 2 % |
| Pensamiento | 6 s | 8 % |
| Escritura (el modelo genera código) | 9 s | 12 % |
| Redacción de comandos e informe | 18 s | 25 % |
| Lectura de código | 0 s | 0 % |
| Escritura en disco | 0 s | 0 % |
| Web (npm) | 23 s | 31 % |
| git y gh | 3 s | 4 % |
| Otros comandos | 4 s | 6 % |
| Relevo al orquestador (hasta cerrar la fase) | 8 s | 11 % |

- Llamadas a herramientas: 13 · ejecuciones de Maven: 0 (0 s) · tokens de salida: 5839

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `npm --prefix web run typecheck && npm --prefix web run lint && npm --prefix web run format:check && npm --pref` | 24 s | verde |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

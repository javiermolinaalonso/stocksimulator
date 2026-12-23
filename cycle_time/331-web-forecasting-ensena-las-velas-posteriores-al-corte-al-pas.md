# Tiempos de ciclo · #331 web: Forecasting enseña las velas posteriores al corte al pasar a un modelo sin historia suficiente

- Feature: #312
- Inicio: 2026-12-23T10:07:46.348Z
- Duración total (primera fase hasta la última verificación): 2 min 37 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 52 s | 33 % |
| GREEN · ui-designer | 1 min 06 s | 42 % |
| VERIFY · orquestador (1 ejecución(es)) | 36 s | 23 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 2 s | 1 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 1 s | 3 % |
| Pensamiento | 5 s | 10 % |
| Escritura (el modelo genera código) | 3 s | 6 % |
| Redacción de comandos e informe | 15 s | 29 % |
| Lectura de código | 0 s | 0 % |
| Escritura en disco | 0 s | 0 % |
| Web (npm) | 9 s | 16 % |
| Otros comandos | 11 s | 21 % |
| Relevo al orquestador (hasta cerrar la fase) | 7 s | 14 % |

- Llamadas a herramientas: 12 · ejecuciones de Maven: 0 (0 s) · tokens de salida: 3367

## Desglose de GREEN · ui-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 1 s | 2 % |
| Pensamiento | 3 s | 5 % |
| Redacción de comandos e informe | 11 s | 17 % |
| Lectura de código | 0 s | 0 % |
| Web (npm) | 37 s | 55 % |
| Otros comandos | 8 s | 11 % |
| Relevo al orquestador (hasta cerrar la fase) | 7 s | 10 % |

- Llamadas a herramientas: 8 · ejecuciones de Maven: 0 (0 s) · tokens de salida: 2230

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `npm --prefix web run typecheck && npm --prefix web run lint && npm --prefix web run format:check && npm --pref` | 36 s | verde |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

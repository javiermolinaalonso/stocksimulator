# Tiempos de ciclo · #295 service: RateCurveService da la curva vigente por sesión (reserva: tipo configurado) e importa cierres de IRX y FVX

- Feature: #278
- Inicio: 2026-12-16T10:57:19.412Z
- Duración total (primera fase hasta la última verificación): 3 min 17 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 1 min 29 s | 45 % |
| GREEN · domain-engineer | 1 min 30 s | 46 % |
| VERIFY · orquestador (1 ejecución(es)) | 15 s | 7 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 3 s | 1 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 3 % |
| Pensamiento | 2 s | 2 % |
| Escritura (el modelo genera código) | 10 s | 12 % |
| Redacción de comandos e informe | 24 s | 27 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 32 s | 36 % |
| git y gh | 4 s | 4 % |
| Otros comandos | 8 s | 9 % |
| Relevo al orquestador (hasta cerrar la fase) | 7 s | 8 % |

- Llamadas a herramientas: 10 · ejecuciones de Maven: 3 (32 s) · tokens de salida: 6669

## Desglose de GREEN · domain-engineer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 2 % |
| Pensamiento | 10 s | 11 % |
| Escritura (el modelo genera código) | 3 s | 3 % |
| Redacción de comandos e informe | 15 s | 16 % |
| Lectura de código | 0 s | 0 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 40 s | 45 % |
| git y gh | 3 s | 3 % |
| Otros comandos | 9 s | 10 % |
| Relevo al orquestador (hasta cerrar la fase) | 9 s | 10 % |

- Llamadas a herramientas: 11 · ejecuciones de Maven: 2 (40 s) · tokens de salida: 3861

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `./mvnw -q test -Dtest=RateCurveServiceTest` | 15 s | verde |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

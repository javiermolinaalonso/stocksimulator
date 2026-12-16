# Tiempos de ciclo · #296 domain: filtro de contratos de mercado con motivo de exclusión (ContractScreen, ExclusionReason)

- Feature: #278
- Inicio: 2026-12-16T11:22:15.656Z
- Duración total (primera fase hasta la última verificación): 3 min 35 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 1 min 43 s | 48 % |
| GREEN · domain-engineer | 1 min 33 s | 43 % |
| VERIFY · orquestador (1 ejecución(es)) | 16 s | 7 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 4 s | 2 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 2 % |
| Pensamiento | 8 s | 8 % |
| Escritura (el modelo genera código) | 11 s | 11 % |
| Redacción de comandos e informe | 32 s | 31 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 31 s | 30 % |
| git y gh | 3 s | 3 % |
| Otros comandos | 8 s | 8 % |
| Relevo al orquestador (hasta cerrar la fase) | 7 s | 7 % |

- Llamadas a herramientas: 11 · ejecuciones de Maven: 3 (31 s) · tokens de salida: 9218

## Desglose de GREEN · domain-engineer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 2 % |
| Pensamiento | 8 s | 9 % |
| Escritura (el modelo genera código) | 6 s | 7 % |
| Redacción de comandos e informe | 17 s | 18 % |
| Lectura de código | 0 s | 0 % |
| Escritura en disco | 0 s | 0 % |
| Maven (compilar y tests) | 41 s | 44 % |
| git y gh | 2 s | 3 % |
| Otros comandos | 8 s | 8 % |
| Relevo al orquestador (hasta cerrar la fase) | 9 s | 9 % |

- Llamadas a herramientas: 12 · ejecuciones de Maven: 2 (41 s) · tokens de salida: 4751

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `./mvnw -q test -Dtest='ContractScreenTest,ExclusionReasonTest'` | 16 s | verde |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

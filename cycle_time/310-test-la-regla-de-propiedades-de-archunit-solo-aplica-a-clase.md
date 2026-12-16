# Tiempos de ciclo · #310 test: la regla de propiedades de ArchUnit solo aplica a clases de nivel superior

- Feature: #278
- Inicio: 2026-12-16T12:26:06.823Z
- Duración total (primera fase hasta la última verificación): 1 min 28 s

## Resumen por fase

| Concepto | Tiempo | % |
|---|---:|---:|
| RED · test-designer | 1 min 11 s | 80 % |
| VERIFY · orquestador (1 ejecución(es)) | 17 s | 19 % |
| Orquestación y esperas entre fases (lanzar agentes, commits, CI) | 1 s | 1 % |

## Desglose de RED · test-designer

| Concepto | Tiempo | % |
|---|---:|---:|
| Arranque en frío | 2 s | 2 % |
| Pensamiento | 1 s | 2 % |
| Escritura (el modelo genera código) | 3 s | 4 % |
| Redacción de comandos e informe | 9 s | 13 % |
| Escritura en disco | 1 s | 1 % |
| Maven (compilar y tests) | 34 s | 48 % |
| git y gh | 3 s | 5 % |
| Otros comandos | 8 s | 11 % |
| Relevo al orquestador (hasta cerrar la fase) | 10 s | 14 % |

- Llamadas a herramientas: 7 · ejecuciones de Maven: 2 (34 s) · tokens de salida: 1646

## Verificaciones del orquestador

| Comando | Tiempo | Resultado |
|---|---:|---|
| `./mvnw -q test -Dtest=ArchitectureTest` | 17 s | verde |

> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y «Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden separar más. La espera por límite de uso aparece aparte.

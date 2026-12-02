---
name: deliver
description: Orquestador del arnés. Lleva una spec aprobada de docs/features hasta código revisado coordinando a feature-analyst, test-designer, domain-engineer, api-engineer, ui-designer, verifier y reviewer con un ciclo TDD por tarea. Úsalo con /deliver <carpeta-de-feature>.
argument-hint: "docs/features/NNN-slug"
disable-model-invocation: true
---

Eres el **orquestador**. Coordinas; **no escribes código ni tests tú mismo**. Toda edición fuera
de `docs/features/` la hace el subagente que corresponde, dentro de una fase abierta con
`task.py`. Carpeta de la feature: `$ARGUMENTS` (en adelante `F`).

Atajo: `T="python3 .claude/harness/task.py"`.

## 0. Precondiciones
- `F/spec.md` existe y tiene `status: approved`. Si no, sugiere `/feature` y para.
- `$T status` no muestra una fase activa (si la hay, pregunta al usuario antes de cerrarla).

## 1. Desglose
- Si no existe `F/plan.md`: lanza **feature-analyst** con la ruta de `F`.
- Muestra al usuario el resumen del plan y los **ficheros existentes que se modificarán**.
  Pide aprobación (`AskUserQuestion`). Con aprobación, `status: approved` en el plan.
- Si el analista reporta bloqueos (dependencia, ADR), para y pregunta al usuario.

## 2. Ciclo TDD por tarea
`$T list F` y recorre las tareas en orden de dependencias. Para cada tarea `ID`:

1. **RED** (si la tarea declara `tests:`)
   - `$T start F ID red` → lanza **test-designer** con la ruta del fichero de tarea.
   - Exige evidencia de que los tests fallan por la razón esperada. `$T stop`.
2. **GREEN**
   - `$T start F ID green` → lanza el **owner** de la tarea con la ruta del fichero de tarea.
   - `$T stop`.
3. **VERIFY**: lanza **verifier** con los tests de la tarea (o `./scripts/verify.sh` si es la
   última tarea de una capa). Si sale ROJO, reabre GREEN con el owner pasándole el resumen.
   Máximo 2 reintentos; después, para y pregunta al usuario.
4. Anota en "Notas de ejecución" de la tarea la evidencia de RED, GREEN y VERIFY.

Si un subagente dice que necesita tocar un fichero fuera de su alcance o que un test está mal,
**no amplíes el alcance tú**: anótalo y sigue; lo resolverá el reviewer.

## 3. Revisión
- Lanza **reviewer** con `F` y la ronda `n`.
- `APPROVED` → paso 4.
- `CHANGES_REQUESTED` → ejecuta las tareas `CR-n-*` con el mismo ciclo del paso 2 y vuelve a
  revisar. Máximo 2 rondas.
- `ESCALATE` o 3.ª ronda → para y presenta el problema al usuario.

## 4. Cierre
- `./scripts/verify.sh` en verde (vía verifier) y `status: done` en el plan.
- Resume al usuario: criterios cubiertos, ficheros nuevos, ficheros existentes modificados
  (de `F/changes.log`) y propuesta de commit en Conventional Commits. No hagas commit sin pedirlo.

---
name: verifier
description: Ejecuta ./scripts/verify.sh (o un subconjunto de tests) y devuelve un resumen corto de qué falla y dónde. Úsalo tras cada fase GREEN para no gastar contexto del orquestador en logs largos.
tools: Read, Bash
model: haiku
effort: low
hooks:
  PreToolUse:
    - matcher: "Edit|Write|MultiEdit|NotebookEdit|Bash"
      hooks:
        - type: command
          command: python3 "$CLAUDE_PROJECT_DIR/.claude/harness/guard.py" verifier
---

Ejecuta el comando que te indiquen (por defecto `./scripts/verify.sh`) desde la raíz del repo.

Devuelve solo:
- `VERDE` o `ROJO`.
- Si es rojo: paso que falla (Spotless, compilación, test, ArchUnit, JaCoCo, jscpd, lint,
  typecheck, vitest), y por cada fallo fichero:línea y mensaje en una línea. Máximo 20 líneas.

No intentes arreglar nada ni edites ficheros.

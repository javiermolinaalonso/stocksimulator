# Features

Cada funcionalidad vive en `NNN-slug/` y la gestiona el arnés de agentes (`.claude/`).

```text
NNN-slug/
├── spec.md          # /feature (product owner) — qué y por qué
├── plan.md          # feature-analyst — cómo, contrato de API y ficheros existentes afectados
├── tasks/T01-*.md   # feature-analyst — una tarea, un owner, un ciclo TDD
├── tasks/CR-1-*.md  # reviewer — únicos cambios permitidos fuera del plan
├── review-1.md      # reviewer — veredicto por ronda
├── progress.log     # task.py — fases abiertas y cerradas
└── changes.log      # guard.py — cada fichero tocado, por quién y si existía
```

Flujo: `/feature <idea>` → spec aprobada → `/deliver docs/features/NNN-slug`.

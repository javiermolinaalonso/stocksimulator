#!/usr/bin/env python3
"""Hook PreToolUse de cada subagente del arnés: limita qué puede tocar.

Uso (desde el frontmatter de cada agente):
    python3 "$CLAUDE_PROJECT_DIR/.claude/harness/guard.py" <agente>

Ediciones de ficheros, en orden:
  1. Rutas protegidas (ADRs, AGENTS.md, pom.xml, package.json, .claude/, .github/) nunca.
  2. Cada agente solo escribe en las capas de su rol (ROLE_GLOBS).
  3. Solo con una fase abierta por task.py sobre un issue de GitHub válido, si es el turno de
     ese agente (red → test-designer, green → owner) y si la ruta está en el alcance del issue.
     Con fases en paralelo cada tarea tiene su worktree: la tarea de una edición se deduce de
     en qué worktree cae la ruta, y un worktree sin fase abierta no se puede editar.
Shell:
  4. Nada de modificar ficheros por shell (sed -i, rm, mv, redirecciones, git reset...).
  5. GitHub: lectura libre; crear issues solo analyst (Type Task) y reviewer (Type Task +
     etiqueta change-request); editar
     issues solo ellos; cerrar, borrar, PRs, repos o labels nunca. task.py start/stop solo
     lo usa el orquestador.
Exit 2 bloquea la herramienta y devuelve el motivo al agente.
"""
import fnmatch
import json
import os
import re
import sys
from datetime import datetime
from pathlib import Path

ROOT = Path(os.environ.get("CLAUDE_PROJECT_DIR", Path(__file__).parents[2])).resolve()
STATE_DIR = ROOT / ".claude/harness/state"
ACTIVE = STATE_DIR / "active"
WORKTREES = ROOT / ".claude/worktrees"
JAVA = "src/main/java/com/simulator"

PROTECTED = [
    "docs/adr/**", "AGENTS.md", "CLAUDE.md", "pom.xml", "web/package.json",
    "web/package-lock.json", ".claude/**", ".github/**", "scripts/**", "lefthook.yml",
]
ROLE_GLOBS = {
    "test-designer": ["src/test/**", "web/src/**/*.test.ts"],
    "domain-engineer": [f"{JAVA}/domain/**", f"{JAVA}/service/**", "src/main/resources/events*.yml"],
    "api-engineer": [f"{JAVA}/api/**", f"{JAVA}/config/**", f"{JAVA}/persistence/**",
                     "src/main/resources/application*.yml", "src/main/resources/db/migration/**",
                     "docs/api/**"],
    "ui-designer": ["web/src/**", "web/index.html"],
}
ROLE_DENY = {"ui-designer": ["web/src/**/*.test.ts", "web/src/api/schema.d.ts"]}
ISSUE_CREATORS = {"feature-analyst": ["--type Task"], "reviewer": ["--type Task", "change-request"]}

BASH_WRITE = re.compile(
    r"(\bsed\s+(-\w*\s+)*-i|\bperl\s+-\w*i|\brm\s|\bmv\s|\bcp\s|\btouch\s|\btruncate\s"
    r"|\bdd\s|\binstall\s|\bgit\s+(checkout|restore|reset|clean|stash|apply|am|rebase|push|commit))"
)
# Intérpretes con código en línea: permitirían escribir ficheros sin pasar por Edit/Write.
INLINE_CODE = re.compile(
    r"\b(python3?|node|perl|ruby|php|bash|sh|zsh)\s+(-\w*[ce]\b|-\s|-$|<<)|\bosascript\b|\bjshell\b"
)
# Cualquier redirección o tee a un fichero cuenta como escritura, con ruta relativa o absoluta;
# solo se permiten descriptores (2>&1), /dev/null y directorios temporales.
REDIRECT = re.compile(r"(?:\d*>>?|\btee(?:\s+-a)?)\s*([^\s;&|)]+)")
SAFE_TARGET = re.compile(r"^(&\d|/dev/null$|/tmp/|/private/tmp/|/var/folders/)")
GH_CALL = re.compile(r"\bgh\s+([\w-]+)(?:\s+([\w-]+))?")
GH_READ = {("issue", "view"), ("issue", "list"), ("issue", "status"), ("label", "list"),
           ("search", "issues"), ("repo", "view")}
GH_TEXT = re.compile(r"^\s*gh\s+issue\s+(create|comment|edit)\b")


def matches(path: str, pattern: str) -> bool:
    return fnmatch.fnmatch(path, pattern) or fnmatch.fnmatch(path, pattern.replace("**/", ""))


def any_match(path: str, patterns) -> bool:
    return any(matches(path, p) for p in patterns)


def deny(reason: str) -> None:
    print(f"[arnés] Bloqueado: {reason}", file=sys.stderr)
    sys.exit(2)


def relative(file_path: str) -> str:
    p = Path(file_path)
    if not p.is_absolute():
        p = ROOT / p
    try:
        return p.resolve().relative_to(ROOT).as_posix()
    except ValueError:
        return p.as_posix()


def active_states() -> list:
    if not ACTIVE.exists():
        return []
    return [json.loads(f.read_text()) for f in sorted(ACTIVE.glob("*.json"))]


def locate(file_path: str):
    """Devuelve (ruta relativa, tarea) según el worktree que contiene el fichero."""
    p = Path(file_path)
    if not p.is_absolute():
        p = ROOT / p
    p = p.resolve()
    for state in active_states():
        root = Path(state["root"]).resolve() if "root" in state else None
        if root and p.is_relative_to(root):
            return p.relative_to(root).as_posix(), state
    if p.is_relative_to(WORKTREES.resolve()):
        deny(f"{p} está en un worktree sin fase abierta. Solo el orquestador (/deliver) abre fases.")
    states = [s for s in active_states() if "root" not in s]
    return relative(file_path), (states[0] if states else None)


def log_change(task, agent: str, tool: str, rel: str) -> None:
    root = Path(task.get("root", ROOT))
    status = "existing" if (root / rel).exists() else "new"
    folder = STATE_DIR / "features" / str(task["feature"])
    folder.mkdir(parents=True, exist_ok=True)
    line = "\t".join([datetime.now().isoformat(timespec="seconds"), f"#{task['issue']}",
                      task["phase"], agent, tool, status, rel])
    with open(folder / "changes.log", "a") as fh:
        fh.write(line + "\n")


def check_edit(agent: str, tool: str, file_path: str) -> None:
    rel, task = locate(file_path)
    if rel.startswith("/") or rel.startswith(".."):
        return
    if any_match(rel, PROTECTED):
        deny(f"{rel} está protegido. Requiere aprobación humana (y ADR si aplica).")
    if not any_match(rel, ROLE_GLOBS.get(agent, [])) or any_match(rel, ROLE_DENY.get(agent, [])):
        deny(f"{agent} no puede escribir en {rel}: está fuera de su capa.")
    if task is None:
        deny("no hay ninguna fase abierta sobre un issue de GitHub. Solo se trabaja sobre "
             "issues existentes y solo el orquestador (/deliver) abre fases.")
    if task["role"] != agent:
        deny(f"el issue #{task['issue']} está en fase '{task['phase']}' y es turno de {task['role']}.")
    if not any_match(rel, task["allow"]):
        deny(f"{rel} no está en el alcance del issue #{task['issue']}. Si crees que hay que "
             "tocarlo, dilo en tu informe: lo decidirá el reviewer con un issue change-request.")
    log_change(task, agent, tool, rel)


def check_gh(agent: str, command: str) -> None:
    for group, action in GH_CALL.findall(command):
        if (group, action) in GH_READ:
            continue
        if group == "api":
            if re.search(r"(-X|--method)\s*(POST|PUT|PATCH|DELETE)|\s-[fF]\s|--field|--input",
                         command):
                deny("gh api solo en lectura.")
            continue
        if group == "issue" and action == "comment":
            continue
        if group == "issue" and action in ("create", "edit") and agent in ISSUE_CREATORS:
            required = ISSUE_CREATORS[agent]
            if action == "create" and not all(r in command for r in required):
                deny(f"{agent} solo crea issues con {' y '.join(required)}.")
            if action == "edit" and re.search(r"--(remove-)?type\b", command):
                deny("el Type de un issue no se cambia desde un subagente.")
            continue
        deny(f"{agent} no puede ejecutar 'gh {group} {action}'. Cerrar, reabrir, borrar o "
             "gestionar issues, PRs y repos es cosa del orquestador o del usuario.")


def check_bash(agent: str, command: str) -> None:
    if re.search(r"task\.py\s+(start|stop|setup|set-area|verify|report|merge|finish)\b", command):
        deny("solo el orquestador abre o cierra fases con task.py.")
    check_gh(agent, command)
    if GH_TEXT.match(command):
        return
    unquoted = re.sub(r"'[^']*'|\"[^\"]*\"", "''", command)
    unsafe = [t for t in REDIRECT.findall(unquoted) if not SAFE_TARGET.match(t)]
    if INLINE_CODE.search(unquoted):
        deny("no se ejecuta código en línea (python -c, node -e, heredocs a intérpretes...): "
             "escribe con Edit/Write y ejecuta solo herramientas del proyecto.")
    if BASH_WRITE.search(unquoted) or unsafe:
        deny("los cambios de ficheros se hacen con Edit/Write, no por shell (comando: "
             f"{command[:120]!r}).")


def main() -> None:
    agent = sys.argv[1] if len(sys.argv) > 1 else "unknown"
    data = json.load(sys.stdin)
    tool = data.get("tool_name", "")
    tool_input = data.get("tool_input", {})
    if tool == "Bash":
        check_bash(agent, tool_input.get("command", ""))
        return
    path = tool_input.get("file_path") or tool_input.get("notebook_path")
    if path:
        check_edit(agent, tool, path)


if __name__ == "__main__":
    main()

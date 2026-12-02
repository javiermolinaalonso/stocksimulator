#!/usr/bin/env python3
"""Hook PreToolUse del arnés: limita qué puede tocar cada agente.

Uso (desde el frontmatter de cada agente):
    python3 "$CLAUDE_PROJECT_DIR/.claude/harness/guard.py" <agente>

Reglas, en orden:
  1. Rutas protegidas (ADRs, AGENTS.md, pom.xml, package.json, .claude/) nunca se editan.
  2. Cada agente solo escribe en las capas de su rol (ROLE_GLOBS).
  3. Fuera de docs/features/, solo se edita con una tarea activa, si es el turno de ese
     agente (fase red → test-designer, green/fix → owner) y si la ruta está en el alcance
     de la tarea. Así se evitan reescrituras de código ajeno a la petición.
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
STATE = ROOT / ".claude/harness/state/active-task.json"
JAVA = "src/main/java/com/simulator"

PROTECTED = [
    "docs/adr/**", "AGENTS.md", "CLAUDE.md", "pom.xml", "web/package.json",
    "web/package-lock.json", ".claude/**", ".github/**", "scripts/**", "lefthook.yml",
]
FEATURE_DOCS = "docs/features/**"
ROLE_GLOBS = {
    "feature-analyst": [FEATURE_DOCS],
    "reviewer": [FEATURE_DOCS],
    "verifier": [],
    "test-designer": ["src/test/**", "web/src/**/*.test.ts", FEATURE_DOCS],
    "domain-engineer": [f"{JAVA}/domain/**", f"{JAVA}/service/**",
                        "src/main/resources/events*.yml", FEATURE_DOCS],
    "api-engineer": [f"{JAVA}/api/**", f"{JAVA}/config/**", f"{JAVA}/persistence/**",
                     "src/main/resources/application*.yml", "docs/api/**", FEATURE_DOCS],
    "ui-designer": ["web/src/**", "web/index.html", FEATURE_DOCS],
}
ROLE_DENY = {"ui-designer": ["web/src/**/*.test.ts", "web/src/api/schema.d.ts"]}

BASH_WRITE = re.compile(
    r"(\bsed\s+(-\w*\s+)*-i|\bperl\s+-\w*i|\brm\s|\bmv\s|\bcp\s|\btouch\s|\btruncate\s"
    r"|\bgit\s+(checkout|restore|reset|clean|stash|apply|am|rebase|push)"
    r"|(>>?|\btee(\s+-a)?)\s*\.?/?(src|web|docs|scripts|\.claude|pom\.xml|AGENTS\.md))"
)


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
        return p.resolve().relative_to(ROOT.resolve()).as_posix()
    except ValueError:
        return p.as_posix()


def load_task():
    if not STATE.exists():
        return None
    return json.loads(STATE.read_text())


def log_change(task, agent: str, tool: str, rel: str) -> None:
    status = "existing" if (ROOT / rel).exists() else "new"
    line = "\t".join([datetime.now().isoformat(timespec="seconds"), task["task"],
                      task["phase"], agent, tool, status, rel])
    with open(ROOT / task["feature"] / "changes.log", "a") as fh:
        fh.write(line + "\n")


def check_edit(agent: str, tool: str, rel: str) -> None:
    if rel.startswith("/") or rel.startswith(".."):
        return
    if any_match(rel, PROTECTED):
        deny(f"{rel} está protegido. Requiere aprobación humana (y ADR si aplica).")
    if not any_match(rel, ROLE_GLOBS.get(agent, [])) or any_match(rel, ROLE_DENY.get(agent, [])):
        deny(f"{agent} no puede escribir en {rel}: está fuera de su capa.")
    if matches(rel, FEATURE_DOCS):
        return
    task = load_task()
    if task is None:
        deny("no hay tarea activa. Solo el orquestador (/deliver) abre tareas.")
    if task["role"] != agent:
        deny(f"la tarea {task['task']} está en fase '{task['phase']}' y es turno de {task['role']}.")
    if not any_match(rel, task["allow"]):
        deny(f"{rel} no está en el alcance de {task['task']}. Si crees que hay que tocarlo, "
             "dilo en tu informe: lo decidirá el reviewer.")
    log_change(task, agent, tool, rel)


def check_bash(command: str) -> None:
    if BASH_WRITE.search(command):
        deny("los cambios de ficheros se hacen con Edit/Write, no por shell (comando: "
             f"{command[:120]!r}).")


def main() -> None:
    agent = sys.argv[1] if len(sys.argv) > 1 else "unknown"
    data = json.load(sys.stdin)
    tool = data.get("tool_name", "")
    tool_input = data.get("tool_input", {})
    if tool == "Bash":
        check_bash(tool_input.get("command", ""))
        return
    path = tool_input.get("file_path") or tool_input.get("notebook_path")
    if path:
        check_edit(agent, tool, relative(path))


if __name__ == "__main__":
    main()

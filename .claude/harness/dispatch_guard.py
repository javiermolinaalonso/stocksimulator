#!/usr/bin/env python3
"""Hook PreToolUse sobre la herramienta Agent: ningún subagente del arnés arranca sin un issue.

El prompt de lanzamiento debe contener `#N`, y el issue N debe existir en GitHub, estar abierto
y ser del tipo que ese agente puede trabajar:

  feature-analyst  Type Feature con status:approved
  reviewer         Type Feature con status:planned
  test-designer    Type Task y fase red abierta por task.py sobre ese issue
  owner (3)        Type Task con agent:<owner> y fase green abierta sobre ese issue
  verifier         cualquier issue abierto de Type Feature o Task

Agentes ajenos al arnés (Explore, Plan, ...) no se ven afectados.
"""
import json
import os
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(os.environ.get("CLAUDE_PROJECT_DIR", Path(__file__).parents[2])).resolve()
STATE = ROOT / ".claude/harness/state/active-task.json"
IMPLEMENTERS = {"domain-engineer", "api-engineer", "ui-designer"}
HARNESS = IMPLEMENTERS | {"feature-analyst", "reviewer", "test-designer", "verifier"}


def deny(reason: str) -> None:
    print(f"[arnés] No se lanza el subagente: {reason}", file=sys.stderr)
    sys.exit(2)


def fetch(number: int) -> dict:
    result = subprocess.run(
        ["gh", "issue", "view", str(number), "--json", "state,labels,title,issueType"],
        cwd=ROOT, capture_output=True, text=True,
    )
    if result.returncode != 0:
        deny(f"el issue #{number} no existe en GitHub o no se puede leer "
             f"({result.stderr.strip()[:200]}).")
    data = json.loads(result.stdout)
    data["labels"] = {label["name"] for label in data["labels"]}
    data["type"] = (data.pop("issueType") or {}).get("name")
    return data


def require_phase(agent: str, number: int, phase: str) -> None:
    state = json.loads(STATE.read_text()) if STATE.exists() else None
    if not state or state["issue"] != number or state["phase"] != phase or state["role"] != agent:
        deny(f"{agent} necesita la fase '{phase}' abierta sobre #{number} "
             f"(python3 .claude/harness/task.py start {number} {phase}).")


def main() -> None:
    data = json.load(sys.stdin)
    tool_input = data.get("tool_input", {})
    agent = tool_input.get("subagent_type", "")
    if agent not in HARNESS:
        return
    found = re.search(r"#(\d+)", tool_input.get("prompt", ""))
    if not found:
        deny(f"el prompt de {agent} debe citar el issue de GitHub sobre el que trabaja (#N).")
    number = int(found.group(1))
    issue = fetch(number)
    labels, kind = issue["labels"], issue["type"]
    if issue["state"] != "OPEN":
        deny(f"el issue #{number} está cerrado.")
    if agent == "feature-analyst" and (kind != "Feature" or "status:approved" not in labels):
        deny(f"#{number} debe tener Type Feature y la etiqueta status:approved.")
    if agent == "reviewer" and (kind != "Feature" or "status:planned" not in labels):
        deny(f"#{number} debe tener Type Feature y la etiqueta status:planned.")
    if agent == "verifier" and kind not in ("Feature", "Task"):
        deny(f"#{number} no es un issue del arnés (Type Feature o Task).")
    if agent == "test-designer" or agent in IMPLEMENTERS:
        if kind != "Task":
            deny(f"#{number} no tiene Type Task.")
        if agent in IMPLEMENTERS and f"agent:{agent}" not in labels:
            deny(f"#{number} no está asignado a {agent} (falta agent:{agent}).")
        require_phase(agent, number, "red" if agent == "test-designer" else "green")


if __name__ == "__main__":
    main()

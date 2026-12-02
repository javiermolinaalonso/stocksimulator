#!/usr/bin/env python3
"""Estado de la tarea activa del arnés. Lo usa el orquestador (/deliver) y el reviewer.

  task.py list   <feature-dir>                    tareas, owner y dependencias
  task.py start  <feature-dir> <task-id> red|green abre una fase (red: tester, green: owner)
  task.py stop                                     cierra la fase activa
  task.py status                                   muestra la fase activa
  task.py diff   <feature-dir>                     diff de todo lo tocado frente a la línea base

La línea base se guarda la primera vez que una fase abre un fichero existente, para que el
reviewer vea exactamente qué cambió aunque el repositorio no use git.
"""
import difflib
import json
import os
import shutil
import sys
from datetime import datetime
from pathlib import Path

ROOT = Path(os.environ.get("CLAUDE_PROJECT_DIR", Path(__file__).parents[2])).resolve()
STATE_DIR = ROOT / ".claude/harness/state"
STATE = STATE_DIR / "active-task.json"
ROLE_BY_PHASE = {"red": "test-designer"}


def parse_frontmatter(path: Path) -> dict:
    lines = path.read_text().splitlines()
    if not lines or lines[0].strip() != "---":
        sys.exit(f"{path}: falta el frontmatter")
    data, key = {}, None
    for line in lines[1:]:
        if line.strip() == "---":
            break
        if line.startswith("  - ") and key:
            data.setdefault(key, []).append(line[4:].strip())
        elif ":" in line:
            key, value = (part.strip() for part in line.split(":", 1))
            if value.startswith("[") and value.endswith("]"):
                data[key] = [v.strip() for v in value[1:-1].split(",") if v.strip()]
            elif value:
                data[key] = value
            else:
                data[key] = []
    return data


def task_files(feature: Path):
    return sorted((feature / "tasks").glob("*.md"))


def find_task(feature: Path, task_id: str) -> dict:
    for path in task_files(feature):
        meta = parse_frontmatter(path)
        if meta.get("id") == task_id:
            meta["path"] = path.relative_to(ROOT).as_posix()
            return meta
    sys.exit(f"No existe la tarea {task_id} en {feature}/tasks")


def snapshot(feature: Path, patterns) -> None:
    base = STATE_DIR / "baseline" / feature.name
    for pattern in patterns:
        for src in ROOT.glob(pattern):
            if not src.is_file():
                continue
            dst = base / src.relative_to(ROOT)
            if not dst.exists():
                dst.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(src, dst)


def progress(feature: Path, message: str) -> None:
    with open(feature / "progress.log", "a") as fh:
        fh.write(f"{datetime.now().isoformat(timespec='seconds')}\t{message}\n")


def cmd_list(feature: Path) -> None:
    for path in task_files(feature):
        m = parse_frontmatter(path)
        print(f"{m.get('id')}\towner={m.get('owner')}\tdepends={m.get('depends', [])}"
              f"\ttests={len(m.get('tests', []))}\tfiles={len(m.get('files', []))}\t{path.name}")


def cmd_start(feature: Path, task_id: str, phase: str) -> None:
    if phase not in ("red", "green"):
        sys.exit("La fase debe ser red o green")
    if STATE.exists():
        sys.exit(f"Ya hay una fase activa: {STATE.read_text()}. Ciérrala con stop.")
    task = find_task(feature, task_id)
    allow = task.get("tests" if phase == "red" else "files", [])
    if not allow:
        sys.exit(f"{task_id} no declara rutas para la fase {phase}.")
    state = {
        "feature": feature.relative_to(ROOT).as_posix(),
        "task": task_id,
        "task_file": task["path"],
        "phase": phase,
        "role": ROLE_BY_PHASE.get(phase, task["owner"]),
        "allow": allow,
    }
    snapshot(feature, allow)
    STATE_DIR.mkdir(parents=True, exist_ok=True)
    STATE.write_text(json.dumps(state, indent=2))
    progress(feature, f"start\t{task_id}\t{phase}\t{state['role']}")
    print(json.dumps(state, indent=2))


def cmd_stop() -> None:
    if not STATE.exists():
        print("No hay fase activa.")
        return
    state = json.loads(STATE.read_text())
    progress(ROOT / state["feature"], f"stop\t{state['task']}\t{state['phase']}\t{state['role']}")
    STATE.unlink()
    print(f"Cerrada {state['task']} ({state['phase']}).")


def cmd_status() -> None:
    print(STATE.read_text() if STATE.exists() else "No hay fase activa.")


def cmd_diff(feature: Path) -> None:
    log = feature / "changes.log"
    if not log.exists():
        print("Sin cambios registrados.")
        return
    paths = sorted({line.rstrip("\n").split("\t")[-1] for line in log.read_text().splitlines()})
    base = STATE_DIR / "baseline" / feature.name
    for rel in paths:
        before_file, after_file = base / rel, ROOT / rel
        before = before_file.read_text().splitlines(True) if before_file.exists() else []
        after = after_file.read_text().splitlines(True) if after_file.exists() else []
        label = "a/" + rel if before_file.exists() else "/dev/null"
        sys.stdout.writelines(difflib.unified_diff(before, after, label, "b/" + rel))


def main() -> None:
    args = sys.argv[1:]
    if not args:
        sys.exit(__doc__)
    command, rest = args[0], args[1:]
    if command == "stop":
        cmd_stop()
    elif command == "status":
        cmd_status()
    elif command in ("list", "diff", "start") and rest:
        feature = (ROOT / rest[0]).resolve()
        if command == "list":
            cmd_list(feature)
        elif command == "diff":
            cmd_diff(feature)
        elif len(rest) == 3:
            cmd_start(feature, rest[1], rest[2])
        else:
            sys.exit(__doc__)
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main()

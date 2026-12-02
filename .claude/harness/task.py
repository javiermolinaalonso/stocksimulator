#!/usr/bin/env python3
"""Estado del arnés ligado a issues de GitHub. Lo usan el orquestador (/deliver) y el reviewer.

  task.py labels                        crea/actualiza las etiquetas del arnés en el repo
  task.py show   <issue>                valida y muestra el bloque `harness` de una tarea
  task.py list   <feature>              tareas y CR de una feature con estado, owner y dependencias
  task.py start  <issue> red|green      abre una fase (red: test-designer, green: owner)
  task.py stop                          cierra la fase y deja en el issue los ficheros tocados
  task.py status                        muestra la fase activa
  task.py diff   <feature>              diff de todo lo tocado en la feature frente a la línea base

Una fase solo se abre sobre un issue que existe, está abierto, es `type:task` o `type:cr`, tiene
un bloque ```harness válido y todas sus dependencias cerradas. Sin fase abierta, guard.py no deja
editar código: así ningún agente trabaja sobre algo que no exista en GitHub.
"""
import difflib
import json
import os
import re
import shutil
import subprocess
import sys
from datetime import datetime
from pathlib import Path

ROOT = Path(os.environ.get("CLAUDE_PROJECT_DIR", Path(__file__).parents[2])).resolve()
STATE_DIR = ROOT / ".claude/harness/state"
STATE = STATE_DIR / "active-task.json"
IMPLEMENTERS = ("domain-engineer", "api-engineer", "ui-designer")
TASK_TYPES = ("type:task", "type:cr")
LABELS = {
    "type:feature": ("1d76db", "Funcionalidad definida con el product owner"),
    "type:task": ("5319e7", "Tarea atómica de un ciclo TDD"),
    "type:cr": ("d93f0b", "Cambio pedido por el reviewer"),
    "status:approved": ("0e8a16", "Spec aprobada por el usuario"),
    "status:planned": ("0e8a16", "Plan aprobado por el usuario"),
    "status:in-progress": ("fbca04", "Fase TDD abierta"),
    "status:blocked": ("b60205", "Requiere decisión humana"),
    **{f"agent:{a}": ("c5def5", f"Owner: {a}") for a in IMPLEMENTERS},
}


def gh(*args: str, check: bool = True) -> str:
    result = subprocess.run(["gh", *args], cwd=ROOT, capture_output=True, text=True)
    if check and result.returncode != 0:
        sys.exit(f"gh {' '.join(args[:3])} falló: {result.stderr.strip()}")
    return result.stdout


def issue_number(raw: str) -> int:
    match = re.fullmatch(r"#?(\d+)", raw.strip())
    if not match:
        sys.exit(f"'{raw}' no es un número de issue")
    return int(match.group(1))


def fetch_issue(number: int) -> dict:
    data = json.loads(gh("issue", "view", str(number), "--json",
                         "number,title,state,labels,body,url"))
    data["labels"] = [label["name"] for label in data["labels"]]
    return data


def parse_block(body: str) -> dict:
    match = re.search(r"```harness\s*\n(.*?)```", body or "", re.S)
    if not match:
        return {}
    data, key = {}, None
    for line in match.group(1).splitlines():
        line = re.sub(r"\s+#\s.*$", "", line).rstrip()
        if not line.strip():
            continue
        if line.lstrip().startswith("- ") and key:
            data.setdefault(key, []).append(line.lstrip()[2:].strip())
        elif ":" in line:
            key, value = (part.strip() for part in line.split(":", 1))
            if value.startswith("[") and value.endswith("]"):
                data[key] = [v.strip() for v in value[1:-1].split(",") if v.strip()]
            else:
                data[key] = value if value else []
    return data


def load_task(number: int) -> dict:
    issue = fetch_issue(number)
    meta = parse_block(issue["body"])
    errors = []
    if not any(t in issue["labels"] for t in TASK_TYPES):
        errors.append("le falta la etiqueta type:task o type:cr")
    if not meta:
        errors.append("no tiene bloque ```harness")
    owner = meta.get("owner")
    if owner not in IMPLEMENTERS:
        errors.append(f"owner '{owner}' no es uno de {', '.join(IMPLEMENTERS)}")
    elif f"agent:{owner}" not in issue["labels"]:
        errors.append(f"le falta la etiqueta agent:{owner}")
    if not re.fullmatch(r"#?\d+", str(meta.get("feature", ""))):
        errors.append("el bloque no declara 'feature: #N'")
    if not meta.get("files"):
        errors.append("el bloque no declara 'files:'")
    if errors:
        sys.exit(f"Issue #{number} no es una tarea válida: " + "; ".join(errors))
    meta["feature"] = issue_number(meta["feature"])
    meta["depends"] = [issue_number(d) for d in meta.get("depends", [])]
    return {**issue, "meta": meta}


def feature_dir(feature: int) -> Path:
    path = STATE_DIR / "features" / str(feature)
    path.mkdir(parents=True, exist_ok=True)
    return path


def snapshot(feature: int, patterns) -> None:
    base = feature_dir(feature) / "baseline"
    for pattern in patterns:
        for src in ROOT.glob(pattern):
            dst = base / src.relative_to(ROOT)
            if src.is_file() and not dst.exists():
                dst.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(src, dst)


def progress(feature: int, message: str) -> None:
    with open(feature_dir(feature) / "progress.log", "a") as fh:
        fh.write(f"{datetime.now().isoformat(timespec='seconds')}\t{message}\n")


def cmd_labels() -> None:
    for name, (color, description) in LABELS.items():
        gh("label", "create", name, "--color", color, "--description", description, "--force")
        print(f"ok {name}")


def cmd_show(number: int) -> None:
    task = load_task(number)
    print(json.dumps({k: task[k] for k in ("number", "title", "state", "labels", "url", "meta")},
                     indent=2, ensure_ascii=False))


def cmd_list(feature: int) -> None:
    issues = []
    for label in TASK_TYPES:
        issues += json.loads(gh("issue", "list", "--state", "all", "--limit", "500", "--label",
                                label, "--json", "number,title,state,labels,body"))
    for issue in sorted(issues, key=lambda i: i["number"]):
        meta = parse_block(issue["body"])
        if str(meta.get("feature", "")).lstrip("#") != str(feature):
            continue
        print(f"#{issue['number']}\t{issue['state']}\towner={meta.get('owner')}"
              f"\tdepends={meta.get('depends', [])}\ttests={len(meta.get('tests', []))}"
              f"\tfiles={len(meta.get('files', []))}\t{issue['title']}")


def cmd_start(number: int, phase: str) -> None:
    if phase not in ("red", "green"):
        sys.exit("La fase debe ser red o green")
    if STATE.exists():
        sys.exit(f"Ya hay una fase activa: {STATE.read_text()}. Ciérrala con stop.")
    task = load_task(number)
    if task["state"] != "OPEN":
        sys.exit(f"El issue #{number} está cerrado.")
    open_deps = [d for d in task["meta"]["depends"] if fetch_issue(d)["state"] == "OPEN"]
    if open_deps:
        sys.exit(f"#{number} depende de issues aún abiertos: {open_deps}")
    meta = task["meta"]
    allow = meta.get("tests" if phase == "red" else "files", [])
    if not allow:
        sys.exit(f"#{number} no declara rutas para la fase {phase}.")
    state = {
        "issue": number,
        "feature": meta["feature"],
        "title": task["title"],
        "phase": phase,
        "role": "test-designer" if phase == "red" else meta["owner"],
        "allow": allow,
    }
    snapshot(meta["feature"], allow)
    STATE_DIR.mkdir(parents=True, exist_ok=True)
    STATE.write_text(json.dumps(state, indent=2, ensure_ascii=False))
    gh("issue", "edit", str(number), "--add-label", "status:in-progress", check=False)
    progress(meta["feature"], f"start\t#{number}\t{phase}\t{state['role']}")
    print(json.dumps(state, indent=2, ensure_ascii=False))


def touched(state: dict) -> list:
    log = feature_dir(state["feature"]) / "changes.log"
    if not log.exists():
        return []
    rows = [line.split("\t") for line in log.read_text().splitlines()]
    seen = {}
    for row in rows:
        if row[1] == f"#{state['issue']}" and row[2] == state["phase"]:
            seen.setdefault(row[-1], row[-2])
    return sorted(seen.items())


def cmd_stop() -> None:
    if not STATE.exists():
        print("No hay fase activa.")
        return
    state = json.loads(STATE.read_text())
    files = touched(state)
    lines = "\n".join(f"- `{status}` `{path}`" for path, status in files) or "- (ninguno)"
    body = (f"**Arnés** · fase `{state['phase']}` cerrada por `{state['role']}`.\n\n"
            f"Ficheros tocados:\n{lines}")
    gh("issue", "comment", str(state["issue"]), "--body", body, check=False)
    gh("issue", "edit", str(state["issue"]), "--remove-label", "status:in-progress", check=False)
    progress(state["feature"], f"stop\t#{state['issue']}\t{state['phase']}\t{state['role']}")
    STATE.unlink()
    print(f"Cerrada #{state['issue']} ({state['phase']}). {len(files)} fichero(s) tocados.")


def cmd_status() -> None:
    print(STATE.read_text() if STATE.exists() else "No hay fase activa.")


def cmd_diff(feature: int) -> None:
    log = feature_dir(feature) / "changes.log"
    if not log.exists():
        print("Sin cambios registrados.")
        return
    paths = sorted({line.split("\t")[-1] for line in log.read_text().splitlines()})
    base = feature_dir(feature) / "baseline"
    for rel in paths:
        before_file, after_file = base / rel, ROOT / rel
        before = before_file.read_text().splitlines(True) if before_file.exists() else []
        after = after_file.read_text().splitlines(True) if after_file.exists() else []
        label = "a/" + rel if before_file.exists() else "/dev/null"
        sys.stdout.writelines(difflib.unified_diff(before, after, label, "b/" + rel))


def main() -> None:
    args = sys.argv[1:]
    commands = {
        ("labels", 0): lambda: cmd_labels(),
        ("stop", 0): lambda: cmd_stop(),
        ("status", 0): lambda: cmd_status(),
        ("show", 1): lambda: cmd_show(issue_number(args[1])),
        ("list", 1): lambda: cmd_list(issue_number(args[1])),
        ("diff", 1): lambda: cmd_diff(issue_number(args[1])),
        ("start", 2): lambda: cmd_start(issue_number(args[1]), args[2]),
    }
    action = commands.get((args[0], len(args) - 1)) if args else None
    if action is None:
        sys.exit(__doc__)
    action()


if __name__ == "__main__":
    main()

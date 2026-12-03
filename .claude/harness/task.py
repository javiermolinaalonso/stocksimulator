#!/usr/bin/env python3
"""Estado del arnés ligado a issues de GitHub. Lo usan el orquestador (/deliver) y el reviewer.

  task.py setup                         crea/actualiza etiquetas y el campo «Área» del arnés
  task.py set-area <issue> <opción>     fija el campo «Área» de un issue (Strategy, Engine, API, UI)
  task.py show   <issue>                valida y muestra el bloque `harness` de una tarea
  task.py list   <feature>              tareas y CR de una feature con estado, owner y dependencias
  task.py start  <issue> red|green      abre una fase (red: test-designer, green: owner)
  task.py stop                          cierra la fase y deja en el issue los ficheros tocados
  task.py status                        muestra la fase activa
  task.py diff   <feature>              diff de todo lo tocado en la feature frente a la línea base

Tipos nativos de GitHub: features con Type `Feature`; tareas y cambios del reviewer con Type
`Task` (estos últimos además con la etiqueta `change-request`).

Una fase solo se abre sobre un issue que existe, está abierto, tiene Type `Task`, tiene
un bloque ```harness válido y todas sus dependencias cerradas. Sin fase abierta, guard.py no deja
editar código: así ningún agente trabaja sobre algo que no exista en GitHub.
"""
import difflib
import fnmatch
import hashlib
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
TASK_TYPE = "Task"
AREA_FIELD = "Área"
AREA_OPTIONS = {"Strategy": "PURPLE", "Engine": "BLUE", "API": "GREEN", "UI": "ORANGE"}
LABELS = {
    "change-request": ("d93f0b", "Cambio pedido por el reviewer"),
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
                         "id,number,title,state,labels,body,url,issueType"))
    data["labels"] = [label["name"] for label in data["labels"]]
    data["type"] = (data.pop("issueType") or {}).get("name")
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
    if issue["type"] != TASK_TYPE:
        errors.append(f"su Type es '{issue['type']}' y debe ser '{TASK_TYPE}'")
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


def worktree_fingerprint() -> dict:
    """Huella de los ficheros con cambios sin commitear: detecta escrituras por cualquier vía."""
    out = subprocess.run(["git", "status", "--porcelain", "--untracked-files=all"], cwd=ROOT,
                         capture_output=True, text=True).stdout
    prints = {}
    for line in out.splitlines():
        rel = line[3:].split(" -> ")[-1].strip('"')
        path = ROOT / rel
        prints[rel] = hashlib.sha256(path.read_bytes()).hexdigest() if path.is_file() else "-"
    return prints


def out_of_scope(state: dict) -> list:
    if "fingerprint" not in state:
        return []
    after = worktree_fingerprint()
    before = state["fingerprint"]
    changed = {p for p in set(before) | set(after) if before.get(p) != after.get(p)}
    ignored = (".claude/harness/state/", "target/", "web/node_modules/", "web/dist/")
    return sorted(p for p in changed
                  if not p.startswith(ignored) and not any_match(p, state["allow"]))


def any_match(path: str, patterns) -> bool:
    return any(fnmatch.fnmatch(path, p) or fnmatch.fnmatch(path, p.replace("**/", ""))
               for p in patterns)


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


def graphql(query: str, **variables) -> dict:
    args = ["api", "graphql", "-f", f"query={query}"]
    for key, value in variables.items():
        args += ["-F" if isinstance(value, int) else "-f", f"{key}={value}"]
    return json.loads(gh(*args))["data"]


def repo_owner() -> tuple:
    repo = json.loads(gh("repo", "view", "--json", "owner,name"))
    return repo["owner"]["login"], repo["name"]


def area_field():
    owner, name = repo_owner()
    nodes = graphql(
        "query($o:String!,$n:String!){repository(owner:$o,name:$n){issueFields(first:50){nodes{"
        "... on IssueFieldSingleSelect{id name options{id name}}}}}}", o=owner, n=name,
    )["repository"]["issueFields"]["nodes"]
    return next((f for f in nodes if f and f.get("name") == AREA_FIELD), None)


def cmd_setup() -> None:
    for name, (color, description) in LABELS.items():
        gh("label", "create", name, "--color", color, "--description", description, "--force")
        print(f"ok etiqueta {name}")
    if area_field():
        print(f"ok campo {AREA_FIELD}")
        return
    owner, _ = repo_owner()
    owner_id = graphql("query($l:String!){repositoryOwner(login:$l){id}}", l=owner)[
        "repositoryOwner"]["id"]
    options = ",".join(f'{{name:"{o}",color:{c},priority:{i}}}'
                       for i, (o, c) in enumerate(AREA_OPTIONS.items(), 1))
    graphql("mutation($owner:ID!){createIssueField(input:{ownerId:$owner,name:\"%s\","
            "dataType:SINGLE_SELECT,visibility:ALL,options:[%s]}){clientMutationId}}"
            % (AREA_FIELD, options), owner=owner_id)
    print(f"ok campo {AREA_FIELD} creado")


def cmd_set_area(number: int, option: str) -> None:
    field = area_field()
    if field is None:
        sys.exit(f"No existe el campo {AREA_FIELD}: ejecuta 'task.py setup'.")
    option_id = next((o["id"] for o in field["options"] if o["name"] == option), None)
    if option_id is None:
        sys.exit(f"'{option}' no es una opción de {AREA_FIELD}: "
                 + ", ".join(o["name"] for o in field["options"]))
    issue_id = fetch_issue(number)["id"]
    graphql("mutation($i:ID!,$f:ID!,$o:ID!){setIssueFieldValue(input:{issueId:$i,issueFields:"
            "[{fieldId:$f,singleSelectOptionId:$o}]}){clientMutationId}}",
            i=issue_id, f=field["id"], o=option_id)
    print(f"#{number}: {AREA_FIELD} = {option}")


def cmd_show(number: int) -> None:
    task = load_task(number)
    print(json.dumps({k: task[k] for k in ("number", "title", "state", "labels", "url", "meta")},
                     indent=2, ensure_ascii=False))


def cmd_list(feature: int) -> None:
    issues = json.loads(gh("issue", "list", "--state", "all", "--limit", "500", "--type",
                           TASK_TYPE, "--json", "number,title,state,labels,body"))
    for issue in sorted(issues, key=lambda i: i["number"]):
        meta = parse_block(issue["body"])
        if str(meta.get("feature", "")).lstrip("#") != str(feature):
            continue
        kind = "cr" if "change-request" in [l["name"] for l in issue["labels"]] else "task"
        print(f"#{issue['number']}\t{issue['state']}\t{kind}\towner={meta.get('owner')}"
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
        "fingerprint": worktree_fingerprint(),
    }
    snapshot(meta["feature"], allow)
    STATE_DIR.mkdir(parents=True, exist_ok=True)
    STATE.write_text(json.dumps(state, indent=2, ensure_ascii=False))
    gh("issue", "edit", str(number), "--add-label", "status:in-progress", check=False)
    progress(meta["feature"], f"start\t#{number}\t{phase}\t{state['role']}")
    print(json.dumps({k: v for k, v in state.items() if k != "fingerprint"},
                     indent=2, ensure_ascii=False))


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
    outside = out_of_scope(state)
    body = (f"**Arnés** · fase `{state['phase']}` cerrada por `{state['role']}`.\n\n"
            f"Ficheros tocados:\n{lines}")
    if outside:
        body += ("\n\n⚠️ **Cambios fuera del alcance de la fase** (detectados con git, sea cual sea "
                 "la vía de escritura):\n" + "\n".join(f"- `{p}`" for p in outside))
        progress(state["feature"], f"out-of-scope\t#{state['issue']}\t{','.join(outside)}")
    gh("issue", "comment", str(state["issue"]), "--body", body, check=False)
    gh("issue", "edit", str(state["issue"]), "--remove-label", "status:in-progress", check=False)
    progress(state["feature"], f"stop\t#{state['issue']}\t{state['phase']}\t{state['role']}")
    STATE.unlink()
    print(f"Cerrada #{state['issue']} ({state['phase']}). {len(files)} fichero(s) tocados.")
    if outside:
        print("ATENCIÓN: cambios fuera del alcance de la fase: " + ", ".join(outside))
        sys.exit(3)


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
        ("setup", 0): lambda: cmd_setup(),
        ("set-area", 2): lambda: cmd_set_area(issue_number(args[1]), args[2]),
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

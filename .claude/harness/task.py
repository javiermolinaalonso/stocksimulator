#!/usr/bin/env python3
"""Estado del arnés ligado a issues de GitHub. Lo usan el orquestador (/deliver) y el reviewer.

  task.py setup                         crea/actualiza etiquetas y el campo «Área» del arnés
  task.py set-area <issue> <opción>     fija el campo «Área» de un issue (Strategy, Engine, API, UI)
  task.py show   <issue>                valida y muestra el bloque `harness` de una tarea
  task.py list   <feature>              tareas y CR de una feature con estado, owner y dependencias
  task.py ready  <feature>              tareas listas y qué grupos pueden ir en paralelo
  task.py start  <issue> red|green [--worktree]
                                        abre una fase (red: test-designer, green: owner); con
                                        --worktree trabaja en su propio worktree y rama task/<N>
  task.py stop   [<issue>] [--transcript <fichero>]
                                        cierra la fase y deja en el issue los ficheros tocados;
                                        con la transcripción del agente guarda su desglose de tiempos
  task.py verify <issue> "<comando>"    ejecuta y cronometra una verificación en el árbol de la tarea
  task.py report <issue>                escribe cycle_time/<N>-<nombre>.md con los tiempos de la tarea
  task.py status                        muestra las fases activas
  task.py merge  <issue>                rebasa task/<N> sobre la rama actual y la integra (ff)
  task.py finish <issue>                borra el worktree y la rama de una tarea ya integrada
  task.py diff   <feature>              diff de todo lo tocado en la feature frente a la línea base

Tipos nativos de GitHub: features con Type `Feature`; tareas y cambios del reviewer con Type
`Task` (estos últimos además con la etiqueta `change-request`).

Una fase solo se abre sobre un issue que existe, está abierto, tiene Type `Task`, tiene
un bloque ```harness válido y todas sus dependencias cerradas. Sin fase abierta, guard.py no deja
editar código: así ningún agente trabaja sobre algo que no exista en GitHub.

Paralelismo: varias fases pueden estar abiertas a la vez solo si todas usan --worktree (cada tarea
compila en su propio árbol y su propio target/), todas declaran `contract: unchanged` en su bloque
harness (no cambian la firma pública de nada que ya exista, así que no rompen la compilación de
las demás) y sus rutas (`tests:` + `files:`) no se solapan. Sin `contract:` se asume `changes` y la
tarea va sola. El estado de cada fase vive en state/active/<issue>.json.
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
from datetime import datetime, timezone
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import cycle_time  # noqa: E402

ROOT = Path(os.environ.get("CLAUDE_PROJECT_DIR", Path(__file__).parents[2])).resolve()
STATE_DIR = ROOT / ".claude/harness/state"
ACTIVE = STATE_DIR / "active"
WORKTREES = ROOT / ".claude/worktrees"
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


def worktree_fingerprint(root: Path = ROOT) -> dict:
    """Huella de los ficheros con cambios sin commitear: detecta escrituras por cualquier vía."""
    out = subprocess.run(["git", "status", "--porcelain", "--untracked-files=all"], cwd=root,
                         capture_output=True, text=True).stdout
    prints = {}
    for line in out.splitlines():
        rel = line[3:].split(" -> ")[-1].strip('"')
        path = root / rel
        prints[rel] = hashlib.sha256(path.read_bytes()).hexdigest() if path.is_file() else "-"
    return prints


def out_of_scope(state: dict) -> list:
    if "fingerprint" not in state:
        return []
    after = worktree_fingerprint(state_root(state))
    before = state["fingerprint"]
    changed = {p for p in set(before) | set(after) if before.get(p) != after.get(p)}
    ignored = (".claude/harness/state/", "target/", "web/node_modules/", "web/dist/")
    return sorted(p for p in changed
                  if not p.startswith(ignored) and not any_match(p, state["allow"]))


def any_match(path: str, patterns) -> bool:
    return any(fnmatch.fnmatch(path, p) or fnmatch.fnmatch(path, p.replace("**/", ""))
               for p in patterns)


def now_iso() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")


def timing_file(feature: int, number: int) -> Path:
    folder = feature_dir(feature) / "timing"
    folder.mkdir(parents=True, exist_ok=True)
    return folder / f"{number}.json"


def load_timing(feature: int, number: int, title: str) -> dict:
    path = timing_file(feature, number)
    if path.exists():
        return json.loads(path.read_text())
    return {"issue": number, "feature": feature, "title": title, "phases": [], "verify": []}


def save_timing(data: dict) -> None:
    timing_file(data["feature"], data["issue"]).write_text(
        json.dumps(data, indent=2, ensure_ascii=False))


def state_root(state: dict) -> Path:
    return Path(state.get("root", ROOT))


def state_file(number: int) -> Path:
    return ACTIVE / f"{number}.json"


def active_states() -> list:
    if not ACTIVE.exists():
        return []
    return [json.loads(f.read_text()) for f in sorted(ACTIVE.glob("*.json"))]


def overlaps(first, second) -> bool:
    return any(any_match(a, [b]) or any_match(b, [a]) for a in first for b in second)


def git(*args: str, root: Path = ROOT, check: bool = True) -> str:
    result = subprocess.run(["git", *args], cwd=root, capture_output=True, text=True)
    if check and result.returncode != 0:
        sys.exit(f"git {' '.join(args[:3])} falló en {root}: "
                 f"{(result.stderr or result.stdout).strip()}")
    return result.stdout.strip()


def worktree_path(number: int) -> Path:
    return WORKTREES / f"task-{number}"


def ensure_worktree(number: int) -> Path:
    """Un worktree por tarea que dura de RED a la integración, con su rama task/<N>."""
    path, branch = worktree_path(number), f"task/{number}"
    if not path.exists():
        WORKTREES.mkdir(parents=True, exist_ok=True)
        exists = git("rev-parse", "--verify", "--quiet", branch, check=False)
        if exists:
            git("worktree", "add", str(path), branch)
        else:
            git("worktree", "add", "-b", branch, str(path), "HEAD")
    modules = ROOT / "web/node_modules"
    link = path / "web/node_modules"
    if modules.exists() and not link.exists():
        link.symlink_to(modules)
    return path


def feature_dir(feature: int) -> Path:
    path = STATE_DIR / "features" / str(feature)
    path.mkdir(parents=True, exist_ok=True)
    return path


def snapshot(feature: int, patterns, root: Path = ROOT) -> None:
    base = feature_dir(feature) / "baseline"
    for pattern in patterns:
        for src in root.glob(pattern):
            dst = base / src.relative_to(root)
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


def check_parallel(number: int, meta: dict, worktree: bool) -> None:
    others = [o for o in active_states() if o["issue"] != number]
    if not others:
        return
    scope = meta.get("tests", []) + meta.get("files", [])
    problems = []
    if not worktree or any("root" not in o for o in others):
        problems.append("todas las fases en paralelo deben abrirse con --worktree")
    if meta.get("contract", "changes") != "unchanged":
        problems.append(f"#{number} no declara 'contract: unchanged' (cambia firmas públicas o no "
                        "lo declara) y debe ir sola")
    for other in others:
        if other.get("contract", "changes") != "unchanged":
            problems.append(f"#{other['issue']} no es 'contract: unchanged' y debe ir sola")
        if overlaps(scope, other.get("scope", [])):
            problems.append(f"las rutas de #{number} se solapan con las de #{other['issue']}")
    if problems:
        sys.exit("No se puede abrir en paralelo: " + "; ".join(sorted(set(problems))) + ".")


def cmd_start(number: int, phase: str, worktree: bool = False) -> None:
    if phase not in ("red", "green"):
        sys.exit("La fase debe ser red o green")
    if state_file(number).exists():
        sys.exit(f"#{number} ya tiene una fase activa: {state_file(number).read_text()}")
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
    check_parallel(number, meta, worktree)
    root = ensure_worktree(number) if worktree else ROOT
    state = {
        "issue": number,
        "feature": meta["feature"],
        "title": task["title"],
        "phase": phase,
        "role": "test-designer" if phase == "red" else meta["owner"],
        "allow": allow,
        "scope": meta.get("tests", []) + meta.get("files", []),
        "contract": meta.get("contract", "changes"),
        "fingerprint": worktree_fingerprint(root),
        "started_at": now_iso(),
    }
    if worktree:
        state["root"] = str(root)
        state["branch"] = f"task/{number}"
    snapshot(meta["feature"], allow, root)
    ACTIVE.mkdir(parents=True, exist_ok=True)
    state_file(number).write_text(json.dumps(state, indent=2, ensure_ascii=False))
    gh("issue", "edit", str(number), "--add-label", "status:in-progress", check=False)
    progress(meta["feature"], f"start\t#{number}\t{phase}\t{state['role']}")
    print(json.dumps({k: v for k, v in state.items() if k not in ("fingerprint", "scope")},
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


def cmd_stop(number: int = None, transcript: str = None) -> None:
    states = active_states()
    if not states:
        print("No hay fase activa.")
        return
    if number is None:
        if len(states) > 1:
            sys.exit("Hay varias fases activas, indica el issue: "
                     + ", ".join(f"#{s['issue']}" for s in states))
        state = states[0]
    else:
        state = next((s for s in states if s["issue"] == number), None)
        if state is None:
            sys.exit(f"#{number} no tiene fase activa.")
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
    stopped_at = now_iso()
    timing = load_timing(state["feature"], state["issue"], state["title"])
    record = {"phase": state["phase"], "role": state["role"],
              "start": state.get("started_at", stopped_at), "stop": stopped_at}
    if transcript and Path(transcript).exists():
        record["transcript"] = transcript
        record["analysis"] = cycle_time.analyze(transcript, record["start"], stopped_at)
    timing["phases"].append(record)
    save_timing(timing)
    state_file(state["issue"]).unlink()
    print(f"Cerrada #{state['issue']} ({state['phase']}). {len(files)} fichero(s) tocados.")
    if outside:
        print("ATENCIÓN: cambios fuera del alcance de la fase: " + ", ".join(outside))
        sys.exit(3)


def task_root(number: int) -> Path:
    return worktree_path(number) if worktree_path(number).exists() else ROOT


def cmd_verify(number: int, command: str) -> None:
    task = load_task(number)
    started = now_iso()
    result = subprocess.run(command, shell=True, cwd=task_root(number), capture_output=True,
                            text=True)
    stopped = now_iso()
    seconds = (cycle_time.parse_time(stopped) - cycle_time.parse_time(started)).total_seconds()
    timing = load_timing(task["meta"]["feature"], number, task["title"])
    timing["verify"].append({"command": command, "start": started, "stop": stopped,
                             "seconds": round(seconds, 1), "exit": result.returncode})
    save_timing(timing)
    print("\n".join((result.stdout + result.stderr).splitlines()[-40:]))
    print(f"verify #{number}: exit {result.returncode} en {cycle_time.fmt(seconds)}")
    sys.exit(result.returncode)


def cmd_report(number: int) -> None:
    task = load_task(number)
    timing = load_timing(task["meta"]["feature"], number, task["title"])
    if not timing["phases"]:
        sys.exit(f"#{number} no tiene fases registradas.")
    folder = task_root(number) / "cycle_time"
    folder.mkdir(exist_ok=True)
    path = folder / f"{number}-{cycle_time.slug(task['title'])}.md"
    path.write_text(cycle_time.render(timing))
    print(path.relative_to(task_root(number)).as_posix() + f" (en {task_root(number)})")


def cmd_status() -> None:
    states = active_states()
    if not states:
        print("No hay fase activa.")
    for state in states:
        print(json.dumps({k: v for k, v in state.items() if k not in ("fingerprint", "scope")},
                         indent=2, ensure_ascii=False))


def cmd_ready(feature: int) -> None:
    issues = json.loads(gh("issue", "list", "--state", "all", "--limit", "500", "--type",
                           TASK_TYPE, "--json", "number,title,state,body"))
    tasks = {}
    for issue in issues:
        meta = parse_block(issue["body"])
        if str(meta.get("feature", "")).lstrip("#") == str(feature):
            tasks[issue["number"]] = {**issue, "meta": meta}
    ready = [t for n, t in sorted(tasks.items()) if t["state"] == "OPEN" and all(
        tasks.get(issue_number(d), {}).get("state") == "CLOSED"
        for d in t["meta"].get("depends", []))]
    parallel, alone = [], []
    for task in ready:
        meta = task["meta"]
        scope = meta.get("tests", []) + meta.get("files", [])
        free = meta.get("contract", "changes") == "unchanged" and not any(
            overlaps(scope, other["scope"]) for other in parallel)
        (parallel if free else alone).append({"number": task["number"], "scope": scope,
                                              "title": task["title"]})
    if len(parallel) == 1:
        alone.insert(0, parallel.pop())
    for label, group in (("en paralelo", parallel), ("en serie", alone)):
        print(f"{label}: " + (", ".join(f"#{t['number']}" for t in group) or "(ninguna)"))
    for task in parallel + alone:
        print(f"  #{task['number']}\t{task['title']}")


def cmd_merge(number: int) -> None:
    path, branch = worktree_path(number), f"task/{number}"
    if state_file(number).exists():
        sys.exit(f"#{number} tiene una fase abierta: ciérrala con stop antes de integrar.")
    if not path.exists():
        sys.exit(f"#{number} no tiene worktree.")
    dirty = [line for line in git("status", "--porcelain", root=path).splitlines()
             if not line.endswith("web/node_modules")]
    if dirty:
        sys.exit(f"El worktree de #{number} tiene cambios sin commitear: haz commit en {path}.")
    base = git("rev-parse", "--abbrev-ref", "HEAD")
    rebase = subprocess.run(["git", "rebase", base], cwd=path, capture_output=True, text=True)
    if rebase.returncode != 0:
        conflicts = git("diff", "--name-only", "--diff-filter=U", root=path, check=False)
        sys.exit(f"Conflictos al rebasar {branch} sobre {base}. Resuélvelos en {path} "
                 f"(git add y git rebase --continue) y repite merge.\n{conflicts}")
    git("merge", "--ff-only", branch)
    print(f"#{number}: {branch} integrada en {base} ({git('rev-parse', '--short', 'HEAD')}).")


def cmd_finish(number: int) -> None:
    path, branch = worktree_path(number), f"task/{number}"
    if state_file(number).exists():
        sys.exit(f"#{number} tiene una fase abierta.")
    merged = subprocess.run(["git", "merge-base", "--is-ancestor", branch, "HEAD"], cwd=ROOT)
    if merged.returncode != 0:
        sys.exit(f"{branch} no está integrada en la rama actual: usa merge primero.")
    if path.exists():
        link = path / "web/node_modules"
        if link.is_symlink():
            link.unlink()
        git("worktree", "remove", str(path))
    git("branch", "-d", branch)
    print(f"#{number}: worktree y rama borrados.")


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
    if args and args[0] == "stop":
        transcript = None
        if "--transcript" in args:
            index = args.index("--transcript")
            transcript = args[index + 1] if index + 1 < len(args) else sys.exit(__doc__)
            args = args[:index] + args[index + 2:]
        cmd_stop(issue_number(args[1]) if len(args) > 1 else None, transcript)
        return
    if args and args[0] == "verify" and len(args) == 3:
        cmd_verify(issue_number(args[1]), args[2])
        return
    commands = {
        ("setup", 0): lambda: cmd_setup(),
        ("set-area", 2): lambda: cmd_set_area(issue_number(args[1]), args[2]),
        ("report", 1): lambda: cmd_report(issue_number(args[1])),
        ("status", 0): lambda: cmd_status(),
        ("show", 1): lambda: cmd_show(issue_number(args[1])),
        ("list", 1): lambda: cmd_list(issue_number(args[1])),
        ("diff", 1): lambda: cmd_diff(issue_number(args[1])),
        ("start", 2): lambda: cmd_start(issue_number(args[1]), args[2]),
        ("start", 3): lambda: cmd_start(issue_number(args[1]), args[2], args[3] == "--worktree"),
        ("ready", 1): lambda: cmd_ready(issue_number(args[1])),
        ("merge", 1): lambda: cmd_merge(issue_number(args[1])),
        ("finish", 1): lambda: cmd_finish(issue_number(args[1])),
    }
    action = commands.get((args[0], len(args) - 1)) if args else None
    if action is None:
        sys.exit(__doc__)
    action()


if __name__ == "__main__":
    main()

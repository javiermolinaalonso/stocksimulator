#!/usr/bin/env python3
"""Tiempos de ciclo por tarea: análisis de la transcripción de un subagente y informe en Markdown.

Lo usa task.py (stop --transcript, verify y report). Los informes se guardan en cycle_time/.

Cómo se mide: cada fila de la transcripción (JSONL) lleva la hora a la que terminó de escribirse.
Se recorren en orden y cada intervalo entre dos filas se atribuye a una categoría, de modo que la
suma de categorías es exactamente la duración de la fase (sin doble conteo, aunque haya
herramientas en paralelo):

  - fila del modelo `thinking`            → Pensamiento
  - fila del modelo `tool_use` de Write/Edit → Escritura (el modelo genera el código)
  - fila del modelo `tool_use` (otras) o `text` → Redacción de comandos e informe
  - fila de resultado de una herramienta   → tiempo de ejecución de esa herramienta
  - hueco largo antes de una fila del modelo → Espera externa (límite de uso o red)
  - antes de la primera fila del modelo     → Arranque en frío
  - desde la última fila hasta cerrar la fase → Relevo al orquestador

Límite: el modelo no marca por separado el razonamiento y la escritura dentro de un mismo bloque,
así que «Pensamiento» y «Escritura» salen de lo que cada bloque tardó en cerrarse.
"""
import json
import re
import unicodedata
from datetime import datetime
from pathlib import Path

LONG_WAIT_SECONDS = 300
WRITERS = {"Write", "Edit", "MultiEdit", "NotebookEdit"}
READERS = {"Read", "Grep", "Glob"}
ORDER = [
    "Arranque en frío", "Pensamiento", "Escritura (el modelo genera código)",
    "Redacción de comandos e informe", "Lectura de código", "Escritura en disco",
    "Maven (compilar y tests)", "Web (npm)", "git y gh", "Otros comandos",
    "Espera externa (límite de uso o red)", "Relevo al orquestador (hasta cerrar la fase)",
]


def parse_time(value: str) -> datetime:
    return datetime.fromisoformat(value.replace("Z", "+00:00"))


def tool_category(name: str, command: str) -> str:
    if name in READERS:
        return "Lectura de código"
    if name in WRITERS:
        return "Escritura en disco"
    if name == "Bash":
        if re.search(r"\bmvnw?\b|\./mvnw", command):
            return "Maven (compilar y tests)"
        if re.search(r"\b(npm|npx|vitest|prettier|eslint|tsc)\b", command):
            return "Web (npm)"
        if re.search(r"^\s*(git|gh)\b", command):
            return "git y gh"
    return "Otros comandos"


def analyze(transcript: str, start: str, stop: str) -> dict:
    """Atribuye el tiempo de [start, stop] de la transcripción a categorías."""
    begin, end = parse_time(start), parse_time(stop)
    rows = []
    for line in Path(transcript).read_text().splitlines():
        try:
            row = json.loads(line)
        except ValueError:
            continue
        if row.get("type") in ("assistant", "user") and row.get("timestamp"):
            moment = parse_time(row["timestamp"])
            if begin <= moment <= end:
                rows.append((moment, row))
    rows.sort(key=lambda item: item[0])
    tools, seconds, calls = {}, {name: 0.0 for name in ORDER}, {"total": 0, "maven": 0}
    tokens, seen_messages, previous, first_model = 0, set(), begin, True
    maven_seconds = 0.0
    for moment, row in rows:
        delta = (moment - previous).total_seconds()
        previous = moment
        message = row.get("message", {})
        content = message.get("content")
        blocks = content if isinstance(content, list) else []
        if row["type"] == "assistant":
            kinds = [b.get("type") for b in blocks]
            usage = message.get("usage") or {}
            message_id = message.get("id")
            if message_id and message_id not in seen_messages:
                seen_messages.add(message_id)
                tokens += usage.get("output_tokens") or 0
            for block in blocks:
                if block.get("type") == "tool_use":
                    tools[block["id"]] = (block["name"], block.get("input", {}).get("command", ""))
                    calls["total"] += 1
            if first_model:
                category = "Arranque en frío"
                first_model = False
            elif delta > LONG_WAIT_SECONDS:
                category = "Espera externa (límite de uso o red)"
            elif "thinking" in kinds:
                category = "Pensamiento"
            elif any(b.get("type") == "tool_use" and b["name"] in WRITERS for b in blocks):
                category = "Escritura (el modelo genera código)"
            else:
                category = "Redacción de comandos e informe"
            seconds[category] += delta
        else:
            result = next((b for b in blocks if b.get("type") == "tool_result"), None)
            name, command = tools.get(result.get("tool_use_id"), ("", "")) if result else ("", "")
            category = tool_category(name, command)
            seconds[category] += delta
            if category == "Maven (compilar y tests)":
                maven_seconds += delta
                calls["maven"] += 1
    seconds["Relevo al orquestador (hasta cerrar la fase)"] += max(
        0.0, (end - previous).total_seconds()) if rows else (end - begin).total_seconds()
    return {"seconds": {k: round(v, 1) for k, v in seconds.items() if v},
            "tool_calls": calls["total"], "maven_runs": calls["maven"],
            "maven_seconds": round(maven_seconds, 1), "output_tokens": tokens,
            "model_rows": len(seen_messages)}


def slug(text: str, limit: int = 60) -> str:
    plain = unicodedata.normalize("NFKD", text).encode("ascii", "ignore").decode()
    plain = re.sub(r"[^a-zA-Z0-9]+", "-", plain).strip("-").lower()
    return plain[:limit].rstrip("-")


def fmt(seconds: float) -> str:
    seconds = int(round(seconds))
    minutes, secs = divmod(seconds, 60)
    hours, minutes = divmod(minutes, 60)
    if hours:
        return f"{hours} h {minutes:02d} min {secs:02d} s"
    if minutes:
        return f"{minutes} min {secs:02d} s"
    return f"{secs} s"


def table(rows, total: float) -> str:
    lines = ["| Concepto | Tiempo | % |", "|---|---:|---:|"]
    for label, value in rows:
        share = f"{100 * value / total:.0f} %" if total else "-"
        lines.append(f"| {label} | {fmt(value)} | {share} |")
    return "\n".join(lines)


def render(data: dict) -> str:
    """Informe Markdown de una tarea a partir de state/features/F/timing/<N>.json."""
    phases = data["phases"]
    first = parse_time(phases[0]["start"]) if phases else None
    verify = data.get("verify", [])
    last_candidates = [parse_time(p["stop"]) for p in phases if p.get("stop")]
    last_candidates += [parse_time(v["stop"]) for v in verify]
    last = max(last_candidates) if last_candidates else first
    total = (last - first).total_seconds() if first else 0.0
    out = [f"# Tiempos de ciclo · #{data['issue']} {data['title']}", "",
           f"- Feature: #{data['feature']}",
           f"- Inicio: {phases[0]['start'] if phases else '-'}",
           f"- Duración total (primera fase hasta la última verificación): {fmt(total)}", ""]
    counts, rows, busy = {}, [], 0.0
    for phase in phases:
        if not phase.get("stop"):
            continue
        counts[phase["phase"]] = counts.get(phase["phase"], 0) + 1
        label = phase["phase"].upper() + (f" (vuelta {counts[phase['phase']]})"
                                          if counts[phase["phase"]] > 1 else "")
        wall = (parse_time(phase["stop"]) - parse_time(phase["start"])).total_seconds()
        rows.append((f"{label} · {phase['role']}", wall))
        busy += wall
    verify_seconds = sum(v["seconds"] for v in verify)
    if verify:
        rows.append((f"VERIFY · orquestador ({len(verify)} ejecución(es))", verify_seconds))
    gap = max(0.0, total - busy - verify_seconds)
    rows.append(("Orquestación y esperas entre fases (lanzar agentes, commits, CI)", gap))
    out += ["## Resumen por fase", "", table(rows, total), ""]
    counts = {}
    for phase in phases:
        analysis = phase.get("analysis")
        if not phase.get("stop"):
            continue
        counts[phase["phase"]] = counts.get(phase["phase"], 0) + 1
        label = phase["phase"].upper() + (f" (vuelta {counts[phase['phase']]})"
                                          if counts[phase["phase"]] > 1 else "")
        wall = (parse_time(phase["stop"]) - parse_time(phase["start"])).total_seconds()
        out += [f"## Desglose de {label} · {phase['role']}", ""]
        if not analysis:
            out += ["Sin transcripción del agente: solo se conoce la duración total "
                    f"({fmt(wall)}).", ""]
            continue
        detail = [(name, analysis["seconds"][name]) for name in ORDER
                  if name in analysis["seconds"]]
        out += [table(detail, wall), "",
                f"- Llamadas a herramientas: {analysis['tool_calls']} · ejecuciones de Maven: "
                f"{analysis['maven_runs']} ({fmt(analysis['maven_seconds'])}) · tokens de salida: "
                f"{analysis['output_tokens']}", ""]
    if verify:
        out += ["## Verificaciones del orquestador", "",
                "| Comando | Tiempo | Resultado |", "|---|---:|---|"]
        for item in verify:
            command = item["command"].replace("|", "\\|")
            out.append(f"| `{command[:110]}` | {fmt(item['seconds'])} | "
                       f"{'verde' if item['exit'] == 0 else 'rojo (' + str(item['exit']) + ')'} |")
        out.append("")
    out += ["> Medido con `.claude/harness/cycle_time.py`: los intervalos entre filas de la "
            "transcripción del agente se reparten en categorías sin doble conteo. «Pensamiento» y "
            "«Escritura» salen de lo que tardó en cerrarse cada bloque del modelo; no se pueden "
            "separar más. La espera por límite de uso aparece aparte.", ""]
    return "\n".join(out)

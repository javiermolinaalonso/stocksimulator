import { getForecastValidation } from "../api/client";
import type { RangeDay, RangeValidation } from "../api/client";
import { escapeHtml, query } from "../dom";
import { FORECAST_MODELS } from "../forecast/cut";
import { forecastFailure, isRetryable } from "../forecast/report";
import {
  VALIDATION_DEFAULTS,
  countCuts,
  defaultPeriod,
  parseValidationForm,
} from "../forecast/validation-form";
import type {
  ValidationErrors,
  ValidationFields,
  ValidationValues,
} from "../forecast/validation-form";
import {
  coverageRows,
  csvFileName,
  exclusionText,
  groupRows,
  missRows,
  sortedMisses,
  toCsv,
  touchText,
  widthRows,
} from "../forecast/validation-report";
import type { GroupRow } from "../forecast/validation-report";
import { formatDate, formatPrice } from "../format";

export interface ValidationSeries {
  id: string;
  pathIndex: number;
  dates: readonly string[];
}

export interface RangeValidationSection {
  element: HTMLElement;
  setSeries: (series: ValidationSeries | null) => void;
}

const VISIBLE_MISSES = 20;
const SLOW_WARNING = "Con GARCH el cálculo puede tardar varios minutos.";
const PREVIOUS_RUNNING =
  "Todavía se está terminando el cálculo anterior. Podrás validar cuando acabe.";
const SHORTER_PERIOD = "Si el cálculo tardaba mucho, prueba con un periodo más corto.";

const ERROR_FIELDS = ["from", "to", "horizon", "inner", "outer"] as const;

function field(name: (typeof ERROR_FIELDS)[number], label: string, input: string): string {
  return `
    <div class="range-field">
      <label class="path-switch">${label}<input data-role="${name}" aria-describedby="range-${name}-error" ${input} /></label>
      <p id="range-${name}-error" class="forecast-field-error" data-role="${name}-error"></p>
    </div>`;
}

const PERCENT_INPUT = 'type="number" inputmode="numeric" min="1" max="99" step="1"';

const TEMPLATE = `
  <section class="panel stat-section">
    <h2 id="range-title">Validar los rangos</h2>
    <p class="range-help">Comprueba sobre un periodo del pasado cuántas veces el precio acabó dentro de la previsión.</p>
    <form class="range-form" novalidate>
      ${field("from", "Desde", 'type="date"')}
      ${field("to", "Hasta", 'type="date"')}
      <div class="range-field">
        <label class="path-switch">Modelo<select data-role="model"></select></label>
      </div>
      ${field("horizon", "Plazo (sesiones)", 'type="number" inputmode="numeric" min="1" max="60" step="1"')}
      ${field("inner", "Intervalo interior (%)", PERCENT_INPUT)}
      ${field("outer", "Intervalo exterior (%)", PERCENT_INPUT)}
      <button type="submit" class="primary-button" data-role="submit">Validar</button>
    </form>
    <p class="range-help" data-role="estimate"></p>
  </section>
  <p class="range-progress" data-role="progress" role="status"></p>
  <div class="range-output" data-role="output"></div>
`;

function paragraph(text: string, className: string): HTMLParagraphElement {
  const element = document.createElement("p");
  element.className = className;
  element.textContent = text;
  return element;
}

function panel(title: string, ...children: Node[]): HTMLElement {
  const element = document.createElement("section");
  element.className = "panel stat-section";
  const heading = document.createElement("h3");
  heading.className = "range-heading";
  heading.textContent = title;
  element.append(heading, ...children);
  return element;
}

// Con desplazamiento propio y foco, las columnas que no caben se alcanzan también con teclado.
function table(
  label: string,
  headers: readonly string[],
  rows: readonly (readonly string[])[],
): HTMLElement {
  const wrapper = document.createElement("div");
  wrapper.className = "range-scroll";
  wrapper.tabIndex = 0;
  wrapper.setAttribute("role", "region");
  wrapper.setAttribute("aria-label", label);
  const head = headers.map((header) => `<th scope="col">${escapeHtml(header)}</th>`).join("");
  const body = rows
    .map(([first = "", ...rest]) => {
      const cells = rest.map((cell) => `<td>${escapeHtml(cell)}</td>`).join("");
      return `<tr><th scope="row">${escapeHtml(first)}</th>${cells}</tr>`;
    })
    .join("");
  wrapper.innerHTML = `<table><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table>`;
  return wrapper;
}

function download(validation: RangeValidation): void {
  const blob = new Blob([toCsv(validation.days)], { type: "text/csv;charset=utf-8" });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = csvFileName(validation);
  link.click();
  URL.revokeObjectURL(url);
}

function summaryPanel(validation: RangeValidation): HTMLElement {
  const { summary, from, to, horizon, evaluated } = validation;
  const model = FORECAST_MODELS.find((candidate) => candidate.id === validation.model);
  const context = `Del ${formatDate(from)} al ${formatDate(to)} · ${model?.label ?? validation.model} · plazo de ${horizon} ${horizon === 1 ? "sesión" : "sesiones"}`;

  const facts = document.createElement("dl");
  facts.className = "stat-facts";
  facts.innerHTML = [
    ["Días evaluados", String(evaluated)],
    ["Ventanas independientes", String(summary.independentWindows)],
  ]
    .map(([label = "", value = ""]) => `<div class="stat"><dt>${label}</dt><dd>${value}</dd></div>`)
    .join("");

  const csvButton = document.createElement("button");
  csvButton.type = "button";
  csvButton.className = "secondary-button range-action";
  csvButton.textContent = "Descargar CSV con todos los días";
  csvButton.addEventListener("click", () => download(validation));

  const excluded = exclusionText(validation.excluded);
  return panel(
    "Resumen",
    paragraph(context, "range-help"),
    facts,
    paragraph(
      "Los plazos de cortes cercanos se solapan: la evidencia la dan las ventanas independientes, no el número de días.",
      "range-help",
    ),
    table(
      "Aciertos y fallos",
      ["Cierre al vencimiento", "Veces", "Porcentaje", "Teórico"],
      coverageRows(summary, validation).map((row) => [
        row.label,
        row.count,
        row.percent,
        row.expected,
      ]),
    ),
    ...(excluded === null ? [] : [paragraph(excluded, "range-note")]),
    csvButton,
  );
}

function sizePanel(validation: RangeValidation): HTMLElement {
  const { summary, outer } = validation;
  return panel(
    "Tamaño de los fallos",
    paragraph("Distancia al borde de la banda, en % del cierre del día de corte.", "range-help"),
    table(
      "Tamaño de los fallos",
      [
        "Lado",
        "Fallos",
        "Mediana",
        "Percentil 90",
        "Máximo",
        "Más de 1 %",
        "Más de 3 %",
        "Más de 5 %",
      ],
      missRows(summary).map((row) => [
        row.label,
        row.count,
        row.median,
        row.p90,
        row.max,
        row.over1,
        row.over3,
        row.over5,
      ]),
    ),
    paragraph(
      `El precio tocó fuera de la banda del ${outer} % antes del vencimiento o en él: ${touchText(summary.touches)}.`,
      "range-note",
    ),
  );
}

function widthPanel(validation: RangeValidation): HTMLElement {
  return panel(
    "Ancho típico de la banda",
    table(
      "Ancho típico de la banda",
      ["Banda", "Hacia abajo", "Hacia arriba"],
      widthRows(validation.summary, validation).map((row) => [row.label, row.down, row.up]),
    ),
  );
}

function groupPanel(
  title: string,
  firstColumn: string,
  rows: readonly GroupRow[],
  { inner, outer }: RangeValidation,
): HTMLElement {
  return panel(
    title,
    table(
      title,
      [
        firstColumn,
        "Días",
        "Ventanas indep.",
        `Dentro ${inner} %`,
        `Solo ${outer} %`,
        "Fallo abajo",
        "Fallo arriba",
        "Toques",
      ],
      rows.map((row) => [
        row.range === null ? row.label : `${row.label} (${row.range})`,
        row.cases,
        row.independentWindows,
        row.insideInner,
        row.outerOnly,
        row.below,
        row.above,
        row.touched,
      ]),
    ),
  );
}

function missTable(days: readonly RangeDay[]): HTMLElement {
  return table(
    "Fallos ordenados por tamaño",
    ["Corte", "Vencimiento", "Lado", "Fallo", "Cierre del corte", "Banda exterior", "Cierre final"],
    days.map((day) => [
      formatDate(day.date),
      formatDate(day.expiry),
      day.position === "BELOW" ? "Abajo" : "Arriba",
      day.missPercent === null ? "—" : `${day.missPercent.toFixed(2)} %`,
      formatPrice(day.close),
      `${formatPrice(day.outerLower)} – ${formatPrice(day.outerUpper)}`,
      formatPrice(day.finalClose),
    ]),
  );
}

function missesPanel(validation: RangeValidation): HTMLElement {
  const title = "Fallos ordenados por tamaño";
  const misses = sortedMisses(validation.days);
  if (misses.length === 0) {
    return panel(
      title,
      paragraph(
        "Sin fallos: en todos los días evaluados el precio acabó dentro de la banda exterior.",
        "range-help",
      ),
    );
  }
  let list = missTable(misses.slice(0, VISIBLE_MISSES));
  const element = panel(title, list);
  if (misses.length > VISIBLE_MISSES) {
    let all = false;
    const toggle = document.createElement("button");
    toggle.type = "button";
    toggle.className = "secondary-button range-action";
    const update = () => {
      toggle.textContent = all
        ? `Ver solo los ${VISIBLE_MISSES} mayores`
        : `Ver los ${misses.length} fallos`;
      toggle.setAttribute("aria-expanded", String(all));
    };
    update();
    toggle.addEventListener("click", () => {
      all = !all;
      const next = missTable(all ? misses : misses.slice(0, VISIBLE_MISSES));
      list.replaceWith(next);
      list = next;
      update();
    });
    element.append(toggle);
  }
  return element;
}

function resultPanels(validation: RangeValidation): HTMLElement[] {
  const { years, volatility } = groupRows(validation);
  return [
    summaryPanel(validation),
    sizePanel(validation),
    widthPanel(validation),
    groupPanel("Por año", "Año", years, validation),
    groupPanel("Por volatilidad reciente", "Volatilidad de 20 sesiones", volatility, validation),
    missesPanel(validation),
  ];
}

export function createRangeValidation(): RangeValidationSection {
  const element = document.createElement("div");
  element.className = "range-validation";
  element.setAttribute("role", "region");
  element.setAttribute("aria-labelledby", "range-title");
  element.hidden = true;
  element.innerHTML = TEMPLATE;

  const form = query<HTMLFormElement>(element, "form");
  const input = (name: string) => query<HTMLInputElement>(form, `[data-role='${name}']`);
  const inputs = {
    from: input("from"),
    to: input("to"),
    horizon: input("horizon"),
    inner: input("inner"),
    outer: input("outer"),
  };
  const modelSelect = query<HTMLSelectElement>(form, "[data-role='model']");
  const submit = query<HTMLButtonElement>(form, "[data-role='submit']");
  const estimate = query<HTMLElement>(element, "[data-role='estimate']");
  const progress = query<HTMLElement>(element, "[data-role='progress']");
  const output = query<HTMLElement>(element, "[data-role='output']");

  modelSelect.append(...FORECAST_MODELS.map((m) => new Option(m.label, m.id)));

  let series: ValidationSeries | null = null;
  // Cambia con la serie: la respuesta de una serie anterior no se pinta.
  let generation = 0;
  // Sobrevive al cambio de serie porque el servidor sigue calculando la petición descartada.
  let pending = false;
  let datesEdited = false;
  let showErrors = false;

  function fields(): ValidationFields {
    return {
      from: inputs.from.value,
      to: inputs.to.value,
      model: FORECAST_MODELS.find((m) => m.id === modelSelect.value)?.id ?? FORECAST_MODELS[0]!.id,
      horizon: inputs.horizon.value,
      inner: inputs.inner.value,
      outer: inputs.outer.value,
    };
  }

  function paintErrors(errors: ValidationErrors): void {
    for (const name of ERROR_FIELDS) {
      const text = errors[name] ?? "";
      inputs[name].setAttribute("aria-invalid", String(text !== ""));
      query<HTMLElement>(form, `[data-role='${name}-error']`).textContent = text;
    }
  }

  function proposePeriod(): void {
    const horizon = Number(inputs.horizon.value);
    if (series === null || datesEdited || !Number.isInteger(horizon) || horizon < 1) {
      return;
    }
    const period = defaultPeriod(series.dates, fields().model, horizon);
    inputs.from.value = period?.from ?? "";
    inputs.to.value = period?.to ?? "";
  }

  function describeEstimate(): void {
    const result = parseValidationForm(fields());
    if (showErrors) {
      paintErrors(result.ok ? {} : result.errors);
    }
    if (series === null || !result.ok) {
      estimate.textContent = "";
      return;
    }
    const count = countCuts(series.dates, result.values);
    const days =
      count === 0
        ? "Ningún día de este periodo se puede evaluar."
        : `Se ${count === 1 ? "evaluará 1 día" : `evaluarán ${count} días`}.`;
    const slow = result.values.model === "gjr-garch-t" && count > 0 ? ` ${SLOW_WARNING}` : "";
    estimate.textContent = `${days}${slow}`;
  }

  function setProgress(text: string): void {
    progress.textContent = text;
    progress.classList.toggle("busy", text !== "");
    submit.setAttribute("aria-disabled", String(pending));
    output.setAttribute("aria-busy", String(pending));
  }

  function showFailure(error: unknown, values: ValidationValues): void {
    const failure = forecastFailure(error);
    const box = document.createElement("div");
    box.className = `panel stat-state stat-state-${failure.kind}`;
    box.setAttribute("role", "alert");
    box.append(paragraph(failure.message, ""));
    if (error instanceof TypeError) {
      box.append(paragraph(SHORTER_PERIOD, ""));
    }
    if (failure.kind === "error" && isRetryable(error)) {
      const retry = document.createElement("button");
      retry.type = "button";
      retry.className = "retry-button";
      retry.textContent = "Reintentar";
      retry.addEventListener("click", () => void run(values));
      box.append(retry);
    }
    output.replaceChildren(box);
  }

  async function run(values: ValidationValues): Promise<void> {
    if (series === null || pending) {
      return;
    }
    const current = generation;
    const { id, pathIndex, dates } = series;
    const count = countCuts(dates, values);
    pending = true;
    output.replaceChildren();
    const slow = values.model === "gjr-garch-t" ? ` ${SLOW_WARNING}` : "";
    setProgress(
      `Calculando… ${count === 1 ? "1 día" : `${count} días`} por evaluar.${slow} No cierres ni recargues la página.`,
    );

    let validation: RangeValidation | null = null;
    let failure: unknown;
    try {
      validation = await getForecastValidation(id, pathIndex, values);
    } catch (error) {
      failure = error;
    }
    pending = false;
    setProgress("");
    if (current !== generation) {
      return;
    }
    if (validation === null) {
      showFailure(failure, values);
      return;
    }
    output.replaceChildren(...resultPanels(validation));
    progress.textContent = `Validación calculada: ${validation.evaluated} días evaluados.`;
  }

  function setSeries(next: ValidationSeries | null): void {
    generation += 1;
    series = next;
    element.hidden = next === null;
    output.replaceChildren();
    datesEdited = false;
    showErrors = false;
    paintErrors({});
    modelSelect.value = VALIDATION_DEFAULTS.model;
    inputs.horizon.value = String(VALIDATION_DEFAULTS.horizon);
    inputs.inner.value = String(VALIDATION_DEFAULTS.inner);
    inputs.outer.value = String(VALIDATION_DEFAULTS.outer);
    for (const date of [inputs.from, inputs.to]) {
      date.value = "";
      date.min = next?.dates[0] ?? "";
      date.max = next?.dates.at(-1) ?? "";
    }
    proposePeriod();
    describeEstimate();
    setProgress(pending ? PREVIOUS_RUNNING : "");
  }

  form.addEventListener("input", (event) => {
    if (event.target === inputs.from || event.target === inputs.to) {
      datesEdited = true;
    } else {
      proposePeriod();
    }
    describeEstimate();
  });
  form.addEventListener("submit", (event) => {
    event.preventDefault();
    if (pending) {
      return;
    }
    const result = parseValidationForm(fields());
    showErrors = true;
    paintErrors(result.ok ? {} : result.errors);
    if (result.ok) {
      void run(result.values);
    } else {
      ERROR_FIELDS.map((name) => inputs[name])
        .find((candidate) => candidate.getAttribute("aria-invalid") === "true")
        ?.focus();
    }
  });

  return { element, setSeries };
}

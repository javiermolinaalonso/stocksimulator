import { ApiError, getForecast, getSimulation, listSimulations } from "../api/client";
import type { Candle, Forecast, SimulationResponse, SimulationSummary } from "../api/client";
import { REAL_TAG, isReal } from "../asset/source";
import type { Fact } from "../asset/source";
import { loadDesign } from "../designs";
import { escapeHtml, query } from "../dom";
import {
  DEFAULT_HORIZON,
  FORECAST_MODELS,
  allowedCuts,
  cutLimits,
  historyShown,
  historyUpTo,
  insufficientHistoryMessage,
  moveCut,
  parseHorizon,
  resolveCut,
} from "../forecast/cut";
import type { ForecastModel } from "../forecast/cut";
import { forecastFacts, forecastFailure, isRetryable, parameterRows } from "../forecast/report";
import { formatDate } from "../format";
import { sessionOptions } from "../options/chain";
import { DEFAULT_VIEW, forecastingHash, hashFor } from "../router";
import type { ForecastingRoute } from "../router";
import { candlesAt } from "../series";
import { MISSING_MESSAGE, isStockId } from "../statistics/report";
import { createPriceFanChart, createVolatilityFanChart } from "./forecast-charts";
import { createRangeValidation } from "./range-validation";

const TITLE = "Forecasting";
const BACK_LABEL = "Volver a la aplicación";
const LIST_LOADING = "Cargando acciones…";
const LIST_ERROR = "No se pudieron cargar las acciones. Inténtalo de nuevo.";
const NO_STOCKS = "Todavía no hay acciones. Genera o importa una para ver su predicción.";
const CHOOSE_STOCK = "Elige una acción para ver su predicción.";
const STOCK_LOADING = "Cargando la acción…";
const STOCK_ERROR = "No se pudo cargar la acción. Inténtalo de nuevo.";
const NO_SESSIONS = "Esta acción no tiene sesiones.";
const CALCULATING = "Calculando la predicción…";
const HORIZON_ERROR = "Escribe un número entero de sesiones entre 1 y 60.";

type MessageKind = "empty" | "error" | "note";

interface MessageActions {
  back?: boolean;
  retry?: (() => void) | undefined;
}

function message(text: string, kind: MessageKind, actions: MessageActions = {}): HTMLElement {
  const wrapper = document.createElement("div");
  wrapper.className = `panel stat-state stat-state-${kind}`;
  if (kind === "error") {
    wrapper.setAttribute("role", "alert");
  }
  const paragraph = document.createElement("p");
  paragraph.textContent = text;
  wrapper.append(paragraph);
  if (actions.back === true) {
    const link = document.createElement("a");
    link.href = hashFor(DEFAULT_VIEW);
    link.textContent = BACK_LABEL;
    wrapper.append(link);
  }
  const { retry } = actions;
  if (retry !== undefined) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = "retry-button";
    button.textContent = "Reintentar";
    button.addEventListener("click", retry);
    wrapper.append(button);
  }
  return wrapper;
}

function stockLabel(stock: SimulationSummary): string {
  return isReal(stock) ? `${stock.ticker} · ${REAL_TAG}` : stock.ticker;
}

function factList(facts: readonly Fact[]): HTMLElement {
  const list = document.createElement("dl");
  list.className = "panel stat-facts forecast-facts";
  list.innerHTML = facts
    .map(
      (fact) =>
        `<div class="stat"><dt>${escapeHtml(fact.label)}</dt><dd>${escapeHtml(fact.value)}</dd></div>`,
    )
    .join("");
  return list;
}

function parameterTable(forecast: Forecast): HTMLElement {
  const section = document.createElement("section");
  section.className = "panel stat-section";
  const rows = parameterRows(forecast)
    .map(
      (row) =>
        `<tr><th scope="row">${escapeHtml(row.label)}</th><td>${escapeHtml(row.value)}</td></tr>`,
    )
    .join("");
  section.innerHTML = `<h2>Parámetros estimados</h2><table><thead><tr><th scope="col">Parámetro</th><th scope="col">Valor</th></tr></thead><tbody>${rows}</tbody></table>`;
  return section;
}

const CONTROLS = `
  <div class="forecast-controls">
    <label class="path-switch">Acción<select data-role="stock"></select></label>
    <div class="forecast-controls" data-role="settings" hidden>
      <label class="path-switch" data-role="path-field">Trayectoria<select data-role="path"></select></label>
      <label class="path-switch">Corte<select data-role="cut"></select></label>
      <div class="forecast-steps" role="group" aria-label="Mover la fecha de corte">
        <button type="button" class="secondary-button" data-role="previous">Día anterior</button>
        <button type="button" class="secondary-button" data-role="next">Siguiente día</button>
      </div>
      <label class="path-switch">Modelo<select data-role="model"></select></label>
      <div class="forecast-horizon">
        <label class="path-switch">Horizonte<input data-role="horizon" type="number" inputmode="numeric" min="1" max="60" step="1" aria-describedby="forecast-horizon-error" />sesiones</label>
        <p id="forecast-horizon-error" class="forecast-field-error" data-role="horizon-error" role="alert"></p>
      </div>
    </div>
  </div>
  <p class="forecast-progress" data-role="progress" role="status"></p>
`;

export function mountForecastingPage(root: HTMLElement, route: ForecastingRoute): void {
  root.innerHTML = `
    <div class="app-shell statistics-page forecast-page">
      <header class="topbar">
        <div class="brand">
          <span class="brand-mark" aria-hidden="true">◆</span>
          <span class="brand-name">Stock Simulator</span>
          <span class="brand-tag">${TITLE}</span>
        </div>
        <a class="secondary-button stat-back" href="${hashFor(DEFAULT_VIEW)}">${BACK_LABEL}</a>
      </header>
      <main class="stat-main" data-role="content"></main>
    </div>
  `;
  const content = query<HTMLElement>(root, "[data-role='content']");
  const applyDesign = () => {
    document.documentElement.dataset.design = loadDesign();
  };
  applyDesign();
  window.addEventListener("storage", applyDesign);

  const header = document.createElement("section");
  header.className = "panel stat-header";
  header.innerHTML = `<h1>${TITLE}</h1>${CONTROLS}`;
  const status = document.createElement("div");
  status.className = "forecast-status";
  status.setAttribute("aria-live", "polite");
  const data = document.createElement("div");
  data.className = "forecast-data";
  const validation = createRangeValidation();

  const stockSelect = query<HTMLSelectElement>(header, "[data-role='stock']");
  const settings = query<HTMLElement>(header, "[data-role='settings']");
  const pathField = query<HTMLElement>(header, "[data-role='path-field']");
  const pathSelect = query<HTMLSelectElement>(header, "[data-role='path']");
  const cutSelect = query<HTMLSelectElement>(header, "[data-role='cut']");
  const previous = query<HTMLButtonElement>(header, "[data-role='previous']");
  const next = query<HTMLButtonElement>(header, "[data-role='next']");
  const modelSelect = query<HTMLSelectElement>(header, "[data-role='model']");
  const horizonInput = query<HTMLInputElement>(header, "[data-role='horizon']");
  const horizonError = query<HTMLElement>(header, "[data-role='horizon-error']");
  const progress = query<HTMLElement>(header, "[data-role='progress']");

  modelSelect.append(...FORECAST_MODELS.map((m) => new Option(m.label, m.id)));
  horizonInput.value = String(DEFAULT_HORIZON);

  let model: ForecastModel = FORECAST_MODELS[0]!;
  let horizon = DEFAULT_HORIZON;
  let detail: SimulationResponse | null = null;
  let pathIndex = 0;
  let session: string | null = null;
  // Descarta respuestas viejas: se puede avanzar más rápido de lo que responde la estimación.
  let runCounter = 0;

  function candles(): Candle[] {
    return detail === null ? [] : candlesAt(detail.paths, pathIndex);
  }

  function showValidation(): void {
    if (detail !== null) {
      const dates = candles().map((candle) => candle.date);
      validation.setSeries({ id: detail.id, pathIndex, dates });
    }
  }

  function setBusy(busy: boolean, text: string): void {
    data.setAttribute("aria-busy", String(busy));
    progress.classList.toggle("busy", busy);
    progress.textContent = text;
  }

  async function start(): Promise<void> {
    content.replaceChildren(message(LIST_LOADING, "note"));
    let stocks: SimulationSummary[];
    try {
      stocks = await listSimulations();
    } catch {
      content.replaceChildren(message(LIST_ERROR, "error", { retry: () => void start() }));
      return;
    }
    if (stocks.length === 0) {
      content.replaceChildren(message(NO_STOCKS, "empty", { back: true }));
      return;
    }
    stockSelect.replaceChildren(
      new Option("Elige una acción", ""),
      ...stocks.map((stock) => new Option(stockLabel(stock), stock.id)),
    );
    stockSelect.options[0]!.disabled = true;
    content.replaceChildren(header, status, data, validation.element);
    if (route.id === null) {
      stockSelect.value = "";
      status.replaceChildren(message(CHOOSE_STOCK, "empty"));
      return;
    }
    stockSelect.value = stocks.some((stock) => stock.id === route.id) ? route.id : "";
    await selectStock(route.id, route.pathIndex, route.session);
  }

  async function selectStock(
    id: string,
    requestedPath: number,
    requestedSession: string | null,
  ): Promise<void> {
    runCounter += 1;
    const run = runCounter;
    detail = null;
    validation.setSeries(null);
    settings.hidden = true;
    status.replaceChildren();
    data.replaceChildren();
    document.title = TITLE;
    if (!isStockId(id)) {
      setBusy(false, "");
      status.replaceChildren(message(MISSING_MESSAGE, "empty", { back: true }));
      return;
    }
    setBusy(true, STOCK_LOADING);
    let loaded: SimulationResponse;
    try {
      loaded = await getSimulation(id);
    } catch (error) {
      if (run !== runCounter) {
        return;
      }
      setBusy(false, "");
      const missing = error instanceof ApiError && error.status === 404;
      status.replaceChildren(
        missing
          ? message(MISSING_MESSAGE, "empty", { back: true })
          : message(STOCK_ERROR, "error", {
              retry: () => void selectStock(id, requestedPath, requestedSession),
            }),
      );
      return;
    }
    if (run !== runCounter) {
      return;
    }
    detail = loaded;
    pathIndex = requestedPath < loaded.paths.length ? requestedPath : 0;
    session = requestedSession;
    document.title = `${TITLE} · ${loaded.ticker}`;
    pathSelect.replaceChildren(
      ...loaded.paths.map((_, index) => new Option(`Camino ${index + 1}`, String(index))),
    );
    pathSelect.value = String(pathIndex);
    pathField.hidden = loaded.paths.length <= 1;
    cutSelect.replaceChildren();
    settings.hidden = false;
    showValidation();
    await refresh();
  }

  function syncCutControls(cuts: readonly string[], cut: string | null): void {
    // Con miles de sesiones, reconstruir la lista en cada paso se nota.
    if (cutSelect.length !== cuts.length || cutSelect.options[0]?.value !== cuts.at(-1)) {
      cutSelect.replaceChildren(
        ...sessionOptions(cuts).map((option) => new Option(option.label, option.value)),
      );
    }
    cutSelect.disabled = cut === null;
    cutSelect.value = cut ?? "";
    const limits = cut === null ? { canGoBack: false, canGoForward: false } : cutLimits(cuts, cut);
    // aria-disabled y no disabled: un botón deshabilitado perdería el foco al llegar al extremo.
    previous.setAttribute("aria-disabled", String(!limits.canGoBack));
    next.setAttribute("aria-disabled", String(!limits.canGoForward));
  }

  function renderCharts(history: Candle[], forecast: Forecast | null): void {
    const steps = forecast?.steps ?? [];
    const charts = [
      createPriceFanChart(history, steps),
      createVolatilityFanChart(history, steps),
    ].filter((chart) => chart !== null);
    const panels = charts.map((chart) => {
      const panel = document.createElement("section");
      panel.className = "panel stat-section";
      panel.append(chart);
      return panel;
    });
    if (forecast === null) {
      data.replaceChildren(...panels);
      return;
    }
    const extra = [factList(forecastFacts(forecast))];
    if (forecast.model === "gjr-garch-t") {
      extra.push(parameterTable(forecast));
    }
    data.replaceChildren(...panels, ...extra);
  }

  async function refresh(): Promise<void> {
    if (detail === null) {
      return;
    }
    runCounter += 1;
    const run = runCounter;
    const { id } = detail;
    const series = candles();
    const dates = series.map((candle) => candle.date);
    const cuts = allowedCuts(dates, model.id);
    const cut = resolveCut(dates, model.id, session);
    syncCutControls(cuts, cut);
    status.replaceChildren();

    if (cut === null) {
      setBusy(false, "");
      history.replaceState(null, "", forecastingHash(id, pathIndex, session));
      renderCharts(historyShown(series, session), null);
      const text =
        series.length === 0 ? NO_SESSIONS : insufficientHistoryMessage(model.id, series.length);
      status.replaceChildren(message(text, "error"));
      return;
    }

    if (session !== null && session !== cut && dates.includes(session)) {
      status.replaceChildren(
        message(
          `El modelo ${model.label} necesita ${model.minSessions} sesiones: la fecha de corte ha pasado al ${formatDate(cut)}, la primera permitida.`,
          "note",
        ),
      );
    }
    session = cut;
    history.replaceState(null, "", forecastingHash(id, pathIndex, cut));
    const visible = historyUpTo(series, cut);
    renderCharts(visible, null);
    setBusy(true, CALCULATING);

    let forecast: Forecast;
    try {
      forecast = await getForecast(id, pathIndex, cut, model.id, horizon);
    } catch (error) {
      if (run !== runCounter) {
        return;
      }
      setBusy(false, "");
      const failure = forecastFailure(error);
      const retry = isRetryable(error) ? () => void refresh() : undefined;
      status.append(
        message(failure.message, failure.kind, { back: failure.kind === "empty", retry }),
      );
      return;
    }
    if (run !== runCounter) {
      return;
    }
    renderCharts(visible, forecast);
    setBusy(false, `Predicción calculada con corte el ${formatDate(cut)}.`);
  }

  function step(direction: 1 | -1): void {
    if (detail === null || session === null) {
      return;
    }
    const dates = candles().map((candle) => candle.date);
    const cuts = allowedCuts(dates, model.id);
    if (!cuts.includes(session)) {
      return;
    }
    const moved = moveCut(cuts, session, direction);
    if (moved !== session) {
      session = moved;
      void refresh();
    }
  }

  stockSelect.addEventListener("change", () => {
    const id = stockSelect.value;
    history.replaceState(null, "", forecastingHash(id, 0, null));
    void selectStock(id, 0, null);
  });
  pathSelect.addEventListener("change", () => {
    pathIndex = Number(pathSelect.value);
    showValidation();
    void refresh();
  });
  cutSelect.addEventListener("change", () => {
    session = cutSelect.value;
    void refresh();
  });
  previous.addEventListener("click", () => step(-1));
  next.addEventListener("click", () => step(1));
  modelSelect.addEventListener("change", () => {
    model = FORECAST_MODELS.find((m) => m.id === modelSelect.value) ?? model;
    void refresh();
  });
  horizonInput.addEventListener("change", () => {
    const parsed = parseHorizon(horizonInput.value);
    horizonInput.setAttribute("aria-invalid", String(parsed === null));
    horizonError.textContent = parsed === null ? HORIZON_ERROR : "";
    if (parsed !== null) {
      horizon = parsed;
      void refresh();
    }
  });

  void start();
}

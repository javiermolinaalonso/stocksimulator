import {
  ApiError,
  listStrategies,
  runStrategyScenario,
  runStrategySimulation,
  type StrategySimulationRequest,
  type StrategySimulationResponse,
} from "../api/client";
import { toModelRequest, validateModelValues } from "../asset/model";
import {
  type AssetFieldName,
  type ErrorOrigin,
  MAX_PATHS,
  opensAdvancedSettings,
  parseAssetParameters,
} from "../asset/params";
import { fieldErrorsFromProblem, validateForm } from "../backtest/form";
import { fieldErrorsFromProblem as modelErrorsFromProblem } from "../parameters";
import { buildOverlay } from "../backtest/chart-overlay";
import { query } from "../dom";
import { scenarioTitle, toChartDetail } from "../strategy-simulation/scenario-chart";
import {
  STRATEGY_SIMULATION_DEFAULTS,
  configSummary,
  loadingMessage,
  simulationErrorMessage,
  toSimulationConfig,
  type SimulationConfig,
} from "../strategy-simulation/config";
import { nextSeed } from "../asset/seed";
import { assetFieldsMarkup, bindAdvancedSettings, showAssetFieldErrors } from "./asset-fields";
import { createBacktestResults } from "./backtest-results";
import { createChartPanel, type ChartPanel } from "./chart-panel";
import { createModelFields } from "./model-fields";
import { createScenarioTable, type ScenarioTable } from "./scenario-table";
import { createStrategyFields } from "./strategy-fields";
import { createStrategySummary } from "./strategy-summary";

export interface StrategySimulationView {
  element: HTMLElement;
  redraw(): void;
}

const ID_PREFIX = "strategy-";

export function createStrategySimulationView(): StrategySimulationView {
  const element = document.createElement("main");
  element.className = "strategy-view";
  element.setAttribute("aria-label", "Simulación de estrategias");
  element.innerHTML = `
    <aside class="panel strategy-config" aria-label="Configuración">
      <header class="panel-head">
        <h2>Configuración</h2>
        <button type="button" class="collapse-button" data-role="collapse"
                aria-expanded="true" aria-controls="strategy-config-body"
                aria-label="Plegar configuración" title="Plegar configuración">««</button>
      </header>
      <div class="strategy-config-body" id="strategy-config-body" data-role="strategy-config"></div>
      <dl class="config-summary" data-role="summary" hidden></dl>
    </aside>
    <section class="panel strategy-results" aria-label="Resultados" aria-live="polite">
      <header class="panel-head">
        <h2>Resultados</h2>
      </header>
      <div class="strategy-results-body" data-role="strategy-results">
        <p class="empty-state">Aún no hay resultados. Configura y pulsa «Simular».</p>
      </div>
    </section>
  `;

  const configSlot = query<HTMLElement>(element, "[data-role='strategy-config']");
  const resultsSlot = query<HTMLElement>(element, "[data-role='strategy-results']");
  const summary = query<HTMLElement>(element, "[data-role='summary']");
  const collapse = query<HTMLButtonElement>(element, "[data-role='collapse']");
  let scenarioChart: ChartPanel | null = null;
  let lastSeed: number | null = null;
  let batchSeed: number | null = null;

  const form = document.createElement("form");
  form.className = "create-form strategy-form";
  form.noValidate = true;
  form.innerHTML = `
    <fieldset class="strategy-fieldset" data-role="fieldset">
      <legend class="visually-hidden">Parámetros de la simulación</legend>
      <div class="asset-fields">${assetFieldsMarkup(ID_PREFIX, STRATEGY_SIMULATION_DEFAULTS)}</div>
      <div data-role="strategy-fields"></div>
    </fieldset>
    <p class="form-error" role="alert" hidden></p>
    <button type="submit" class="primary-button"></button>
  `;
  configSlot.append(form);

  const fieldset = query<HTMLFieldSetElement>(form, "[data-role='fieldset']");
  const error = query<HTMLParagraphElement>(form, ".form-error");
  const button = query<HTMLButtonElement>(form, "button[type='submit']");
  const pathsInput = query<HTMLInputElement>(form, "input[name='paths']");

  const model = createModelFields(ID_PREFIX);
  query<HTMLElement>(form, "[data-role='model-fields']").append(model.element);
  query<HTMLElement>(form, "[data-role='profile-field']").append(model.profileElement);
  const fields = createStrategyFields({ idPrefix: ID_PREFIX, onRetry: () => void loadCatalog() });
  query<HTMLElement>(form, "[data-role='strategy-fields']").append(fields.element);

  const advanced = bindAdvancedSettings(form);

  updateButtonLabel();

  pathsInput.addEventListener("input", updateButtonLabel);
  collapse.addEventListener("click", () => {
    const collapsing = !element.classList.contains("is-collapsed");
    if (collapsing) {
      const current = currentRequest();
      if (current !== null) {
        renderSummary(current);
      }
    }
    setCollapsed(collapsing);
  });
  form.addEventListener("submit", (event) => {
    event.preventDefault();
    void submit();
  });

  async function loadCatalog(): Promise<void> {
    fields.setCatalog({ kind: "loading" });
    try {
      fields.setCatalog({ kind: "ready", strategies: await listStrategies() });
    } catch (failure) {
      const message = failure instanceof Error ? failure.message : "error desconocido";
      fields.setCatalog({ kind: "error", message });
    }
  }

  async function submit(): Promise<void> {
    showError(null);
    const config = readConfig();
    if (config === null) {
      return;
    }
    lastSeed = nextSeed(lastSeed);
    // Los escenarios a demanda reutilizan esta misma petición, con la semilla del lote.
    const request: StrategySimulationRequest = { ...config, seed: lastSeed };
    // El fieldset deshabilitado le quita el foco al botón, así que se anota antes.
    const hadFocus = configSlot.contains(document.activeElement);
    setBusy(true, request.paths);
    try {
      const response = await runStrategySimulation(request);
      const detail = createDetailSlot(
        response,
        request,
        fields.selected()?.name ?? request.strategy.strategyId,
      );
      scenarioChart = detail.chartPanel;
      resultsSlot.replaceChildren(createStrategySummary(response), detail.slot);
      detail.table.select(0);
      batchSeed = request.seed ?? null;
      renderSummary(request);
      setCollapsed(true, hadFocus);
    } catch (failure) {
      scenarioChart = null;
      batchSeed = null;
      // Un campo deshabilitado no admite foco: se rehabilita antes de enfocar el error del servidor.
      // setBusy sustituye resultsSlot, así que va antes de pintar la nota vacía.
      setBusy(false, request.paths);
      resultsSlot.replaceChildren(emptyNote());
      showFailure(failure);
    } finally {
      setBusy(false, request.paths);
    }
  }

  function readConfig(): SimulationConfig | null {
    const assetErrors: Partial<Record<AssetFieldName, string>> = {};
    const parsed = parseAssetParameters(
      (name) => query<HTMLInputElement>(form, `[name='${name}']`).value,
    );
    if (!parsed.ok) {
      assetErrors[parsed.field] = parsed.message;
    }
    showAssetFieldErrors(form, assetErrors);

    const priceModel = model.selected();
    const modelValues = model.read();
    if (priceModel === null || modelValues === null) {
      model.showErrors({});
      openFor("model");
      showError("Elige un modelo para simular.");
      return null;
    }
    const modelErrors = validateModelValues(priceModel, modelValues);
    model.showErrors(modelErrors);

    const strategy = fields.selected();
    const values = fields.read();
    if (strategy === null || values === null) {
      fields.showErrors({});
      showError("Elige una estrategia para simular.");
      return null;
    }
    const strategyErrors = validateForm(strategy, values);
    fields.showErrors(strategyErrors);

    // Se abre aunque el foco vaya a otro campo: los errores pintados en el panel cerrado quedarían ocultos.
    const invalidModel = Object.keys(modelErrors).at(0);
    if (invalidModel !== undefined) {
      openFor("model");
    }
    if (!parsed.ok) {
      openFor(parsed.field);
      query<HTMLElement>(form, `[name='${parsed.field}']`).focus();
      return null;
    }
    if (invalidModel !== undefined) {
      model.focusField(invalidModel);
      return null;
    }
    const firstInvalid = Object.keys(strategyErrors).at(0);
    if (firstInvalid !== undefined) {
      fields.focusField(firstInvalid);
      return null;
    }
    return toSimulationConfig(
      parsed.value,
      toModelRequest(priceModel, modelValues),
      strategy.id,
      values,
    );
  }

  function currentRequest(): SimulationConfig | null {
    const parsed = parseAssetParameters(
      (name) => query<HTMLInputElement>(form, `[name='${name}']`).value,
    );
    const priceModel = model.selected();
    const modelValues = model.read();
    const strategy = fields.selected();
    const values = fields.read();
    if (
      !parsed.ok ||
      priceModel === null ||
      modelValues === null ||
      strategy === null ||
      values === null
    ) {
      return null;
    }
    if (
      Object.keys(validateModelValues(priceModel, modelValues)).length > 0 ||
      Object.keys(validateForm(strategy, values)).length > 0
    ) {
      return null;
    }
    return toSimulationConfig(
      parsed.value,
      toModelRequest(priceModel, modelValues),
      strategy.id,
      values,
    );
  }

  function showFailure(failure: unknown): void {
    const strategy = fields.selected();
    const priceModel = model.selected();
    if (failure instanceof ApiError) {
      const modelErrors =
        priceModel === null ? {} : modelErrorsFromProblem(priceModel.parameters, failure);
      const firstModel = Object.keys(modelErrors).at(0);
      if (firstModel !== undefined) {
        model.showErrors(modelErrors);
        openFor("model");
        model.focusField(firstModel);
        return;
      }
      const fieldErrors = strategy === null ? {} : fieldErrorsFromProblem(strategy, failure);
      const first = Object.keys(fieldErrors).at(0);
      if (first !== undefined) {
        fields.showErrors(fieldErrors);
        fields.focusField(first);
        return;
      }
    }
    // Sin campo al que apuntar (límite excedido, fallo de red o del servidor): mensaje general.
    // El servidor responde en inglés fuera de los errores de parámetro, así que no se muestra su detail.
    showError(simulationErrorMessage(failure));
  }

  function openFor(origin: ErrorOrigin): void {
    if (opensAdvancedSettings(origin)) {
      advanced.open();
    }
  }

  function showError(message: string | null): void {
    error.hidden = message === null;
    error.textContent = message ?? "";
  }

  function setBusy(busy: boolean, paths: number): void {
    fieldset.disabled = busy;
    fields.setDisabled(busy);
    model.setDisabled(busy);
    advanced.setDisabled(busy);
    button.disabled = busy;
    form.setAttribute("aria-busy", String(busy));
    if (busy) {
      button.textContent = loadingMessage(paths);
      resultsSlot.replaceChildren(resultsNote(loadingMessage(paths), "status"));
    } else {
      updateButtonLabel();
    }
  }

  function updateButtonLabel(): void {
    const paths = Number(pathsInput.value);
    const valid = Number.isInteger(paths) && paths >= 1 && paths <= MAX_PATHS;
    button.textContent = !valid
      ? "Simular escenarios"
      : paths === 1
        ? "Simular 1 escenario"
        : `Simular ${paths} escenarios`;
  }

  function renderSummary(request: SimulationConfig): void {
    const priceModel = model.selected();
    if (priceModel === null) {
      return;
    }
    const name = fields.selected()?.name ?? request.strategy.strategyId;
    summary.replaceChildren(
      ...configSummary(request, name, priceModel, batchSeed).map(({ label, value }) => {
        const item = document.createElement("div");
        const term = document.createElement("dt");
        term.textContent = label;
        const detail = document.createElement("dd");
        detail.textContent = value;
        item.append(term, detail);
        return item;
      }),
    );
  }

  function setCollapsed(
    collapsed: boolean,
    hadFocus = configSlot.contains(document.activeElement),
  ): void {
    element.classList.toggle("is-collapsed", collapsed);
    configSlot.hidden = collapsed;
    summary.hidden = !collapsed || summary.childElementCount === 0;
    collapse.textContent = collapsed ? "»»" : "««";
    collapse.setAttribute("aria-expanded", String(!collapsed));
    const label = collapsed ? "Mostrar configuración" : "Plegar configuración";
    collapse.setAttribute("aria-label", label);
    collapse.title = label;
    if (collapsed && hadFocus) {
      collapse.focus();
    }
  }

  void loadCatalog();

  return { element, redraw: () => scenarioChart?.redraw() };
}

function createDetailSlot(
  response: StrategySimulationResponse,
  request: StrategySimulationRequest,
  strategyName: string,
): { slot: HTMLElement; table: ScenarioTable; chartPanel: ChartPanel } {
  const slot = document.createElement("div");
  slot.className = "strategy-detail";
  slot.dataset["role"] = "strategy-detail";
  const table = createScenarioTable(response.scenarios);
  const detail = document.createElement("section");
  detail.className = "scenario-detail";
  detail.dataset["role"] = "scenario-detail";
  detail.setAttribute("aria-label", "Detalle del escenario");
  detail.innerHTML = `
    <h3 class="results-title scenario-detail-title" data-role="detail-title" hidden></h3>
    <p class="empty-state" data-role="detail-status">Selecciona un escenario para ver su gráfico</p>
    <div class="scenario-detail-body" data-role="detail-body" hidden></div>
  `;
  const title = query<HTMLElement>(detail, "[data-role='detail-title']");
  const status = query<HTMLElement>(detail, "[data-role='detail-status']");
  const body = query<HTMLElement>(detail, "[data-role='detail-body']");
  const chartPanel = createChartPanel(() => {});
  const results = createBacktestResults();
  body.append(chartPanel.element, results.element);
  slot.append(table.element, detail);

  // Descarta las respuestas de escenarios que ya no son el seleccionado.
  let latest = 0;

  function showStatus(text: string, kind: "status" | "alert"): void {
    status.hidden = false;
    status.className = kind === "alert" ? "empty-state results-error" : "empty-state";
    status.setAttribute("role", kind);
    status.textContent = text;
    body.hidden = true;
  }

  async function select(index: number): Promise<void> {
    const ticket = ++latest;
    title.hidden = false;
    title.textContent = `Escenario ${index + 1}`;
    detail.setAttribute("aria-busy", "true");
    chartPanel.setOverlay({ lines: [], markers: [] });
    showStatus("Cargando escenario…", "status");
    try {
      const scenario = await runStrategyScenario(index, request);
      if (ticket !== latest) {
        return;
      }
      title.textContent = scenarioTitle(scenario);
      chartPanel.render(toChartDetail(request, scenario), 0);
      chartPanel.setOverlay(buildOverlay(scenario.candles, scenario));
      results.render({ kind: "ready", response: scenario, strategyName });
      status.hidden = true;
      body.hidden = false;
    } catch {
      if (ticket !== latest) {
        return;
      }
      showStatus("No se pudo cargar el escenario.", "alert");
      const retry = document.createElement("button");
      retry.type = "button";
      retry.className = "retry-button";
      retry.textContent = "Reintentar";
      retry.addEventListener("click", () => void select(index));
      status.append(" ", retry);
    } finally {
      if (ticket === latest) {
        detail.setAttribute("aria-busy", "false");
      }
    }
  }

  table.onSelect((index) => void select(index));
  return { slot, table, chartPanel };
}

function resultsNote(text: string, role?: string): HTMLParagraphElement {
  const note = document.createElement("p");
  note.className = "empty-state";
  note.textContent = text;
  if (role !== undefined) {
    note.setAttribute("role", role);
  }
  return note;
}

function emptyNote(): HTMLParagraphElement {
  return resultsNote("Aún no hay resultados. Configura y pulsa «Simular».");
}

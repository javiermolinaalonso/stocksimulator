import {
  ApiError,
  listStrategies,
  runStrategySimulation,
  type StrategySimulationRequest,
  type StrategySimulationResponse,
} from "../api/client";
import { type AssetFieldName, MAX_PATHS, parseAssetParameters } from "../asset/params";
import { fieldErrorsFromProblem, validateForm } from "../backtest/form";
import { query } from "../dom";
import {
  STRATEGY_SIMULATION_DEFAULTS,
  configSummary,
  loadingMessage,
  simulationErrorMessage,
  toSimulationRequest,
} from "../strategy-simulation/config";
import { assetFieldsMarkup } from "./asset-fields";
import { createScenarioTable } from "./scenario-table";
import { createStrategyFields } from "./strategy-fields";
import { createStrategySummary } from "./strategy-summary";

export type SimulationResultListener = (
  response: StrategySimulationResponse,
  request: StrategySimulationRequest,
) => void;

export interface StrategySimulationView {
  element: HTMLElement;
  configSlot: HTMLElement;
  resultsSlot: HTMLElement;
  // #30-#32 pintan los resultados en resultsSlot al recibir la respuesta.
  onResult(listener: SimulationResultListener): void;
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
  const listeners: SimulationResultListener[] = [];

  const form = document.createElement("form");
  form.className = "create-form strategy-form";
  form.noValidate = true;
  form.innerHTML = `
    <fieldset class="strategy-fieldset" data-role="fieldset">
      <legend class="visually-hidden">Parámetros de la simulación</legend>
      <div class="field-grid asset-grid">${assetFieldsMarkup(ID_PREFIX, STRATEGY_SIMULATION_DEFAULTS)}</div>
      <div data-role="strategy-fields"></div>
    </fieldset>
    <p class="form-error" role="alert" hidden></p>
    <button type="submit" class="primary-button"></button>
  `;
  configSlot.append(form);

  const fieldset = query<HTMLFieldSetElement>(form, "[data-role='fieldset']");
  const error = query<HTMLParagraphElement>(form, ".form-error");
  const button = query<HTMLButtonElement>(form, "button[type='submit']");
  const seedInput = query<HTMLInputElement>(form, "input[name='seed']");
  const pathsInput = query<HTMLInputElement>(form, "input[name='paths']");
  const dice = query<HTMLButtonElement>(form, "[data-role='random-seed']");

  const fields = createStrategyFields({ idPrefix: ID_PREFIX, onRetry: () => void loadCatalog() });
  query<HTMLElement>(form, "[data-role='strategy-fields']").append(fields.element);

  seedInput.value = String(randomSeed());
  updateButtonLabel();

  dice.addEventListener("click", () => {
    seedInput.value = String(differentSeed(Number(seedInput.value)));
  });
  pathsInput.addEventListener("input", updateButtonLabel);
  collapse.addEventListener("click", () =>
    setCollapsed(!element.classList.contains("is-collapsed")),
  );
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
    const request = readRequest();
    if (request === null) {
      return;
    }
    setBusy(true, request.paths);
    try {
      const response = await runStrategySimulation(request);
      resultsSlot.replaceChildren(createStrategySummary(response), createDetailSlot(response));
      renderSummary(request);
      setCollapsed(true);
      for (const listener of listeners) {
        listener(response, request);
      }
    } catch (failure) {
      resultsSlot.replaceChildren(emptyNote());
      showFailure(failure);
    } finally {
      setBusy(false, request.paths);
    }
  }

  function readRequest(): StrategySimulationRequest | null {
    const assetErrors: Partial<Record<AssetFieldName, string>> = {};
    const parsed = parseAssetParameters(
      (name) => query<HTMLInputElement>(form, `[name='${name}']`).value,
    );
    if (!parsed.ok) {
      assetErrors[parsed.field] = parsed.message;
    }
    showAssetErrors(assetErrors);

    const strategy = fields.selected();
    const values = fields.read();
    if (strategy === null || values === null) {
      fields.showErrors({});
      showError("Elige una estrategia para simular.");
      return null;
    }
    const strategyErrors = validateForm(strategy, values);
    fields.showErrors(strategyErrors);

    if (!parsed.ok) {
      query<HTMLElement>(form, `[name='${parsed.field}']`).focus();
      return null;
    }
    const firstInvalid = Object.keys(strategyErrors).at(0);
    if (firstInvalid !== undefined) {
      fields.focusField(firstInvalid);
      return null;
    }
    return toSimulationRequest(parsed.value, strategy.id, values);
  }

  function showFailure(failure: unknown): void {
    const strategy = fields.selected();
    if (failure instanceof ApiError && strategy !== null) {
      const fieldErrors = fieldErrorsFromProblem(strategy, failure);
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

  function showAssetErrors(errors: Partial<Record<AssetFieldName, string>>): void {
    for (const slot of form.querySelectorAll<HTMLElement>(".asset-grid [data-field-error]")) {
      const name = slot.dataset["fieldError"] ?? "";
      const message = errors[name as AssetFieldName];
      slot.textContent = message ?? "";
      slot.hidden = message === undefined;
      const control = form.querySelector<HTMLElement>(`[name='${name}']`);
      if (message === undefined) {
        control?.removeAttribute("aria-invalid");
      } else {
        control?.setAttribute("aria-invalid", "true");
      }
    }
  }

  function showError(message: string | null): void {
    error.hidden = message === null;
    error.textContent = message ?? "";
  }

  function setBusy(busy: boolean, paths: number): void {
    fieldset.disabled = busy;
    fields.setDisabled(busy);
    button.disabled = busy;
    form.setAttribute("aria-busy", String(busy));
    if (busy) {
      button.textContent = "Simulando…";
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

  function renderSummary(request: StrategySimulationRequest): void {
    const name = fields.selected()?.name ?? request.strategy.strategyId;
    summary.replaceChildren(
      ...configSummary(request, name).map(({ label, value }) => {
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

  function setCollapsed(collapsed: boolean): void {
    const hadFocus = configSlot.contains(document.activeElement);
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

  return {
    element,
    configSlot,
    resultsSlot,
    onResult: (listener) => {
      listeners.push(listener);
    },
  };
}

// El detalle (gráfico del escenario elegido) llega en #32.
function createDetailSlot(response: StrategySimulationResponse): HTMLElement {
  const slot = document.createElement("div");
  slot.className = "strategy-detail";
  slot.dataset["role"] = "strategy-detail";
  const table = createScenarioTable(response.scenarios);
  const detail = document.createElement("section");
  detail.className = "scenario-detail";
  detail.dataset["role"] = "scenario-detail";
  detail.setAttribute("aria-label", "Detalle del escenario");
  detail.innerHTML = `<p class="empty-state">Selecciona un escenario para ver su gráfico</p>`;
  slot.append(table.element, detail);
  return slot;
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

function randomSeed(): number {
  return Math.floor(Math.random() * 1_000_000);
}

function differentSeed(current: number): number {
  const next = randomSeed();
  return next === current ? (next + 1) % 1_000_000 : next;
}

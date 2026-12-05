import type {
  ApiError,
  BacktestRequest,
  StrategyDescriptor,
  StrategyParameter,
} from "../api/client";
import { escapeHtml, query } from "../dom";
import {
  type BacktestFormValues,
  defaultFormValues,
  fieldErrorsFromProblem,
  toBacktestRequest,
  validateForm,
  type FormErrors,
} from "../backtest/form";

export type CatalogState =
  | { kind: "loading" }
  | { kind: "error"; message: string }
  | { kind: "ready"; strategies: StrategyDescriptor[] };

export interface StrategyDialogHandlers {
  onRun(request: BacktestRequest): void;
  onRetry(): void;
}

export interface StrategyDialog {
  element: HTMLDialogElement;
  open(context: string): void;
  setCatalog(state: CatalogState): void;
  finish(failure: ApiError | null): void;
}

const COMMON_FIELDS = {
  initialCapital: "Capital inicial",
  commissionPercent: "Comisión (%)",
} as const;

export function createStrategyDialog(handlers: StrategyDialogHandlers): StrategyDialog {
  const dialog = document.createElement("dialog");
  dialog.className = "strategy-dialog";
  dialog.setAttribute("aria-labelledby", "strategy-dialog-title");
  dialog.innerHTML = `
    <form class="strategy-form" novalidate>
      <header class="dialog-head">
        <div>
          <h2 id="strategy-dialog-title">Aplicar estrategia</h2>
          <p class="dialog-context" data-role="context"></p>
        </div>
        <button type="button" class="dialog-close" data-role="close"
                aria-label="Cerrar ventana">×</button>
      </header>
      <div class="dialog-status" data-role="status" role="status" hidden></div>
      <div class="dialog-body" data-role="body" hidden></div>
      <p class="form-error" data-role="general-error" role="alert" hidden></p>
      <footer class="dialog-actions">
        <button type="button" class="secondary-button" data-role="cancel">Cancelar</button>
        <button type="submit" class="primary-button" data-role="run" disabled>Ejecutar</button>
      </footer>
    </form>
  `;

  const form = query<HTMLFormElement>(dialog, "form");
  const context = query<HTMLElement>(dialog, "[data-role='context']");
  const status = query<HTMLElement>(dialog, "[data-role='status']");
  const body = query<HTMLElement>(dialog, "[data-role='body']");
  const generalError = query<HTMLElement>(dialog, "[data-role='general-error']");
  const runButton = query<HTMLButtonElement>(dialog, "[data-role='run']");
  const closeButton = query<HTMLButtonElement>(dialog, "[data-role='close']");
  const cancelButton = query<HTMLButtonElement>(dialog, "[data-role='cancel']");

  let strategies: StrategyDescriptor[] = [];
  let selected: StrategyDescriptor | null = null;
  const remembered = new Map<string, BacktestFormValues>();
  let selectedId: string | null = null;
  let busy = false;

  closeButton.addEventListener("click", requestClose);
  cancelButton.addEventListener("click", requestClose);
  dialog.addEventListener("cancel", (event) => {
    if (busy) {
      event.preventDefault();
    }
  });
  dialog.addEventListener("click", (event) => {
    if (event.target === dialog) {
      requestClose();
    }
  });

  form.addEventListener("submit", (event) => {
    event.preventDefault();
    if (busy || selected === null) {
      return;
    }
    const current = readValues(selected);
    remembered.set(selected.id, current);
    const errors = validateForm(selected, current);
    showFieldErrors(errors);
    showGeneral(null);
    const first = Object.keys(errors).at(0);
    if (first !== undefined) {
      form.querySelector<HTMLElement>(`[name='${first}']`)?.focus();
      return;
    }
    setBusy(true);
    handlers.onRun(toBacktestRequest(selected.id, current));
  });

  function requestClose(): void {
    if (!busy) {
      dialog.close();
    }
  }

  function setBusy(next: boolean): void {
    busy = next;
    runButton.disabled = next || selected === null;
    runButton.textContent = next ? "Ejecutando…" : "Ejecutar";
    cancelButton.disabled = next;
    closeButton.disabled = next;
    form.setAttribute("aria-busy", String(next));
  }

  function setCatalog(state: CatalogState): void {
    status.replaceChildren();
    status.hidden = state.kind === "ready" && state.strategies.length > 0;
    body.hidden = true;
    selected = null;
    showGeneral(null);

    if (state.kind === "loading") {
      status.textContent = "Cargando estrategias…";
    } else if (state.kind === "error") {
      const message = document.createElement("p");
      message.className = "form-error";
      message.textContent = `No se pudo cargar el catálogo: ${state.message}`;
      const retry = document.createElement("button");
      retry.type = "button";
      retry.className = "secondary-button";
      retry.textContent = "Reintentar";
      retry.addEventListener("click", () => handlers.onRetry());
      status.append(message, retry);
    } else if (state.strategies.length === 0) {
      status.textContent = "No hay estrategias disponibles.";
    } else {
      strategies = state.strategies;
      const keep = strategies.find((candidate) => candidate.id === selectedId);
      renderBody(keep ?? strategies[0] ?? null);
    }
    setBusy(false);
  }

  function renderBody(strategy: StrategyDescriptor | null): void {
    if (strategy === null) {
      return;
    }
    selected = strategy;
    selectedId = strategy.id;
    const values = remembered.get(strategy.id) ?? defaultFormValues(strategy);
    body.hidden = false;
    body.innerHTML = `
      <label class="field" for="strategy-select">
        <span>Estrategia</span>
        <select id="strategy-select" data-role="strategy">
          ${strategies
            .map(
              (candidate) =>
                `<option value="${escapeHtml(candidate.id)}"${candidate.id === strategy.id ? " selected" : ""}>${escapeHtml(candidate.name)}</option>`,
            )
            .join("")}
        </select>
      </label>
      <div class="field-grid">
        ${strategy.parameters.map((parameter) => parameterField(parameter, values)).join("")}
        ${commonField("initialCapital", values.initialCapital, "0.01")}
        ${commonField("commissionPercent", values.commissionPercent, "0.01", "0", "5")}
      </div>
    `;
    const picker = query<HTMLSelectElement>(body, "[data-role='strategy']");
    picker.addEventListener("change", () => {
      if (busy || selected === null) {
        return;
      }
      remembered.set(selected.id, readValues(selected));
      renderBody(strategies.find((candidate) => candidate.id === picker.value) ?? null);
    });
    setBusy(busy);
  }

  function readValues(strategy: StrategyDescriptor): BacktestFormValues {
    const parameters: Record<string, string> = {};
    for (const parameter of strategy.parameters) {
      parameters[parameter.name] = fieldOf(parameter.name).value;
    }
    return {
      parameters,
      initialCapital: toNumber(fieldOf("initialCapital").value),
      commissionPercent: toNumber(fieldOf("commissionPercent").value),
    };
  }

  function fieldOf(name: string): HTMLInputElement | HTMLSelectElement {
    return query<HTMLInputElement | HTMLSelectElement>(form, `[name='${name}']`);
  }

  function showFieldErrors(errors: FormErrors): void {
    for (const element of form.querySelectorAll<HTMLElement>("[data-field-error]")) {
      const name = element.dataset["fieldError"] ?? "";
      const message = errors[name];
      element.textContent = message ?? "";
      element.hidden = message === undefined;
      const control = form.querySelector<HTMLElement>(`[name='${name}']`);
      if (message === undefined) {
        control?.removeAttribute("aria-invalid");
      } else {
        control?.setAttribute("aria-invalid", "true");
      }
    }
  }

  function showGeneral(message: string | null): void {
    generalError.hidden = message === null;
    generalError.textContent = message ?? "";
  }

  function open(text: string): void {
    context.textContent = text;
    if (!dialog.open) {
      dialog.showModal();
    }
  }

  function finish(failure: ApiError | null): void {
    setBusy(false);
    if (failure === null) {
      dialog.close();
      return;
    }
    const fieldErrors = selected === null ? {} : fieldErrorsFromProblem(selected, failure);
    showFieldErrors(fieldErrors);
    const first = Object.keys(fieldErrors).at(0);
    if (first === undefined) {
      showGeneral(failure.message);
    } else {
      showGeneral(null);
      form.querySelector<HTMLElement>(`[name='${first}']`)?.focus();
    }
  }

  setCatalog({ kind: "loading" });

  return { element: dialog, open, setCatalog, finish };
}

function parameterField(parameter: StrategyParameter, values: BacktestFormValues): string {
  const name = escapeHtml(parameter.name);
  const label = escapeHtml(parameter.label);
  const value = values.parameters[parameter.name] ?? parameter.defaultValue;
  const control =
    parameter.type === "CHOICE"
      ? `<select id="field-${name}" name="${name}" aria-describedby="error-${name}">
          ${parameter.options
            .map(
              (option) =>
                `<option value="${escapeHtml(option)}"${option === value ? " selected" : ""}>${escapeHtml(option)}</option>`,
            )
            .join("")}
        </select>`
      : `<input id="field-${name}" name="${name}" type="number" step="1" inputmode="numeric"
               value="${escapeHtml(value)}"${parameter.min === null ? "" : ` min="${parameter.min}"`}${parameter.max === null ? "" : ` max="${parameter.max}"`}
               aria-describedby="error-${name}" />`;
  return fieldMarkup(name, label, control);
}

function commonField(
  name: keyof typeof COMMON_FIELDS,
  value: number,
  step: string,
  min = "0.01",
  max?: string,
): string {
  const control = `<input id="field-${name}" name="${name}" type="number" step="${step}"
        inputmode="decimal" value="${value}" min="${min}"${max === undefined ? "" : ` max="${max}"`}
        aria-describedby="error-${name}" />`;
  return fieldMarkup(name, COMMON_FIELDS[name], control);
}

function fieldMarkup(name: string, label: string, control: string): string {
  return `
    <div class="field">
      <label for="field-${name}">${label}</label>
      ${control}
      <p class="field-error" id="error-${name}" data-field-error="${name}" hidden></p>
    </div>
  `;
}

function toNumber(raw: string): number {
  return raw.trim() === "" ? Number.NaN : Number(raw);
}

import type { StrategyDescriptor, StrategyParameter } from "../api/client";
import { escapeHtml, query } from "../dom";
import { type BacktestFormValues, defaultFormValues, type FormErrors } from "../backtest/form";

export type CatalogState =
  | { kind: "loading" }
  | { kind: "error"; message: string }
  | { kind: "ready"; strategies: StrategyDescriptor[] };

export interface StrategyFieldsOptions {
  idPrefix: string;
  onRetry(): void;
}

export interface StrategyFields {
  element: HTMLElement;
  setCatalog(state: CatalogState): void;
  selected(): StrategyDescriptor | null;
  // También recuerda los valores leídos para la estrategia elegida.
  read(): BacktestFormValues | null;
  showErrors(errors: FormErrors): void;
  focusField(name: string): void;
  setDisabled(disabled: boolean): void;
}

const COMMON_FIELDS = {
  initialCapital: "Capital inicial",
  commissionPercent: "Comisión (%)",
} as const;

export function createStrategyFields(options: StrategyFieldsOptions): StrategyFields {
  const id = (name: string): string => `${options.idPrefix}${name}`;

  const element = document.createElement("div");
  element.className = "dialog-body";
  element.innerHTML = `
    <div class="dialog-status" data-role="status" role="status" hidden></div>
    <div class="dialog-body" data-role="body" hidden></div>
  `;
  const status = query<HTMLElement>(element, "[data-role='status']");
  const body = query<HTMLElement>(element, "[data-role='body']");

  let strategies: StrategyDescriptor[] = [];
  let selected: StrategyDescriptor | null = null;
  let selectedId: string | null = null;
  let disabled = false;
  const remembered = new Map<string, BacktestFormValues>();

  function setCatalog(state: CatalogState): void {
    status.replaceChildren();
    status.hidden = state.kind === "ready" && state.strategies.length > 0;
    body.hidden = true;
    selected = null;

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
      retry.addEventListener("click", () => options.onRetry());
      status.append(message, retry);
    } else if (state.strategies.length === 0) {
      status.textContent = "No hay estrategias disponibles.";
    } else {
      strategies = state.strategies;
      const keep = strategies.find((candidate) => candidate.id === selectedId);
      renderBody(keep ?? strategies[0] ?? null);
    }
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
      <label class="field" for="${id("strategy-select")}">
        <span>Estrategia</span>
        <select id="${id("strategy-select")}" data-role="strategy">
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
    picker.disabled = disabled;
    picker.addEventListener("change", () => {
      if (disabled) {
        return;
      }
      read();
      renderBody(strategies.find((candidate) => candidate.id === picker.value) ?? null);
    });
  }

  function read(): BacktestFormValues | null {
    if (selected === null) {
      return null;
    }
    const parameters: Record<string, string> = {};
    for (const parameter of selected.parameters) {
      parameters[parameter.name] = fieldOf(parameter.name).value;
    }
    const values: BacktestFormValues = {
      parameters,
      initialCapital: toNumber(fieldOf("initialCapital").value),
      commissionPercent: toNumber(fieldOf("commissionPercent").value),
    };
    remembered.set(selected.id, values);
    return values;
  }

  function fieldOf(name: string): HTMLInputElement | HTMLSelectElement {
    return query<HTMLInputElement | HTMLSelectElement>(element, `[name='${name}']`);
  }

  function showErrors(errors: FormErrors): void {
    for (const slot of element.querySelectorAll<HTMLElement>("[data-field-error]")) {
      const name = slot.dataset["fieldError"] ?? "";
      const message = errors[name];
      slot.textContent = message ?? "";
      slot.hidden = message === undefined;
      const control = element.querySelector<HTMLElement>(`[name='${name}']`);
      if (message === undefined) {
        control?.removeAttribute("aria-invalid");
      } else {
        control?.setAttribute("aria-invalid", "true");
      }
    }
  }

  function focusField(name: string): void {
    element.querySelector<HTMLElement>(`[name='${name}']`)?.focus();
  }

  function setDisabled(next: boolean): void {
    disabled = next;
    const picker = element.querySelector<HTMLSelectElement>("[data-role='strategy']");
    if (picker !== null) {
      picker.disabled = next;
    }
  }

  function parameterField(parameter: StrategyParameter, values: BacktestFormValues): string {
    const name = escapeHtml(parameter.name);
    const label = escapeHtml(parameter.label);
    const value = values.parameters[parameter.name] ?? parameter.defaultValue;
    const control =
      parameter.type === "CHOICE"
        ? `<select id="${id(`field-${name}`)}" name="${name}" aria-describedby="${id(`error-${name}`)}">
          ${parameter.options
            .map(
              (option) =>
                `<option value="${escapeHtml(option)}"${option === value ? " selected" : ""}>${escapeHtml(option)}</option>`,
            )
            .join("")}
        </select>`
        : `<input id="${id(`field-${name}`)}" name="${name}" type="number" step="1" inputmode="numeric"
               value="${escapeHtml(value)}"${parameter.min === null ? "" : ` min="${parameter.min}"`}${parameter.max === null ? "" : ` max="${parameter.max}"`}
               aria-describedby="${id(`error-${name}`)}" />`;
    return fieldMarkup(name, label, control);
  }

  function commonField(
    name: keyof typeof COMMON_FIELDS,
    value: number,
    step: string,
    min = "0.01",
    max?: string,
  ): string {
    const control = `<input id="${id(`field-${name}`)}" name="${name}" type="number" step="${step}"
        inputmode="decimal" value="${value}" min="${min}"${max === undefined ? "" : ` max="${max}"`}
        aria-describedby="${id(`error-${name}`)}" />`;
    return fieldMarkup(name, COMMON_FIELDS[name], control);
  }

  function fieldMarkup(name: string, label: string, control: string): string {
    return `
    <div class="field">
      <label for="${id(`field-${name}`)}">${label}</label>
      ${control}
      <p class="field-error" id="${id(`error-${name}`)}" data-field-error="${name}" hidden></p>
    </div>
  `;
  }

  return {
    element,
    setCatalog,
    selected: () => selected,
    read,
    showErrors,
    focusField,
    setDisabled,
  };
}

function toNumber(raw: string): number {
  return raw.trim() === "" ? Number.NaN : Number(raw);
}

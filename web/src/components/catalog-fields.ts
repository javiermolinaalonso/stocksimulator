import type { StrategyParameter } from "../api/client";
import { pickCatalogItem } from "../catalog";
import { escapeHtml, query } from "../dom";
import { defaultDisplayValue, defaultDisplayValues, parameterFieldHtml } from "../parameters";

export interface CatalogItem {
  id: string;
  name: string;
  parameters: StrategyParameter[];
}

export type CatalogFieldsState<T extends CatalogItem> =
  { kind: "loading" } | { kind: "error"; message: string } | { kind: "ready"; items: T[] };

export type FieldControl = HTMLInputElement | HTMLSelectElement;

// Campos propios de cada uso, tras los del elemento elegido y con su misma memoria de valores.
export interface ExtraFields<T extends CatalogItem, E> {
  defaults(item: T): E;
  html(values: E, idPrefix: string): string;
  read(control: (name: string) => FieldControl): E;
}

export interface BlockControls {
  readValues(): Record<string, string>;
  // Escribe en los campos sin disparar eventos.
  fillValues(values: Record<string, string>): void;
  isDisabled(): boolean;
}

// Bloque entre el desplegable y los campos, con valores que mandan sobre la memoria.
export interface FieldsBlock<T extends CatalogItem> {
  render(item: T): { html: string; values: Record<string, string> };
  attach(body: HTMLElement, item: T, controls: BlockControls): void;
  setDisabled(disabled: boolean): void;
}

export interface CatalogFieldsOptions<T extends CatalogItem, E> {
  idPrefix: string;
  // Da el data-role del desplegable y su id (`<prefijo><role>-select`).
  role: string;
  label: string;
  loadingText: string;
  emptyText: string;
  errorText: string;
  onRetry(): void;
  extra: ExtraFields<T, E>;
  block?: FieldsBlock<T>;
  // Elemento que aparece elegido al cargar; sin él o si no está, el primero.
  initialId?: string;
}

export interface CatalogValues<E> {
  parameters: Record<string, string>;
  extra: E;
}

export interface CatalogFields<T extends CatalogItem, E> {
  element: HTMLElement;
  setCatalog(state: CatalogFieldsState<T>): void;
  selected(): T | null;
  // También recuerda los valores leídos para el elemento elegido.
  read(): CatalogValues<E> | null;
  showErrors(errors: Record<string, string>): void;
  focusField(name: string): void;
  setDisabled(disabled: boolean): void;
}

export function createCatalogFields<T extends CatalogItem, E>(
  options: CatalogFieldsOptions<T, E>,
): CatalogFields<T, E> {
  const selectId = `${options.idPrefix}${options.role}-select`;
  const pickerSelector = `[data-role='${options.role}']`;

  const element = document.createElement("div");
  element.className = "dialog-body";
  element.innerHTML = `
    <div class="dialog-status" data-role="status" role="status" hidden></div>
    <div class="dialog-body" data-role="body" hidden></div>
  `;
  const status = query<HTMLElement>(element, "[data-role='status']");
  const body = query<HTMLElement>(element, "[data-role='body']");

  let items: T[] = [];
  let selected: T | null = null;
  let selectedId: string | null = options.initialId ?? null;
  let disabled = false;
  const remembered = new Map<string, CatalogValues<E>>();

  function setCatalog(state: CatalogFieldsState<T>): void {
    status.replaceChildren();
    status.hidden = state.kind === "ready" && state.items.length > 0;
    body.hidden = true;
    selected = null;

    if (state.kind === "loading") {
      status.textContent = options.loadingText;
    } else if (state.kind === "error") {
      const message = document.createElement("p");
      message.className = "form-error";
      message.textContent = `${options.errorText}: ${state.message}`;
      const retry = document.createElement("button");
      retry.type = "button";
      retry.className = "secondary-button";
      retry.textContent = "Reintentar";
      retry.addEventListener("click", () => options.onRetry());
      status.append(message, retry);
    } else if (state.items.length === 0) {
      status.textContent = options.emptyText;
    } else {
      items = state.items;
      renderBody(pickCatalogItem(items, selectedId));
    }
  }

  function renderBody(item: T | null): void {
    if (item === null) {
      return;
    }
    selected = item;
    selectedId = item.id;
    const rendered = options.block?.render(item);
    const stored = remembered.get(item.id) ?? {
      parameters: defaultDisplayValues(item.parameters),
      extra: options.extra.defaults(item),
    };
    const values = rendered === undefined ? stored : { ...stored, parameters: rendered.values };
    body.hidden = false;
    body.innerHTML = `
      <label class="field" for="${selectId}">
        <span>${escapeHtml(options.label)}</span>
        <select id="${selectId}" data-role="${options.role}">
          ${items
            .map(
              (candidate) =>
                `<option value="${escapeHtml(candidate.id)}"${candidate.id === item.id ? " selected" : ""}>${escapeHtml(candidate.name)}</option>`,
            )
            .join("")}
        </select>
      </label>
      ${rendered?.html ?? ""}
      <div class="field-grid">
        ${item.parameters.map((parameter) => parameterField(parameter, values)).join("")}
        ${options.extra.html(values.extra, options.idPrefix)}
      </div>
    `;
    const picker = query<HTMLSelectElement>(body, pickerSelector);
    picker.disabled = disabled;
    picker.addEventListener("change", () => {
      if (disabled) {
        return;
      }
      read();
      renderBody(items.find((candidate) => candidate.id === picker.value) ?? null);
    });
    options.block?.attach(body, item, {
      readValues: () => readParameters(item),
      fillValues: (next) => {
        for (const [name, value] of Object.entries(next)) {
          fieldOf(name).value = value;
        }
      },
      isDisabled: () => disabled,
    });
  }

  function readParameters(item: T): Record<string, string> {
    const parameters: Record<string, string> = {};
    for (const parameter of item.parameters) {
      parameters[parameter.name] = fieldOf(parameter.name).value;
    }
    return parameters;
  }

  function read(): CatalogValues<E> | null {
    if (selected === null) {
      return null;
    }
    const values = { parameters: readParameters(selected), extra: options.extra.read(fieldOf) };
    remembered.set(selected.id, values);
    return values;
  }

  function fieldOf(name: string): FieldControl {
    return query<FieldControl>(element, `[name='${name}']`);
  }

  function showErrors(errors: Record<string, string>): void {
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
    const picker = element.querySelector<HTMLSelectElement>(pickerSelector);
    if (picker !== null) {
      picker.disabled = next;
    }
    options.block?.setDisabled(next);
  }

  function parameterField(parameter: StrategyParameter, values: CatalogValues<E>): string {
    const value = values.parameters[parameter.name] ?? defaultDisplayValue(parameter);
    return parameterFieldHtml(parameter, value, options.idPrefix);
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

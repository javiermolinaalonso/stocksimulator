import {
  ApiError,
  createScheduledEvent,
  deleteScheduledEvent,
  listScheduledEvents,
  updateScheduledEvent,
} from "../api/client";
import type { ScheduledEvent, ScheduledEventType } from "../api/client";
import {
  EVENT_TYPES,
  affectsChain,
  buildEventRequest,
  eventTypeLabel,
  formatMove,
  sortEvents,
} from "../events/calendar";
import { formatDate } from "../format";

export interface EventsPanel {
  element: HTMLElement;
  setSession(session: string): void;
}

interface EventsPanelOptions {
  id: string;
  session: string;
  onChange: () => void;
}

type Field = "date" | "type" | "expectedMove";
type Mode =
  | { kind: "idle" }
  | { kind: "form"; editing: ScheduledEvent | null }
  | { kind: "confirm"; eventId: string };

interface Draft {
  date: string;
  type: ScheduledEventType;
  move: string;
}

const TITLE = "Eventos programados";
const HELP =
  "El salto esperado es la desviación típica del movimiento del precio ese día. Los eventos posteriores a la sesión encarecen los vencimientos que los incluyen.";
const EMPTY_MESSAGE =
  "Este activo no tiene eventos programados. Añade los resultados u otros eventos previstos.";
const LOADING_MESSAGE = "Cargando eventos…";
const LOAD_ERROR = "No se pudieron cargar los eventos programados.";
const SAVE_ERROR = "No se pudo completar la operación sobre el evento.";
const FIELD_NAMES: readonly Field[] = ["date", "type", "expectedMove"];
const ADD_FOCUS = "[data-role='add']";

function isField(value: string | undefined): value is Field {
  return FIELD_NAMES.some((name) => name === value);
}

function fieldFocus(field: Field): string {
  return `[data-field='${field}']`;
}

function rowFocus(event: ScheduledEvent, role: string): string {
  return `[data-event='${event.id}'] [data-role='${role}']`;
}

function emptyDraft(): Draft {
  return { date: "", type: EVENT_TYPES[0] ?? "EARNINGS", move: "" };
}

function element<K extends keyof HTMLElementTagNameMap>(
  tag: K,
  className = "",
  text = "",
): HTMLElementTagNameMap[K] {
  const node = document.createElement(tag);
  if (className !== "") {
    node.className = className;
  }
  node.textContent = text;
  return node;
}

function button(
  text: string,
  className: string,
  disabled: boolean,
  onClick: () => void,
  role = "",
  describedBy = "",
): HTMLButtonElement {
  const node = element("button", className, text);
  node.type = "button";
  node.disabled = disabled;
  if (role !== "") {
    node.dataset.role = role;
  }
  if (describedBy !== "") {
    node.setAttribute("aria-label", `${text} ${describedBy}`);
  }
  node.addEventListener("click", onClick);
  return node;
}

export function createEventsPanel(options: EventsPanelOptions): EventsPanel {
  const { id, onChange } = options;
  let session = options.session;
  let events: ScheduledEvent[] = [];
  let defaultMove = 0;
  let status: "loading" | "error" | "ready" = "loading";
  let mode: Mode = { kind: "idle" };
  let draft: Draft = emptyDraft();
  let fieldErrors: Partial<Record<Field, string>> = {};
  let notice: { text: string; retry: () => void } | null = null;
  let busy = false;
  let counter = 0;
  let focusSelector: string | null = null;

  const root = element("section", "panel opt-events");
  root.setAttribute("aria-labelledby", "opt-events-title");

  function describe(event: ScheduledEvent): string {
    return `${eventTypeLabel(event.type)} del ${formatDate(event.date)}`;
  }

  async function reload(): Promise<void> {
    counter += 1;
    const run = counter;
    try {
      const calendar = await listScheduledEvents(id);
      if (run !== counter) {
        return;
      }
      events = sortEvents(calendar.events);
      defaultMove = calendar.defaultExpectedMove;
      status = "ready";
    } catch {
      if (run !== counter) {
        return;
      }
      status = "error";
    }
    render();
  }

  async function perform(action: () => Promise<unknown>, focusAfter: string): Promise<void> {
    busy = true;
    notice = null;
    fieldErrors = {};
    render();
    try {
      await action();
    } catch (error) {
      busy = false;
      if (error instanceof ApiError && error.status === 400 && isField(error.parameter)) {
        fieldErrors = { [error.parameter]: error.message };
        focusSelector = fieldFocus(error.parameter);
      } else {
        notice = { text: SAVE_ERROR, retry: () => void perform(action, focusAfter) };
        focusSelector = "[data-role='notice-retry']";
      }
      render();
      return;
    }
    busy = false;
    mode = { kind: "idle" };
    focusSelector = focusAfter;
    await reload();
    onChange();
  }

  function openForm(editing: ScheduledEvent | null): void {
    mode = { kind: "form", editing };
    fieldErrors = {};
    notice = null;
    draft = editing
      ? { date: editing.date, type: editing.type, move: (editing.expectedMove * 100).toFixed(2) }
      : emptyDraft();
    focusSelector = fieldFocus("date");
    render();
  }

  function close(focus: string): void {
    mode = { kind: "idle" };
    fieldErrors = {};
    notice = null;
    focusSelector = focus;
    render();
  }

  function submit(editing: ScheduledEvent | null): void {
    const built = buildEventRequest(draft);
    if (!built.ok) {
      fieldErrors = { [built.field]: built.message };
      focusSelector = fieldFocus(built.field);
      render();
      return;
    }
    const { request } = built;
    void perform(
      () =>
        editing ? updateScheduledEvent(id, editing.id, request) : createScheduledEvent(id, request),
      editing ? rowFocus(editing, "edit") : ADD_FOCUS,
    );
  }

  function fieldBlock(
    field: Field,
    label: string,
    control: HTMLInputElement | HTMLSelectElement,
  ): HTMLLabelElement {
    const wrapper = element("label", "field");
    wrapper.append(label, control);
    control.dataset.field = field;
    control.disabled = busy;
    const message = fieldErrors[field];
    if (message !== undefined) {
      const errorId = `opt-events-error-${field}`;
      control.setAttribute("aria-invalid", "true");
      control.setAttribute("aria-describedby", errorId);
      const error = element("p", "field-error", message);
      error.id = errorId;
      wrapper.append(error);
    }
    return wrapper;
  }

  function renderForm(editing: ScheduledEvent | null): HTMLFormElement {
    const form = element("form", "opt-events-form");
    form.noValidate = true;
    form.setAttribute("aria-label", editing ? "Editar evento" : "Añadir evento");
    const date = element("input");
    date.type = "date";
    date.value = draft.date;
    date.addEventListener("input", () => (draft.date = date.value));
    const type = element("select");
    for (const value of EVENT_TYPES) {
      type.append(new Option(eventTypeLabel(value), value, false, value === draft.type));
    }
    type.addEventListener("change", () => {
      draft.type = EVENT_TYPES.find((value) => value === type.value) ?? draft.type;
    });
    const move = element("input");
    move.type = "text";
    move.inputMode = "decimal";
    move.autocomplete = "off";
    move.value = draft.move;
    move.placeholder = `Por defecto: ${formatMove(defaultMove)}`;
    move.addEventListener("input", () => (draft.move = move.value));
    const save = element("button", "primary-button", "Guardar");
    save.type = "submit";
    save.disabled = busy;
    const actions = element("div", "opt-events-actions");
    actions.append(
      save,
      button("Cancelar", "secondary-button", busy, () =>
        close(editing ? rowFocus(editing, "edit") : ADD_FOCUS),
      ),
    );
    form.append(
      fieldBlock("date", "Fecha", date),
      fieldBlock("type", "Tipo", type),
      fieldBlock("expectedMove", "Salto esperado (%)", move),
      actions,
    );
    form.addEventListener("submit", (submitEvent) => {
      submitEvent.preventDefault();
      submit(editing);
    });
    return form;
  }

  function rowActions(event: ScheduledEvent): HTMLElement {
    const cell = element("td", "opt-events-actions");
    if (mode.kind === "confirm" && mode.eventId === event.id) {
      cell.append(
        element("span", "opt-events-confirm", "¿Borrar este evento?"),
        button(
          "Borrar",
          "secondary-button opt-danger",
          busy,
          () => void perform(() => deleteScheduledEvent(id, event.id), ADD_FOCUS),
          "confirm-delete",
          describe(event),
        ),
        button("Cancelar", "secondary-button", busy, () => close(rowFocus(event, "delete"))),
      );
      return cell;
    }
    cell.append(
      button("Editar", "secondary-button", busy, () => openForm(event), "edit", describe(event)),
      button(
        "Borrar",
        "secondary-button",
        busy,
        () => {
          mode = { kind: "confirm", eventId: event.id };
          notice = null;
          focusSelector = rowFocus(event, "confirm-delete");
          render();
        },
        "delete",
        describe(event),
      ),
    );
    return cell;
  }

  function renderRow(event: ScheduledEvent): HTMLTableRowElement {
    const row = element("tr");
    row.dataset.event = event.id;
    const mark = element("td");
    if (affectsChain(event, session)) {
      mark.append(element("span", "opt-event-badge", "Afecta a la cadena"));
    } else {
      mark.append(element("span", "visually-hidden", "No afecta a la cadena"));
    }
    row.append(
      element("td", "opt-num", formatDate(event.date)),
      element("td", "", eventTypeLabel(event.type)),
      element("td", "opt-num", formatMove(event.expectedMove)),
      mark,
      rowActions(event),
    );
    return row;
  }

  function renderTable(): HTMLElement {
    const scroll = element("div", "opt-table-scroll");
    const table = element("table", "results-table opt-table opt-events-table");
    table.append(element("caption", "visually-hidden", `${TITLE} (sesión ${formatDate(session)})`));
    const headings = ["Fecha", "Tipo", "Salto", "Sesión actual", "Acciones"];
    const headRow = element("tr");
    for (const text of headings) {
      const cell = element("th", "", text);
      cell.scope = "col";
      headRow.append(cell);
    }
    const head = element("thead");
    head.append(headRow);
    const body = element("tbody");
    body.append(...events.map(renderRow));
    table.append(head, body);
    scroll.append(table);
    return scroll;
  }

  function stateBlock(kind: "loading" | "error" | "empty", text: string): HTMLElement {
    const block = element("div", `opt-events-state opt-events-${kind}`);
    block.setAttribute("role", kind === "error" ? "alert" : "status");
    if (kind === "loading") {
      block.setAttribute("aria-busy", "true");
      const spinner = element("span", "opt-spinner");
      spinner.setAttribute("aria-hidden", "true");
      block.append(spinner);
    }
    block.append(element("p", "", text));
    return block;
  }

  function retryBlock(text: string, onRetry: () => void, role: string): HTMLElement {
    const block = stateBlock("error", text);
    block.append(button("Reintentar", "retry-button", busy, onRetry, role));
    return block;
  }

  function render(): void {
    const head = element("div", "panel-head");
    const title = element("h2", "", TITLE);
    title.id = "opt-events-title";
    head.append(title);
    if (status === "ready" && mode.kind !== "form") {
      head.append(button("Añadir evento", "primary-button", busy, () => openForm(null), "add"));
    }
    const parts: HTMLElement[] = [head, element("p", "opt-events-help", HELP)];
    if (status === "loading") {
      parts.push(stateBlock("loading", LOADING_MESSAGE));
    } else if (status === "error") {
      parts.push(
        retryBlock(
          LOAD_ERROR,
          () => {
            status = "loading";
            render();
            void reload();
          },
          "load-retry",
        ),
      );
    } else {
      parts.push(events.length === 0 ? stateBlock("empty", EMPTY_MESSAGE) : renderTable());
      if (mode.kind === "form") {
        parts.push(renderForm(mode.editing));
      }
    }
    if (notice !== null) {
      parts.push(retryBlock(notice.text, notice.retry, "notice-retry"));
    }
    root.setAttribute("aria-busy", String(busy || status === "loading"));
    root.replaceChildren(...parts);
    if (focusSelector !== null) {
      root.querySelector<HTMLElement>(focusSelector)?.focus();
      focusSelector = null;
    }
  }

  render();
  void reload();

  return {
    element: root,
    setSession(next: string): void {
      session = next;
      render();
    },
  };
}

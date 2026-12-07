import type { ApiError, BacktestRequest } from "../api/client";
import { query } from "../dom";
import { fieldErrorsFromProblem, toBacktestRequest, validateForm } from "../backtest/form";
import { type CatalogState, createStrategyFields } from "./strategy-fields";

export type { CatalogState };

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
      <div data-role="fields"></div>
      <p class="form-error" data-role="general-error" role="alert" hidden></p>
      <footer class="dialog-actions">
        <button type="button" class="secondary-button" data-role="cancel">Cancelar</button>
        <button type="submit" class="primary-button" data-role="run" disabled>Ejecutar</button>
      </footer>
    </form>
  `;

  const form = query<HTMLFormElement>(dialog, "form");
  const context = query<HTMLElement>(dialog, "[data-role='context']");
  const generalError = query<HTMLElement>(dialog, "[data-role='general-error']");
  const runButton = query<HTMLButtonElement>(dialog, "[data-role='run']");
  const closeButton = query<HTMLButtonElement>(dialog, "[data-role='close']");
  const cancelButton = query<HTMLButtonElement>(dialog, "[data-role='cancel']");

  const fields = createStrategyFields({ idPrefix: "dialog-", onRetry: () => handlers.onRetry() });
  query<HTMLElement>(dialog, "[data-role='fields']").replaceWith(fields.element);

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
    const strategy = fields.selected();
    const current = fields.read();
    if (busy || strategy === null || current === null) {
      return;
    }
    const errors = validateForm(strategy, current);
    fields.showErrors(errors);
    showGeneral(null);
    const first = Object.keys(errors).at(0);
    if (first !== undefined) {
      fields.focusField(first);
      return;
    }
    setBusy(true);
    handlers.onRun(toBacktestRequest(strategy.id, current));
  });

  function requestClose(): void {
    if (!busy) {
      dialog.close();
    }
  }

  function setBusy(next: boolean): void {
    busy = next;
    runButton.disabled = next || fields.selected() === null;
    runButton.textContent = next ? "Ejecutando…" : "Ejecutar";
    cancelButton.disabled = next;
    closeButton.disabled = next;
    fields.setDisabled(next);
    form.setAttribute("aria-busy", String(next));
  }

  function setCatalog(state: CatalogState): void {
    showGeneral(null);
    fields.setCatalog(state);
    setBusy(false);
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
    const strategy = fields.selected();
    const fieldErrors = strategy === null ? {} : fieldErrorsFromProblem(strategy, failure);
    fields.showErrors(fieldErrors);
    const first = Object.keys(fieldErrors).at(0);
    if (first === undefined) {
      showGeneral(failure.message);
    } else {
      showGeneral(null);
      fields.focusField(first);
    }
  }

  setCatalog({ kind: "loading" });

  return { element: dialog, open, setCatalog, finish };
}

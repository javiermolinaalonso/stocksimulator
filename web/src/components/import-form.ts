import type { TickerImportRequest } from "../api/client";
import { query } from "../dom";
import {
  defaultImportPeriod,
  type ImportFieldName,
  importingLabel,
  parseImportForm,
} from "../imports/params";
import { todayIso } from "./asset-fields";

export interface ImportForm {
  element: HTMLFormElement;
  setBusy(busy: boolean, ticker?: string): void;
  showFieldError(field: ImportFieldName, message: string): void;
  showError(message: string | null): void;
  clearErrors(): void;
}

const FIELDS: readonly ImportFieldName[] = ["ticker", "from", "to"];

export function createImportForm(onSubmit: (request: TickerImportRequest) => void): ImportForm {
  const today = todayIso();
  const period = defaultImportPeriod(today);
  const form = document.createElement("form");
  form.className = "create-form import-form";
  form.noValidate = true;
  form.innerHTML = `
    <header class="form-head">
      <h2>Importar ticker</h2>
      <p>Histórico diario real de Yahoo Finance, ajustado por splits y dividendos.</p>
    </header>
    <div class="field-grid">
      <div class="field field-wide">
        <label for="import-ticker">Ticker</label>
        <input id="import-ticker" name="ticker" placeholder="AAPL" maxlength="20"
               autocomplete="off" autocapitalize="characters" spellcheck="false"
               aria-describedby="import-error-ticker" />
        ${errorSlot("ticker")}
      </div>
      <div class="field">
        <label for="import-from">Desde</label>
        <input id="import-from" name="from" type="date" value="${period.from}"
               aria-describedby="import-error-from" />
        ${errorSlot("from")}
      </div>
      <div class="field">
        <label for="import-to">Hasta</label>
        <input id="import-to" name="to" type="date" value="${period.to}"
               aria-describedby="import-error-to" />
        ${errorSlot("to")}
      </div>
    </div>
    <p class="form-error" role="alert" hidden></p>
    <button type="submit" class="primary-button">Importar</button>
  `;

  const error = query<HTMLParagraphElement>(form, ".form-error");
  const button = query<HTMLButtonElement>(form, "button[type='submit']");
  const idleLabel = button.textContent ?? "Importar";

  form.addEventListener("submit", (event) => {
    event.preventDefault();
    clearErrors();
    const data = new FormData(form);
    const parsed = parseImportForm((name) => {
      const raw = data.get(name);
      return typeof raw === "string" ? raw : "";
    }, today);
    if (!parsed.ok) {
      showFieldError(parsed.field, parsed.message);
      return;
    }
    onSubmit(parsed.value);
  });

  function setBusy(busy: boolean, ticker = ""): void {
    button.disabled = busy;
    button.textContent = busy ? importingLabel(ticker) : idleLabel;
  }

  function showFieldError(field: ImportFieldName, message: string): void {
    const slot = query<HTMLElement>(form, `[data-field-error='${field}']`);
    const input = query<HTMLInputElement>(form, `input[name='${field}']`);
    slot.textContent = message;
    slot.hidden = false;
    input.setAttribute("aria-invalid", "true");
    input.focus();
  }

  function showError(message: string | null): void {
    error.hidden = message === null;
    error.textContent = message ?? "";
  }

  function clearErrors(): void {
    showError(null);
    for (const field of FIELDS) {
      const slot = query<HTMLElement>(form, `[data-field-error='${field}']`);
      slot.textContent = "";
      slot.hidden = true;
      query<HTMLInputElement>(form, `input[name='${field}']`).removeAttribute("aria-invalid");
    }
  }

  return { element: form, setBusy, showFieldError, showError, clearErrors };
}

function errorSlot(name: ImportFieldName): string {
  return `<p class="field-error" id="import-error-${name}" data-field-error="${name}" hidden></p>`;
}

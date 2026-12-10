import { ApiError, type SimulationRequest } from "../api/client";
import { toModelRequest, validateModelValues } from "../asset/model";
import { DEFAULT_DAYS, parseAssetParameters } from "../asset/params";
import { nextSeed } from "../asset/seed";
import { query } from "../dom";
import { fieldErrorsFromProblem } from "../parameters";
import { assetFieldsMarkup } from "./asset-fields";
import { createModelFields, type ModelFields } from "./model-fields";

export interface CreateForm {
  element: HTMLFormElement;
  setBusy(busy: boolean): void;
  showError(message: string | null): void;
  showModelErrors(failure: unknown): boolean;
}

export function createCreateForm(onSubmit: (request: SimulationRequest) => void): CreateForm {
  const form = document.createElement("form");
  form.className = "create-form";
  form.noValidate = true;
  form.innerHTML = `
    <header class="form-head">
      <h2>Nueva acción</h2>
      <p>Por defecto se generan ${DEFAULT_DAYS} sesiones, diez años bursátiles.</p>
    </header>
    <div class="field-grid">
      <div class="field field-wide">
        <label for="create-ticker">Ticker</label>
        <input id="create-ticker" name="ticker" value="ACME" maxlength="8"
               pattern="[A-Za-z0-9.]{1,8}" autocomplete="off" required />
      </div>
      ${assetFieldsMarkup("create-")}
    </div>
    <p class="form-error" role="alert" hidden></p>
    <button type="submit" class="primary-button">Generar acción</button>
  `;

  const error = query<HTMLParagraphElement>(form, ".form-error");
  const button = query<HTMLButtonElement>(form, "button[type='submit']");
  const idleLabel = button.textContent ?? "Generar acción";

  const model = createModelFields("create-");
  query<HTMLElement>(form, "[data-role='model-fields']").append(model.element);

  let lastSeed: number | null = null;

  form.addEventListener("submit", (event) => {
    event.preventDefault();
    if (!form.reportValidity()) {
      return;
    }
    const request = readRequest(form, model);
    if (typeof request === "string") {
      showError(request);
      return;
    }
    showError(null);
    lastSeed = nextSeed(lastSeed);
    onSubmit({ ...request, seed: lastSeed });
  });

  function setBusy(busy: boolean): void {
    button.disabled = busy;
    model.setDisabled(busy);
    button.textContent = busy ? "Generando…" : idleLabel;
  }

  function showError(message: string | null): void {
    error.hidden = message === null;
    error.textContent = message ?? "";
  }

  // Persistencia α+β+γ/2 < 1 y ν > 2 solo las valida el servidor: su error se pinta junto al campo.
  function showModelErrors(failure: unknown): boolean {
    const priceModel = model.selected();
    if (!(failure instanceof ApiError) || priceModel === null) {
      return false;
    }
    const errors = fieldErrorsFromProblem(priceModel.parameters, failure);
    const first = Object.keys(errors).at(0);
    if (first === undefined) {
      return false;
    }
    model.showErrors(errors);
    model.focusField(first);
    showError("Revisa los parámetros del modelo.");
    return true;
  }

  return { element: form, setBusy, showError, showModelErrors };
}

function readRequest(
  form: HTMLFormElement,
  modelFields: ModelFields,
): Omit<SimulationRequest, "seed"> | string {
  const data = new FormData(form);
  const read = (name: string): string => {
    const raw = data.get(name);
    return typeof raw === "string" ? raw : "";
  };
  const ticker = read("ticker").trim().toUpperCase();

  if (!/^[A-Z0-9.]{1,8}$/.test(ticker)) {
    return "El ticker debe tener entre 1 y 8 caracteres: letras, números o punto.";
  }
  const parsed = parseAssetParameters(read);
  if (!parsed.ok) {
    return parsed.message;
  }
  const model = modelFields.selected();
  const values = modelFields.read();
  if (model === null || values === null) {
    modelFields.showErrors({});
    return "Elige un modelo para generar la acción.";
  }
  const errors = validateModelValues(model, values);
  modelFields.showErrors(errors);
  const firstInvalid = Object.keys(errors).at(0);
  if (firstInvalid !== undefined) {
    modelFields.focusField(firstInvalid);
    return "Revisa los parámetros del modelo.";
  }
  return { ticker, ...parsed.value, model: toModelRequest(model, values) };
}

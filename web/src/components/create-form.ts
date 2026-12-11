import { ApiError, type SimulationRequest } from "../api/client";
import { toModelRequest, validateModelValues } from "../asset/model";
import {
  ASSET_DEFAULTS,
  DEFAULT_DAYS,
  type ErrorOrigin,
  opensAdvancedSettings,
  parseAssetParameters,
} from "../asset/params";
import { nextSeed } from "../asset/seed";
import { query } from "../dom";
import { fieldErrorsFromProblem } from "../parameters";
import { assetFieldsMarkup, bindAdvancedSettings, showAssetFieldErrors } from "./asset-fields";
import { createModelFields } from "./model-fields";

export interface CreateForm {
  element: HTMLFormElement;
  setBusy(busy: boolean): void;
  showError(message: string | null): void;
  showModelErrors(failure: unknown): boolean;
}

const TICKER_FIELD = `
        <div class="field">
          <label for="create-ticker">Ticker</label>
          <input id="create-ticker" name="ticker" value="ACME" maxlength="8"
                 pattern="[A-Za-z0-9.]{1,8}" autocomplete="off" required />
        </div>`;

export function createCreateForm(onSubmit: (request: SimulationRequest) => void): CreateForm {
  const form = document.createElement("form");
  form.className = "create-form";
  form.noValidate = true;
  form.innerHTML = `
    <header class="form-head">
      <h2>Nueva acción</h2>
      <p>Por defecto se generan ${DEFAULT_DAYS} sesiones, diez años bursátiles.</p>
    </header>
    <div class="asset-fields">${assetFieldsMarkup("create-", ASSET_DEFAULTS, TICKER_FIELD)}</div>
    <p class="form-error" role="alert" hidden></p>
    <button type="submit" class="primary-button">Generar acción</button>
  `;

  const error = query<HTMLParagraphElement>(form, ".form-error");
  const button = query<HTMLButtonElement>(form, "button[type='submit']");
  const idleLabel = button.textContent ?? "Generar acción";

  const model = createModelFields("create-");
  query<HTMLElement>(form, "[data-role='model-fields']").append(model.element);
  query<HTMLElement>(form, "[data-role='profile-field']").append(model.profileElement);

  const advanced = bindAdvancedSettings(form);

  let lastSeed: number | null = null;

  // Sin reportValidity: un control inválido dentro del panel cerrado no se puede enfocar.
  form.addEventListener("submit", (event) => {
    event.preventDefault();
    const request = readRequest();
    if (request === null) {
      return;
    }
    showError(null);
    lastSeed = nextSeed(lastSeed);
    onSubmit({ ...request, seed: lastSeed });
  });

  function setBusy(busy: boolean): void {
    button.disabled = busy;
    advanced.setDisabled(busy);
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
    openFor("model");
    model.showErrors(errors);
    model.focusField(first);
    showError("Revisa los parámetros del modelo.");
    return true;
  }

  function openFor(origin: ErrorOrigin): void {
    if (opensAdvancedSettings(origin)) {
      advanced.open();
    }
  }

  function readRequest(): Omit<SimulationRequest, "seed"> | null {
    const data = new FormData(form);
    const read = (name: string): string => {
      const raw = data.get(name);
      return typeof raw === "string" ? raw : "";
    };
    const ticker = read("ticker").trim().toUpperCase();

    showAssetFieldErrors(form, {});
    if (!/^[A-Z0-9.]{1,8}$/.test(ticker)) {
      showError("El ticker debe tener entre 1 y 8 caracteres: letras, números o punto.");
      query<HTMLElement>(form, "[name='ticker']").focus();
      return null;
    }
    const parsed = parseAssetParameters(read);
    if (!parsed.ok) {
      showAssetFieldErrors(form, { [parsed.field]: parsed.message });
      openFor(parsed.field);
      query<HTMLElement>(form, `[name='${parsed.field}']`).focus();
      showError(null);
      return null;
    }
    const selected = model.selected();
    const values = model.read();
    if (selected === null || values === null) {
      model.showErrors({});
      openFor("model");
      showError("Elige un modelo para generar la acción.");
      return null;
    }
    const errors = validateModelValues(selected, values);
    model.showErrors(errors);
    const firstInvalid = Object.keys(errors).at(0);
    if (firstInvalid !== undefined) {
      openFor("model");
      model.focusField(firstInvalid);
      showError("Revisa los parámetros del modelo.");
      return null;
    }
    return { ticker, ...parsed.value, model: toModelRequest(selected, values) };
  }

  return { element: form, setBusy, showError, showModelErrors };
}

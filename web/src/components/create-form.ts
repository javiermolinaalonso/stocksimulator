import type { SimulationRequest } from "../api/client";
import { DEFAULT_DAYS, parseAssetParameters } from "../asset/params";
import { query } from "../dom";
import { assetFieldsMarkup } from "./asset-fields";

export interface CreateForm {
  element: HTMLFormElement;
  setBusy(busy: boolean): void;
  showError(message: string | null): void;
}

export function createCreateForm(onSubmit: (request: SimulationRequest) => void): CreateForm {
  const form = document.createElement("form");
  form.className = "create-form";
  form.noValidate = true;
  form.innerHTML = `
    <header class="form-head">
      <h2>Nueva acción</h2>
      <p>Por defecto se generan ${DEFAULT_DAYS} sesiones, un año bursátil.</p>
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
  const seedInput = query<HTMLInputElement>(form, "input[name='seed']");
  const dice = query<HTMLButtonElement>(form, "[data-role='random-seed']");
  const idleLabel = button.textContent ?? "Generar acción";

  seedInput.value = String(randomSeed());

  dice.addEventListener("click", () => {
    seedInput.value = String(differentSeed(Number(seedInput.value)));
  });

  form.addEventListener("submit", (event) => {
    event.preventDefault();
    if (!form.reportValidity()) {
      return;
    }
    const request = readRequest(form);
    if (typeof request === "string") {
      showError(request);
      return;
    }
    showError(null);
    onSubmit(request);
  });

  function setBusy(busy: boolean): void {
    button.disabled = busy;
    button.textContent = busy ? "Generando…" : idleLabel;
  }

  function showError(message: string | null): void {
    error.hidden = message === null;
    error.textContent = message ?? "";
  }

  return { element: form, setBusy, showError };
}

function readRequest(form: HTMLFormElement): SimulationRequest | string {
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
  return { ticker, ...parsed.value };
}

function randomSeed(): number {
  return Math.floor(Math.random() * 1_000_000);
}

function differentSeed(current: number): number {
  const next = randomSeed();
  return next === current ? (next + 1) % 1_000_000 : next;
}

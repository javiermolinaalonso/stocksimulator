import type { SimulationRequest } from "../api/client";
import { query } from "../dom";

const DEFAULT_DAYS = 252;
const MAX_DAYS = 5040;
const MAX_PATHS = 100;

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
      <p>Por defecto se generan 252 sesiones, un año bursátil.</p>
    </header>
    <div class="field-grid">
      <label class="field field-wide">
        <span>Ticker</span>
        <input name="ticker" value="ACME" maxlength="8" pattern="[A-Za-z0-9.]{1,8}"
               autocomplete="off" required />
      </label>
      <label class="field">
        <span>Precio inicial</span>
        <input name="initialPrice" type="number" value="100" min="0.01" step="0.01" required />
      </label>
      <label class="field">
        <span>Deriva anual (%)</span>
        <input name="drift" type="number" value="8" step="0.1" required />
      </label>
      <label class="field">
        <span>Volatilidad anual (%)</span>
        <input name="volatility" type="number" value="25" min="0" step="0.1" required />
      </label>
      <label class="field">
        <span>Sesiones</span>
        <input name="days" type="number" value="${DEFAULT_DAYS}" min="1" max="${MAX_DAYS}"
               step="1" required />
      </label>
      <label class="field" title="Cada escenario es una simulación independiente: semilla + índice">
        <span>Escenarios</span>
        <input name="paths" type="number" value="1" min="1" max="${MAX_PATHS}"
               step="1" required />
      </label>
      <div class="field">
        <label for="seed-input">Semilla</label>
        <div class="seed-row">
          <input id="seed-input" name="seed" type="number" value="${randomSeed()}" step="1" required />
          <button type="button" class="dice-button" data-role="random-seed"
                  aria-label="Generar semilla aleatoria" title="Generar semilla aleatoria">
            <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <rect x="3" y="3" width="18" height="18" rx="4" stroke="currentColor"
                    stroke-width="1.8" />
              <circle cx="8" cy="8" r="1.6" fill="currentColor" />
              <circle cx="16" cy="8" r="1.6" fill="currentColor" />
              <circle cx="12" cy="12" r="1.6" fill="currentColor" />
              <circle cx="8" cy="16" r="1.6" fill="currentColor" />
              <circle cx="16" cy="16" r="1.6" fill="currentColor" />
            </svg>
          </button>
        </div>
      </div>
      <label class="field field-wide">
        <span>Fecha de inicio</span>
        <input name="startDate" type="date" value="${todayIso()}" required />
      </label>
    </div>
    <p class="form-error" role="alert" hidden></p>
    <button type="submit" class="primary-button">Generar acción</button>
  `;

  const error = query<HTMLParagraphElement>(form, ".form-error");
  const button = query<HTMLButtonElement>(form, "button[type='submit']");
  const seedInput = query<HTMLInputElement>(form, "input[name='seed']");
  const dice = query<HTMLButtonElement>(form, "[data-role='random-seed']");
  const idleLabel = button.textContent ?? "Generar acción";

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
  const ticker = readText(data, "ticker").trim().toUpperCase();
  const startDate = readText(data, "startDate");
  const initialPrice = readNumber(data, "initialPrice");
  const drift = readNumber(data, "drift");
  const volatility = readNumber(data, "volatility");
  const days = readNumber(data, "days");
  const paths = readNumber(data, "paths");
  const seed = readNumber(data, "seed");

  if (!/^[A-Z0-9.]{1,8}$/.test(ticker)) {
    return "El ticker debe tener entre 1 y 8 caracteres: letras, números o punto.";
  }
  if (!/^\d{4}-\d{2}-\d{2}$/.test(startDate)) {
    return "La fecha de inicio no es válida.";
  }
  if (!Number.isFinite(initialPrice) || initialPrice <= 0) {
    return "El precio inicial debe ser mayor que cero.";
  }
  if (!Number.isFinite(drift)) {
    return "La deriva debe ser un número.";
  }
  if (!Number.isFinite(volatility) || volatility < 0) {
    return "La volatilidad no puede ser negativa.";
  }
  if (!Number.isInteger(days) || days < 1 || days > MAX_DAYS) {
    return `Las sesiones deben estar entre 1 y ${MAX_DAYS}.`;
  }
  if (!Number.isInteger(paths) || paths < 1 || paths > MAX_PATHS) {
    return `Los escenarios deben estar entre 1 y ${MAX_PATHS}.`;
  }
  if (!Number.isInteger(seed)) {
    return "La semilla debe ser un número entero.";
  }

  return {
    ticker,
    startDate,
    days,
    paths,
    seed,
    initialPrice,
    annualDrift: drift / 100,
    annualVolatility: volatility / 100,
  };
}

function readText(data: FormData, name: string): string {
  const raw = data.get(name);
  return typeof raw === "string" ? raw : "";
}

function readNumber(data: FormData, name: string): number {
  const raw = readText(data, name);
  return raw === "" ? Number.NaN : Number(raw);
}

function todayIso(): string {
  const now = new Date();
  const offset = now.getTimezoneOffset() * 60_000;
  return new Date(now.getTime() - offset).toISOString().slice(0, 10);
}

function randomSeed(): number {
  return Math.floor(Math.random() * 1_000_000);
}

function differentSeed(current: number): number {
  const next = randomSeed();
  return next === current ? (next + 1) % 1_000_000 : next;
}

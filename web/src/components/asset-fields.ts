import { ASSET_DEFAULTS, type AssetDefaults, MAX_DAYS, MAX_PATHS } from "../asset/params";
import { query } from "../dom";

// La semilla no lleva valor: la pantalla que monta los campos decide cómo inicializarla.
export function assetFieldsMarkup(
  idPrefix: string,
  defaults: AssetDefaults = ASSET_DEFAULTS,
): string {
  const id = (name: string): string => `${idPrefix}${name}`;
  const errorSlot = (name: string): string =>
    `<p class="field-error" id="${id(`error-${name}`)}" data-field-error="${name}" hidden></p>`;

  return `
      <div class="field">
        <label for="${id("initialPrice")}">Precio inicial</label>
        <input id="${id("initialPrice")}" name="initialPrice" type="number" value="${defaults.initialPrice}"
               min="0.01" step="0.01" required aria-describedby="${id("error-initialPrice")}" />
        ${errorSlot("initialPrice")}
      </div>
      <div class="field">
        <label for="${id("drift")}">Deriva anual (%)</label>
        <input id="${id("drift")}" name="drift" type="number" value="${defaults.drift}"
               step="0.1" required aria-describedby="${id("error-drift")}" />
        ${errorSlot("drift")}
      </div>
      <div class="field">
        <label for="${id("volatility")}">Volatilidad anual (%)</label>
        <input id="${id("volatility")}" name="volatility" type="number" value="${defaults.volatility}"
               min="0" step="0.1" required aria-describedby="${id("error-volatility")}" />
        ${errorSlot("volatility")}
      </div>
      <div class="field">
        <label for="${id("days")}">Sesiones</label>
        <input id="${id("days")}" name="days" type="number" value="${defaults.days}"
               min="1" max="${MAX_DAYS}" step="1" required aria-describedby="${id("error-days")}" />
        ${errorSlot("days")}
      </div>
      <div class="field" title="Cada escenario es una simulación independiente: semilla + índice">
        <label for="${id("paths")}">Escenarios</label>
        <input id="${id("paths")}" name="paths" type="number" value="${defaults.paths}"
               min="1" max="${MAX_PATHS}" step="1" required aria-describedby="${id("error-paths")}" />
        ${errorSlot("paths")}
      </div>
      <div class="field">
        <label for="${id("seed")}">Semilla</label>
        <div class="seed-row">
          <input id="${id("seed")}" name="seed" type="number" step="1" required
                 aria-describedby="${id("error-seed")}" />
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
        ${errorSlot("seed")}
      </div>
      <div class="field field-wide">
        <label for="${id("startDate")}">Fecha de inicio</label>
        <input id="${id("startDate")}" name="startDate" type="date" value="${todayIso()}"
               required aria-describedby="${id("error-startDate")}" />
        ${errorSlot("startDate")}
      </div>
  `;
}

export function bindSeedField(root: HTMLElement): void {
  const seedInput = query<HTMLInputElement>(root, "input[name='seed']");
  const dice = query<HTMLButtonElement>(root, "[data-role='random-seed']");

  seedInput.value = String(randomSeed());
  dice.addEventListener("click", () => {
    seedInput.value = String(differentSeed(Number(seedInput.value)));
  });
}

function randomSeed(): number {
  return Math.floor(Math.random() * 1_000_000);
}

function differentSeed(current: number): number {
  const next = randomSeed();
  return next === current ? (next + 1) % 1_000_000 : next;
}

export function todayIso(): string {
  const now = new Date();
  const offset = now.getTimezoneOffset() * 60_000;
  return new Date(now.getTime() - offset).toISOString().slice(0, 10);
}

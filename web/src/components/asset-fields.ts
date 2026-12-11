import {
  ASSET_DEFAULTS,
  ASSET_FIELD_NAMES,
  type AssetDefaults,
  type AssetFieldName,
  MAX_DAYS,
  MAX_PATHS,
} from "../asset/params";
import { query } from "../dom";

export function assetFieldsMarkup(
  idPrefix: string,
  defaults: AssetDefaults = ASSET_DEFAULTS,
  leading: string = "",
): string {
  const id = (name: string): string => `${idPrefix}${name}`;
  const errorSlot = (name: string): string =>
    `<p class="field-error" id="${id(`error-${name}`)}" data-field-error="${name}" hidden></p>`;
  const priceClass = leading === "" ? "field field-wide" : "field";

  return `
      <div class="field-grid" data-role="primary-fields">
        ${leading}
        <div class="${priceClass}">
          <label for="${id("initialPrice")}">Precio inicial</label>
          <input id="${id("initialPrice")}" name="initialPrice" type="number" value="${defaults.initialPrice}"
                 min="0.01" step="0.01" required aria-describedby="${id("error-initialPrice")}" />
          ${errorSlot("initialPrice")}
        </div>
      </div>
      <div class="field-grid" data-role="profile-fields">
        <div data-role="profile-field"></div>
        <div class="field">
          <label for="${id("days")}">Sesiones</label>
          <input id="${id("days")}" name="days" type="number" value="${defaults.days}"
                 min="1" max="${MAX_DAYS}" step="1" required aria-describedby="${id("error-days")}" />
          ${errorSlot("days")}
        </div>
      </div>
      <details class="advanced-settings" data-role="advanced-settings">
        <summary>Configuración avanzada</summary>
        <fieldset class="field-grid advanced-fields" data-role="advanced-fields">
          <legend class="visually-hidden">Configuración avanzada</legend>
          <div class="field-wide" data-role="model-fields"></div>
          <div class="field" title="Cada escenario es una simulación independiente: semilla + índice">
            <label for="${id("paths")}">Escenarios</label>
            <input id="${id("paths")}" name="paths" type="number" value="${defaults.paths}"
                   min="1" max="${MAX_PATHS}" step="1" required aria-describedby="${id("error-paths")}" />
            ${errorSlot("paths")}
          </div>
          <div class="field field-wide">
            <label for="${id("startDate")}">Fecha de inicio</label>
            <input id="${id("startDate")}" name="startDate" type="date" value="${todayIso()}"
                   required aria-describedby="${id("error-startDate")}" />
            ${errorSlot("startDate")}
          </div>
        </fieldset>
      </details>
  `;
}

export interface AdvancedSettings {
  open(): void;
  setDisabled(disabled: boolean): void;
}

export function bindAdvancedSettings(root: ParentNode): AdvancedSettings {
  const details = query<HTMLDetailsElement>(root, "[data-role='advanced-settings']");
  const summary = query<HTMLElement>(details, "summary");
  const fields = query<HTMLFieldSetElement>(details, "[data-role='advanced-fields']");
  let disabled = false;

  // Mientras se genera, el panel conserva su estado: ni se abre ni se cierra.
  summary.addEventListener("click", (event) => {
    if (disabled) {
      event.preventDefault();
    }
  });

  return {
    open() {
      details.open = true;
    },
    setDisabled(value) {
      disabled = value;
      fields.disabled = value;
      if (value) {
        summary.setAttribute("aria-disabled", "true");
      } else {
        summary.removeAttribute("aria-disabled");
      }
    },
  };
}

export function showAssetFieldErrors(
  root: ParentNode,
  errors: Partial<Record<AssetFieldName, string>>,
): void {
  for (const name of ASSET_FIELD_NAMES) {
    const slot = query<HTMLElement>(root, `[data-field-error='${name}']`);
    const control = query<HTMLElement>(root, `[name='${name}']`);
    const message = errors[name];
    slot.textContent = message ?? "";
    slot.hidden = message === undefined;
    if (message === undefined) {
      control.removeAttribute("aria-invalid");
    } else {
      control.setAttribute("aria-invalid", "true");
    }
  }
}

export function todayIso(): string {
  const now = new Date();
  const offset = now.getTimezoneOffset() * 60_000;
  return new Date(now.getTime() - offset).toISOString().slice(0, 10);
}

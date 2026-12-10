import { ASSET_DEFAULTS, type AssetDefaults, MAX_DAYS, MAX_PATHS } from "../asset/params";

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
      <div class="field-wide" data-role="model-fields"></div>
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
      <div class="field field-wide">
        <label for="${id("startDate")}">Fecha de inicio</label>
        <input id="${id("startDate")}" name="startDate" type="date" value="${todayIso()}"
               required aria-describedby="${id("error-startDate")}" />
        ${errorSlot("startDate")}
      </div>
  `;
}

export function todayIso(): string {
  const now = new Date();
  const offset = now.getTimezoneOffset() * 60_000;
  return new Date(now.getTime() - offset).toISOString().slice(0, 10);
}

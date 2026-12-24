import { allowedCuts, parseHorizon, type ForecastModelId } from "./cut";

export interface ValidationValues {
  from: string;
  to: string;
  model: ForecastModelId;
  horizon: number;
  inner: number;
  outer: number;
}

export interface ValidationFields {
  from: string;
  to: string;
  model: ForecastModelId;
  horizon: string;
  inner: string;
  outer: string;
}

export type ValidationErrors = Partial<
  Record<"from" | "to" | "horizon" | "inner" | "outer", string>
>;

export type ValidationFormResult =
  { ok: true; values: ValidationValues } | { ok: false; errors: ValidationErrors };

export const VALIDATION_DEFAULTS = {
  model: "gjr-garch-t",
  horizon: 14,
  inner: 50,
  outer: 90,
} as const satisfies Omit<ValidationValues, "from" | "to">;

const MIN_INTERVAL = 1;
const MAX_INTERVAL = 99;

export function evaluableCuts(
  dates: readonly string[],
  model: ForecastModelId,
  horizon: number,
): string[] {
  return allowedCuts(dates.slice(0, Math.max(0, dates.length - horizon)), model);
}

export function defaultPeriod(
  dates: readonly string[],
  model: ForecastModelId,
  horizon: number,
): { from: string; to: string } | null {
  const cuts = evaluableCuts(dates, model, horizon);
  // Sin cortes evaluables se propone todo el histórico para que el servidor explique el motivo.
  const period = cuts.length > 0 ? cuts : dates;
  const from = period[0];
  const to = period.at(-1);
  return from === undefined || to === undefined ? null : { from, to };
}

export function countCuts(dates: readonly string[], values: ValidationValues): number {
  return evaluableCuts(dates, values.model, values.horizon).filter(
    (date) => date >= values.from && date <= values.to,
  ).length;
}

function parseInterval(text: string): number | null {
  const percent = Number(text);
  return /^\d+$/.test(text) && percent >= MIN_INTERVAL && percent <= MAX_INTERVAL ? percent : null;
}

export function parseValidationForm(fields: ValidationFields): ValidationFormResult {
  const { from, to, model } = fields;
  const horizon = parseHorizon(fields.horizon);
  const inner = parseInterval(fields.inner);
  const outer = parseInterval(fields.outer);
  const errors: ValidationErrors = {};

  if (from === "") {
    errors.from = "Indica la fecha inicial.";
  } else if (to !== "" && from > to) {
    errors.from = "La fecha «desde» no puede ser posterior a la fecha «hasta».";
  }
  if (to === "") {
    errors.to = "Indica la fecha final.";
  }
  if (horizon === null) {
    errors.horizon = "El plazo debe ser un número entero de 1 a 60 sesiones.";
  }
  const intervalMessage = `El intervalo debe ser un porcentaje entero de ${MIN_INTERVAL} a ${MAX_INTERVAL}.`;
  if (inner === null) {
    errors.inner = intervalMessage;
  } else if (outer !== null && inner >= outer) {
    errors.inner = "El intervalo interior debe ser menor que el exterior.";
  }
  if (outer === null) {
    errors.outer = intervalMessage;
  }

  if (Object.keys(errors).length > 0 || horizon === null || inner === null || outer === null) {
    return { ok: false, errors };
  }
  return { ok: true, values: { from, to, model, horizon, inner, outer } };
}

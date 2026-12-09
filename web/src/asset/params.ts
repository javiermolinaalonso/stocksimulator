import type { SimulationRequest } from "../api/client";
import { TRADING_DAYS_PER_YEAR } from "../volatility";

export const DEFAULT_DAYS = 10 * TRADING_DAYS_PER_YEAR;
export const MAX_DAYS = 5040;
export const MAX_PATHS = 100;

export interface AssetDefaults {
  initialPrice: number;
  drift: number;
  volatility: number;
  days: number;
  paths: number;
}

export const ASSET_DEFAULTS: AssetDefaults = {
  initialPrice: 100,
  drift: 8,
  volatility: 25,
  days: DEFAULT_DAYS,
  paths: 1,
};

export type AssetFieldName =
  "startDate" | "initialPrice" | "drift" | "volatility" | "days" | "paths" | "seed";

export type AssetParameters = Omit<SimulationRequest, "ticker">;

export type AssetParseResult =
  { ok: true; value: AssetParameters } | { ok: false; field: AssetFieldName; message: string };

function fail(field: AssetFieldName, message: string): AssetParseResult {
  return { ok: false, field, message };
}

function toNumber(raw: string): number {
  return raw === "" ? Number.NaN : Number(raw);
}

export function parseAssetParameters(read: (name: AssetFieldName) => string): AssetParseResult {
  const startDate = read("startDate");
  const initialPrice = toNumber(read("initialPrice"));
  const drift = toNumber(read("drift"));
  const volatility = toNumber(read("volatility"));
  const days = toNumber(read("days"));
  const paths = toNumber(read("paths"));
  const seed = toNumber(read("seed"));

  if (!/^\d{4}-\d{2}-\d{2}$/.test(startDate)) {
    return fail("startDate", "La fecha de inicio no es válida.");
  }
  if (!Number.isFinite(initialPrice) || initialPrice <= 0) {
    return fail("initialPrice", "El precio inicial debe ser mayor que cero.");
  }
  if (!Number.isFinite(drift)) {
    return fail("drift", "La deriva debe ser un número.");
  }
  if (!Number.isFinite(volatility) || volatility < 0) {
    return fail("volatility", "La volatilidad no puede ser negativa.");
  }
  if (!Number.isInteger(days) || days < 1 || days > MAX_DAYS) {
    return fail("days", `Las sesiones deben estar entre 1 y ${MAX_DAYS}.`);
  }
  if (!Number.isInteger(paths) || paths < 1 || paths > MAX_PATHS) {
    return fail("paths", `Los escenarios deben estar entre 1 y ${MAX_PATHS}.`);
  }
  if (!Number.isInteger(seed)) {
    return fail("seed", "La semilla debe ser un número entero.");
  }

  return {
    ok: true,
    value: {
      startDate,
      days,
      paths,
      seed,
      initialPrice,
      annualDrift: drift / 100,
      annualVolatility: volatility / 100,
    },
  };
}

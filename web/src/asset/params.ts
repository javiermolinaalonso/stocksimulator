import type { SimulationRequest } from "../api/client";
import { TRADING_DAYS_PER_YEAR } from "../volatility";

export const DEFAULT_DAYS = 10 * TRADING_DAYS_PER_YEAR;
export const MAX_DAYS = 5040;
export const MAX_PATHS = 100;

export interface AssetDefaults {
  initialPrice: number;
  days: number;
  paths: number;
}

export const ASSET_DEFAULTS: AssetDefaults = {
  initialPrice: 100,
  days: DEFAULT_DAYS,
  paths: 1,
};

export type AssetFieldName = "startDate" | "initialPrice" | "days" | "paths";

export const ASSET_FIELD_NAMES: readonly AssetFieldName[] = [
  "startDate",
  "initialPrice",
  "days",
  "paths",
];

export type ErrorOrigin = AssetFieldName | "ticker" | "model" | "strategy";

// Lista explícita de lo que vive en el panel plegable: un campo nuevo no lo abre por omisión.
const ADVANCED_ORIGINS: readonly ErrorOrigin[] = ["days", "paths", "startDate", "model"];

export function opensAdvancedSettings(origin: ErrorOrigin): boolean {
  return ADVANCED_ORIGINS.includes(origin);
}

export type AssetParameters = Omit<SimulationRequest, "ticker" | "model" | "seed">;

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
  const days = toNumber(read("days"));
  const paths = toNumber(read("paths"));

  if (!/^\d{4}-\d{2}-\d{2}$/.test(startDate)) {
    return fail("startDate", "La fecha de inicio no es válida.");
  }
  if (!Number.isFinite(initialPrice) || initialPrice <= 0) {
    return fail("initialPrice", "El precio inicial debe ser mayor que cero.");
  }
  if (!Number.isInteger(days) || days < 1 || days > MAX_DAYS) {
    return fail("days", `Las sesiones deben estar entre 1 y ${MAX_DAYS}.`);
  }
  if (!Number.isInteger(paths) || paths < 1 || paths > MAX_PATHS) {
    return fail("paths", `Los escenarios deben estar entre 1 y ${MAX_PATHS}.`);
  }

  return {
    ok: true,
    value: {
      startDate,
      days,
      paths,
      initialPrice,
    },
  };
}

import type { Candle } from "../api/client";

export type ForecastModelId = "gbm" | "gjr-garch-t";

export interface ForecastModel {
  id: ForecastModelId;
  label: string;
  minSessions: number;
}

// Ids del catálogo del backend; la API no publica los mínimos, que cuentan la vela del corte.
export const FORECAST_MODELS: readonly ForecastModel[] = [
  { id: "gbm", label: "Browniano geométrico", minSessions: 60 },
  { id: "gjr-garch-t", label: "GJR-GARCH (t de Student)", minSessions: 252 },
];

export const DEFAULT_HORIZON = 20;
const MIN_HORIZON = 1;
const MAX_HORIZON = 60;

function minSessions(model: ForecastModelId): number {
  return FORECAST_MODELS.find((m) => m.id === model)!.minSessions;
}

export function allowedCuts(dates: readonly string[], model: ForecastModelId): string[] {
  return dates.slice(minSessions(model) - 1);
}

export function resolveCut(
  dates: readonly string[],
  model: ForecastModelId,
  requested: string | null,
): string | null {
  const cuts = allowedCuts(dates, model);
  if (requested !== null && dates.includes(requested)) {
    return cuts.includes(requested) ? requested : (cuts[0] ?? null);
  }
  return cuts.at(-1) ?? null;
}

export function moveCut(cuts: readonly string[], cut: string, step: 1 | -1): string {
  return cuts[cuts.indexOf(cut) + step] ?? cut;
}

export function cutLimits(
  cuts: readonly string[],
  cut: string,
): { canGoBack: boolean; canGoForward: boolean } {
  return {
    canGoBack: moveCut(cuts, cut, -1) !== cut,
    canGoForward: moveCut(cuts, cut, 1) !== cut,
  };
}

export function historyUpTo(candles: readonly Candle[], cut: string): Candle[] {
  return candles.slice(0, candles.findIndex((c) => c.date === cut) + 1);
}

export function historyShown(candles: readonly Candle[], requested: string | null): Candle[] {
  return requested !== null && candles.some((c) => c.date === requested)
    ? historyUpTo(candles, requested)
    : [...candles];
}

export function parseHorizon(text: string): number | null {
  const horizon = Number(text);
  return /^\d+$/.test(text) && horizon >= MIN_HORIZON && horizon <= MAX_HORIZON ? horizon : null;
}

export function insufficientHistoryMessage(model: ForecastModelId, count: number): string {
  return `Este modelo necesita ${minSessions(model)} sesiones hasta la fecha de corte y esta acción solo tiene ${count}.`;
}

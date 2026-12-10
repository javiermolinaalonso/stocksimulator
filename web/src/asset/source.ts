import type { SimulationResponse, SimulationSummary } from "../api/client";
import { formatDate, formatPercent, formatVolatility } from "../format";
import { formatParameterValue } from "../parameters";
import { candlesAt } from "../series";

export const REAL_TAG = "Real";

const NO_VALUE = "—";
const ORIGIN_LABEL = "Twelve Data";

export interface Fact {
  label: string;
  value: string;
}

export function isReal(item: Pick<SimulationSummary, "source">): boolean {
  return item.source !== "SIMULATED";
}

export function referenceVolatility(detail: SimulationResponse): number {
  if (!isReal(detail)) {
    return detail.model?.referenceVolatility ?? 0;
  }
  return detail.market?.annualizedVolatility ?? 0;
}

export function modelFacts(detail: SimulationResponse): Fact[] {
  const model = detail.model;
  if (model === null) {
    return [];
  }
  return [
    { label: "Modelo", value: model.name },
    ...model.parameters.map((parameter) => ({
      label: parameter.label,
      // formatParameterValue solo lee `type`; el resto del descriptor no aplica a un valor guardado.
      value: formatParameterValue(
        { ...parameter, defaultValue: parameter.value, min: null, max: null, options: [] },
        parameter.value,
      ),
    })),
  ];
}

export function marketFacts(detail: SimulationResponse): Fact[] {
  const market = detail.market;
  const candles = candlesAt(detail.paths, 0);
  const first = candles.at(0);
  const last = candles.at(-1);
  const annualizedReturn = market?.annualizedReturn;
  const annualizedVolatility = market?.annualizedVolatility;
  return [
    { label: "Origen", value: ORIGIN_LABEL },
    { label: "Moneda", value: market?.currency ?? NO_VALUE },
    {
      label: "Periodo",
      value:
        first !== undefined && last !== undefined
          ? `${formatDate(first.date)} → ${formatDate(last.date)}`
          : NO_VALUE,
    },
    { label: "Sesiones", value: String(candles.length) },
    {
      label: "Rent. anual",
      value:
        annualizedReturn !== null &&
        annualizedReturn !== undefined &&
        Number.isFinite(annualizedReturn)
          ? formatPercent(annualizedReturn * 100)
          : NO_VALUE,
    },
    {
      label: "Vol. realizada",
      value:
        annualizedVolatility !== null && annualizedVolatility !== undefined
          ? formatVolatility(annualizedVolatility)
          : NO_VALUE,
    },
  ];
}

export function chartTitle(detail: SimulationResponse): string {
  if (!isReal(detail) || detail.market === null) {
    return detail.ticker;
  }
  if (detail.market.name === detail.market.symbol) {
    return detail.ticker;
  }
  return `${detail.ticker} · ${detail.market.name}`;
}

export function sourceBadge(detail: SimulationResponse): string | null {
  if (!isReal(detail)) {
    return null;
  }
  const currency = detail.market?.currency;
  return currency === null || currency === undefined ? REAL_TAG : `${REAL_TAG} · ${currency}`;
}

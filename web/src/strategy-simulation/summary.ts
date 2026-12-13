import type {
  DistributionDto,
  StrategySimulationResponse,
  StrategySimulationSummary,
} from "../api/client";
import { formatMagnitude } from "../backtest/presentation";
import { formatMoney, formatPercent, trendClass } from "../format";

export const SUMMARY_COLUMNS: readonly string[] = [
  "Media",
  "Mediana",
  "P5",
  "P95",
  "Peor",
  "Mejor",
];

const NOT_AVAILABLE = "—";

export const SUMMARY_TITLE = "Resumen por métrica (Estrategia / DCA)";

export type Side = "strategy" | "dca";
export type Orientation = "higher" | "lower" | "none";

export interface ValuePair {
  strategy: string;
  dca: string;
  better: Side | null;
}

export interface SummaryRow {
  label: string;
  values: ValuePair[];
}

export interface Kpi {
  label: string;
  value: string;
  trend: "up" | "down" | "flat";
}

export interface HistogramBar {
  range: string;
  lossCount: number;
  gainCount: number;
  heightPercent: number;
  label: string;
}

type Formatter = (value: number) => string;
type Rounder = (value: number) => number;

function statistics(distribution: DistributionDto): number[] {
  const { mean, median, p5, p95, worst, best } = distribution;
  return [mean, median, p5, p95, worst, best];
}

function formatCount(value: number): string {
  return String(Math.round(value));
}

function cells(distribution: DistributionDto | null, format: Formatter): string[] {
  return distribution === null
    ? SUMMARY_COLUMNS.map(() => NOT_AVAILABLE)
    : statistics(distribution).map(format);
}

export function betterSide(
  strategy: number | null,
  dca: number | null,
  orientation: Orientation,
): Side | null {
  if (strategy === null || dca === null || orientation === "none" || strategy === dca) {
    return null;
  }
  const strategyWins = orientation === "higher" ? strategy > dca : strategy < dca;
  return strategyWins ? "strategy" : "dca";
}

export function pairSideChars(values: readonly ValuePair[]): number {
  return Math.max(0, ...values.map((pair) => Math.max(pair.strategy.length, pair.dca.length)));
}

// Se compara lo que se lee: el redondeo debe coincidir con el del texto mostrado.
export const roundMoney: Rounder = (value) => Math.sign(value) * Math.round(Math.abs(value));
export const roundTwoDecimals: Rounder = (value) => Number(value.toFixed(2));

function pairRow(
  label: string,
  strategy: DistributionDto | null,
  dca: DistributionDto | null,
  format: Formatter,
  orientation: Orientation,
  round: Rounder = roundTwoDecimals,
): SummaryRow {
  const dcaCells = cells(dca, format);
  const strategyValues = strategy === null ? [] : statistics(strategy);
  const dcaValues = dca === null ? [] : statistics(dca);
  return {
    label,
    values: cells(strategy, format).map((value, index) => {
      const left = strategyValues[index];
      const right = dcaValues[index];
      return {
        strategy: value,
        dca: dcaCells[index] ?? NOT_AVAILABLE,
        better:
          left === undefined || right === undefined
            ? null
            : betterSide(round(left), round(right), orientation),
      };
    }),
  };
}

export function summaryRows(summary: StrategySimulationSummary): SummaryRow[] {
  return [
    pairRow(
      "Rentabilidad",
      summary.totalReturnPercent,
      summary.dcaReturnPercent,
      formatPercent,
      "higher",
    ),
    pairRow("Ganancia", summary.profit, summary.dcaProfit, formatMoney, "higher", roundMoney),
    pairRow(
      "Capital final",
      summary.finalCapital,
      summary.dcaFinalCapital,
      formatMoney,
      "higher",
      roundMoney,
    ),
    pairRow(
      "Máximo drawdown",
      summary.maxDrawdownPercent,
      summary.dcaMaxDrawdownPercent,
      formatMagnitude,
      "lower",
    ),
    pairRow("Nº de operaciones", summary.tradeCount, summary.dcaTradeCount, formatCount, "none"),
    pairRow(
      "% ganadoras",
      summary.winRatePercent,
      summary.dcaWinRatePercent,
      formatMagnitude,
      "higher",
    ),
  ];
}

export function kpis(summary: StrategySimulationSummary): Kpi[] {
  const meanReturn = summary.totalReturnPercent.mean;
  return [
    {
      label: "Rentabilidad media",
      value: formatPercent(meanReturn),
      trend: trendClass(meanReturn),
    },
    { label: "Con beneficio", value: formatMagnitude(summary.profitablePercent), trend: "flat" },
    {
      label: "Drawdown medio",
      value: formatMagnitude(summary.maxDrawdownPercent.mean),
      trend: "flat",
    },
    { label: "Baten al DCA", value: formatMagnitude(summary.beatDcaPercent), trend: "flat" },
  ];
}

export function histogramBars(bins: StrategySimulationResponse["histogram"]): HistogramBar[] {
  const tallest = Math.max(0, ...bins.map((bin) => bin.count));
  return bins.map((bin) => {
    const lower = formatPercent(bin.lowerPercent);
    const upper = formatPercent(bin.upperPercent);
    const noun = bin.count === 1 ? "escenario" : "escenarios";
    return {
      range: `${lower} a ${upper}`,
      lossCount: bin.count - bin.profitableCount,
      gainCount: bin.profitableCount,
      heightPercent: tallest === 0 ? 0 : (bin.count / tallest) * 100,
      label: `${bin.count} ${noun} entre ${lower} y ${upper}`,
    };
  });
}

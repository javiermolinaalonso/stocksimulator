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

export interface ValuePair {
  strategy: string;
  dca: string;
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

function pairRow(
  label: string,
  strategy: DistributionDto | null,
  dca: DistributionDto | null,
  format: Formatter,
): SummaryRow {
  const dcaCells = cells(dca, format);
  return {
    label,
    values: cells(strategy, format).map((value, index) => ({
      strategy: value,
      dca: dcaCells[index] ?? NOT_AVAILABLE,
    })),
  };
}

export function summaryRows(summary: StrategySimulationSummary): SummaryRow[] {
  return [
    pairRow("Rentabilidad", summary.totalReturnPercent, summary.dcaReturnPercent, formatPercent),
    pairRow("Ganancia", summary.profit, summary.dcaProfit, formatMoney),
    pairRow("Capital final", summary.finalCapital, summary.dcaFinalCapital, formatMoney),
    pairRow(
      "Máximo drawdown",
      summary.maxDrawdownPercent,
      summary.dcaMaxDrawdownPercent,
      formatMagnitude,
    ),
    pairRow("Nº de operaciones", summary.tradeCount, summary.dcaTradeCount, formatCount),
    pairRow("% ganadoras", summary.winRatePercent, summary.dcaWinRatePercent, formatMagnitude),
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

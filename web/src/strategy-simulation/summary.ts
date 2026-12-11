import type {
  DistributionDto,
  StrategySimulationResponse,
  StrategySimulationSummary,
} from "../api/client";
import { formatMagnitude, formatPoints } from "../backtest/presentation";
import { formatPercent, formatPrice, trendClass } from "../format";

export const SUMMARY_COLUMNS: readonly string[] = [
  "Media",
  "Mediana",
  "P5",
  "P95",
  "Peor",
  "Mejor",
];

const NOT_AVAILABLE = "—";

export interface SummaryRow {
  label: string;
  values: string[];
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
  return Number.isInteger(value) ? String(value) : value.toFixed(2);
}

function row(label: string, distribution: DistributionDto | null, format: Formatter): SummaryRow {
  return {
    label,
    values:
      distribution === null
        ? SUMMARY_COLUMNS.map(() => NOT_AVAILABLE)
        : statistics(distribution).map(format),
  };
}

export function summaryRows(summary: StrategySimulationSummary): SummaryRow[] {
  return [
    row("Rentabilidad estrategia", summary.totalReturnPercent, formatPercent),
    row("Buy & hold", summary.buyAndHoldReturnPercent, formatPercent),
    row("Diferencia (p. p.)", summary.excessReturnPoints, formatPoints),
    row("Máximo drawdown", summary.maxDrawdownPercent, formatMagnitude),
    row("Nº de operaciones", summary.tradeCount, formatCount),
    row("% ganadoras", summary.winRatePercent, formatMagnitude),
    row("Aportado", summary.contributedCapital, formatPrice),
    row("Capital final", summary.finalCapital, formatPrice),
    row("Ganancia", summary.profit, formatPrice),
    row("Rentabilidad DCA", summary.dcaReturnPercent, formatPercent),
    row("Diferencia vs DCA", summary.dcaDifference, formatPrice),
    row("Efectivo sin invertir", summary.uninvestedCash, formatPrice),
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
      label: "Baten al buy & hold",
      value: formatMagnitude(summary.beatBuyAndHoldPercent),
      trend: "flat",
    },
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

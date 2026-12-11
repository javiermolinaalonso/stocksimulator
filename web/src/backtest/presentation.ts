import { ApiError, type BacktestResponse } from "../api/client";
import { formatDate, formatPercent, formatPrice, trendClass } from "../format";

export const NO_TRADES_MESSAGE = "La estrategia no generó operaciones en este escenario";

const NOT_AVAILABLE = "—";

export type ResultsData = Pick<BacktestResponse, "metrics" | "trades">;

export interface MetricRow {
  label: string;
  value: string;
}

export interface TradeRow {
  entryDate: string;
  entryPrice: string;
  exitDate: string;
  exitPrice: string;
  returnPercent: string;
  profit: string;
  closedAtEnd: string;
  trend: "up" | "down" | "flat";
}

export function metricRows(response: ResultsData): MetricRow[] {
  const { metrics } = response;
  return [
    { label: "Aportado", value: formatPrice(metrics.contributedCapital) },
    { label: "Capital final", value: formatPrice(metrics.finalCapital) },
    { label: "Ganancia", value: formatPrice(metrics.profit) },
    { label: "Rentabilidad total", value: formatPercent(metrics.totalReturnPercent) },
    { label: "Valor final DCA", value: formatPrice(metrics.dcaFinalCapital) },
    { label: "Rentabilidad DCA", value: formatPercent(metrics.dcaReturnPercent) },
    { label: "Diferencia vs DCA", value: formatPrice(metrics.dcaDifference) },
    { label: "Efectivo sin invertir", value: formatPrice(metrics.uninvestedCash) },
    { label: "Buy & hold", value: formatPercent(metrics.buyAndHoldReturnPercent) },
    { label: "Diferencia (p. p.)", value: formatPoints(metrics.excessReturnPoints) },
    { label: "Nº de operaciones", value: String(metrics.tradeCount) },
    {
      label: "% ganadoras",
      value:
        metrics.winRatePercent === null ? NOT_AVAILABLE : formatMagnitude(metrics.winRatePercent),
    },
    { label: "Máximo drawdown", value: formatMagnitude(metrics.maxDrawdownPercent) },
  ];
}

export function tradeRows(response: ResultsData): TradeRow[] {
  return response.trades.map((trade) => ({
    entryDate: formatDate(trade.entryDate),
    entryPrice: formatPrice(trade.entryPrice),
    exitDate: formatDate(trade.exitDate),
    exitPrice: formatPrice(trade.exitPrice),
    returnPercent: formatPercent(trade.returnPercent),
    profit: formatPrice(trade.profit),
    closedAtEnd: trade.closedAtEnd ? "Cerrada al final" : "",
    trend: trendClass(trade.returnPercent),
  }));
}

export function hasTrades(response: ResultsData): boolean {
  return response.trades.length > 0;
}

export function backtestErrorMessage(error: Error): string {
  if (error instanceof ApiError && error.status === 404) {
    return "El activo o el escenario ya no existe";
  }
  return error.message;
}

export function formatPoints(value: number): string {
  return formatPercent(value).replace(/ %$/, " p. p.");
}

export function formatMagnitude(value: number): string {
  return `${value.toFixed(2)} %`;
}

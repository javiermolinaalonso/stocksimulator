import { ApiError, type BacktestResponse, type StrategyDescriptor } from "../api/client";
import { formatDate, formatMoney, formatPercent, formatPrice, trendClass } from "../format";

export const NO_TRADES_MESSAGE = "La estrategia no generó operaciones en este escenario";

const NOT_AVAILABLE = "—";

export type ResultsData = Pick<BacktestResponse, "metrics" | "trades">;

export interface MetricRow {
  label: string;
  value: string;
}

export interface MetricGroup {
  id: "reference" | "strategy";
  title: string;
  rows: MetricRow[];
}

export interface TradeRow {
  entryDate: string;
  entryPrice: string;
  exitDate: string;
  exitPrice: string;
  entryCapital: string;
  exitCapital: string;
  returnPercent: string;
  profit: string;
  closedAtEnd: string;
  trend: "up" | "down" | "flat";
}

export function metricGroups(response: ResultsData, strategyName: string): MetricGroup[] {
  const { metrics } = response;
  return [
    {
      id: "reference",
      title: "Referencia (DCA)",
      rows: [
        { label: "Aportado", value: formatMoney(metrics.contributedCapital) },
        { label: "Valor final DCA", value: formatMoney(metrics.dcaFinalCapital) },
        { label: "Rentabilidad DCA", value: formatPercent(metrics.dcaReturnPercent) },
      ],
    },
    {
      id: "strategy",
      title: `Estrategia: ${strategyName}`,
      rows: [
        { label: "Capital final", value: formatMoney(metrics.finalCapital) },
        { label: "Ganancia", value: formatMoney(metrics.profit) },
        { label: "Rentabilidad total", value: formatPercent(metrics.totalReturnPercent) },
        { label: "Diferencia vs DCA", value: formatMoney(metrics.dcaDifference) },
        { label: "Efectivo sin invertir", value: formatMoney(metrics.uninvestedCash) },
        { label: "Nº de operaciones", value: String(metrics.tradeCount) },
        {
          label: "% ganadoras",
          value:
            metrics.winRatePercent === null
              ? NOT_AVAILABLE
              : formatMagnitude(metrics.winRatePercent),
        },
        { label: "Máximo drawdown", value: formatMagnitude(metrics.maxDrawdownPercent) },
      ],
    },
  ];
}

export function strategyNameFor(
  catalog: Pick<StrategyDescriptor, "id" | "name">[],
  id: string,
): string {
  return catalog.find((strategy) => strategy.id === id)?.name ?? id;
}

export function tradeRows(response: ResultsData): TradeRow[] {
  return response.trades.map((trade) => ({
    entryDate: formatDate(trade.entryDate),
    entryPrice: formatPrice(trade.entryPrice),
    exitDate: formatDate(trade.exitDate),
    exitPrice: formatPrice(trade.exitPrice),
    entryCapital: formatMoney(trade.entryCapital),
    exitCapital: formatMoney(trade.exitCapital),
    returnPercent: formatPercent(trade.returnPercent),
    profit: formatMoney(trade.profit),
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

export function formatMagnitude(value: number): string {
  return `${value.toFixed(2)} %`;
}

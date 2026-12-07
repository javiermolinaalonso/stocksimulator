import type { StrategySimulationResponse } from "../api/client";
import { formatPercent, formatPrice, trendClass } from "../format";
import { formatMagnitude, formatPoints } from "../backtest/presentation";

type Scenario = StrategySimulationResponse["scenarios"][number];

export type ScenarioColumn =
  | "scenario"
  | "seed"
  | "finalPrice"
  | "totalReturn"
  | "buyAndHold"
  | "excess"
  | "trades"
  | "winRate"
  | "maxDrawdown";

export interface SortState {
  column: ScenarioColumn;
  direction: "asc" | "desc";
}

export interface ScenarioRow extends Record<ScenarioColumn, string> {
  trend: "up" | "down" | "flat";
}

export const SCENARIO_COLUMNS: readonly { id: ScenarioColumn; label: string }[] = [
  { id: "scenario", label: "Escenario" },
  { id: "seed", label: "Semilla" },
  { id: "finalPrice", label: "Precio final" },
  { id: "totalReturn", label: "Rentabilidad" },
  { id: "buyAndHold", label: "Buy & hold" },
  { id: "excess", label: "Diferencia" },
  { id: "trades", label: "Operaciones" },
  { id: "winRate", label: "% ganadoras" },
  { id: "maxDrawdown", label: "Drawdown" },
];

export const INITIAL_SORT: SortState = { column: "scenario", direction: "asc" };

const NOT_AVAILABLE = "—";

export function nextSort(current: SortState, column: ScenarioColumn): SortState {
  if (current.column !== column) {
    return { column, direction: "asc" };
  }
  return { column, direction: current.direction === "asc" ? "desc" : "asc" };
}

function sortValue(scenario: Scenario, column: ScenarioColumn): number | null {
  const { metrics } = scenario;
  switch (column) {
    case "scenario":
      return scenario.index;
    case "seed":
      return scenario.seed;
    case "finalPrice":
      return scenario.finalPrice;
    case "totalReturn":
      return metrics.totalReturnPercent;
    case "buyAndHold":
      return metrics.buyAndHoldReturnPercent;
    case "excess":
      return metrics.excessReturnPoints;
    case "trades":
      return metrics.tradeCount;
    case "winRate":
      return metrics.winRatePercent;
    case "maxDrawdown":
      return metrics.maxDrawdownPercent;
  }
}

export function sortScenarios(scenarios: readonly Scenario[], sort: SortState): Scenario[] {
  const sign = sort.direction === "asc" ? 1 : -1;
  return [...scenarios].sort((a, b) => {
    const left = sortValue(a, sort.column);
    const right = sortValue(b, sort.column);
    if (left === null || right === null) {
      if (left === right) {
        return a.index - b.index;
      }
      return left === null ? 1 : -1;
    }
    return sign * (left - right) || a.index - b.index;
  });
}

export function scenarioRow(scenario: Scenario): ScenarioRow {
  const { metrics } = scenario;
  return {
    scenario: String(scenario.index + 1),
    seed: String(scenario.seed),
    finalPrice: formatPrice(scenario.finalPrice),
    totalReturn: formatPercent(metrics.totalReturnPercent),
    buyAndHold: formatPercent(metrics.buyAndHoldReturnPercent),
    excess: formatPoints(metrics.excessReturnPoints),
    trades: String(metrics.tradeCount),
    winRate:
      metrics.winRatePercent === null ? NOT_AVAILABLE : formatMagnitude(metrics.winRatePercent),
    maxDrawdown: formatMagnitude(metrics.maxDrawdownPercent),
    trend: trendClass(metrics.totalReturnPercent),
  };
}

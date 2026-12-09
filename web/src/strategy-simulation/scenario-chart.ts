import type {
  SimulationResponse,
  StrategyScenarioDetail,
  StrategySimulationRequest,
} from "../api/client";

export function toChartDetail(
  request: StrategySimulationRequest,
  detail: StrategyScenarioDetail,
): SimulationResponse {
  return {
    id: `scenario-${detail.index}`,
    ticker: `Escenario ${detail.index + 1}`,
    source: "SIMULATED",
    market: null,
    startDate: request.startDate,
    days: detail.candles.length,
    pathCount: 1,
    seed: detail.seed,
    initialPrice: request.initialPrice,
    annualDrift: request.annualDrift,
    annualVolatility: request.annualVolatility,
    paths: [{ index: 0, candles: detail.candles }],
  };
}

export function scenarioTitle(detail: Pick<StrategyScenarioDetail, "index" | "seed">): string {
  return `Escenario ${detail.index + 1} · semilla ${detail.seed}`;
}

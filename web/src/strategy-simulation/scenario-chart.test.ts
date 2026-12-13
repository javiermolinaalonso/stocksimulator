import { describe, expect, it } from "vitest";
import type { Candle, SimulationResponse } from "../api/client";
import type { AssetParameters } from "../asset/params";
import { buildOverlay } from "../backtest/chart-overlay";
import { MA_CROSSOVER } from "../backtest/strategies.fixture";
import { toSimulationConfig } from "./config";
import { scenarioTitle, toChartDetail } from "./scenario-chart";

type ScenarioDetail = Parameters<typeof toChartDetail>[1];

const ASSET: AssetParameters = {
  startDate: "2026-12-05",
  days: 252,
  paths: 50,
  initialPrice: 100,
};

const MODEL_REQUEST = {
  modelId: "gbm",
  parameters: { annualDrift: "0.08", annualVolatility: "0.25" },
};

const MODEL: ScenarioDetail["model"] = {
  id: "gbm",
  name: "Browniano geométrico",
  referenceVolatility: 0.25,
  parameters: [
    { name: "annualDrift", label: "Deriva anual", type: "PERCENT", value: "0.08" },
    { name: "annualVolatility", label: "Volatilidad anual", type: "PERCENT", value: "0.25" },
  ],
};

const REQUEST = {
  ...toSimulationConfig(ASSET, MODEL_REQUEST, MA_CROSSOVER, {
    parameters: { maType: "SMA", shortWindow: "7", longWindow: "21" },
    initialCapital: 10000,
    monthlyContribution: 0,
    commissionPercent: 0,
  }),
  seed: 42,
};

const CANDLES: Candle[] = [
  { date: "2026-12-07", open: 100, high: 102, low: 99, close: 101, volume: 1000 },
  { date: "2026-12-08", open: 101, high: 104, low: 100, close: 103, volume: 1200 },
  { date: "2026-12-09", open: 103, high: 105, low: 102, close: 104, volume: 900 },
];

function detail(index = 2, seed = 44): ScenarioDetail {
  return {
    index,
    seed,
    model: MODEL,
    candles: CANDLES,
    metrics: {
      initialCapital: 10000,
      finalCapital: 10297.03,
      totalReturnPercent: 2.97,
      tradeCount: 1,
      winningTrades: 1,
      winRatePercent: 100,
      maxDrawdownPercent: 0,
      contributedCapital: 10000,
      profit: 297.03,
      uninvestedCash: 0,
      dcaFinalCapital: 10400,
      dcaReturnPercent: 4,
      dcaDifference: -102.97,
      dcaMaxDrawdownPercent: 0,
      dcaTradeCount: 1,
      dcaWinningTrades: 1,
      dcaWinRatePercent: 100,
    },
    trades: [
      {
        entryDate: "2026-12-07",
        entryPrice: 101,
        exitDate: "2026-12-09",
        exitPrice: 104,
        shares: 99.0099,
        entryCapital: 10000,
        exitCapital: 10297.03,
        profit: 297.03,
        returnPercent: 2.97,
        closedAtEnd: true,
      },
    ],
    indicators: [
      { label: "SMA 7", values: [null, 102, 103] },
      { label: "SMA 21", values: [null, null, 103.5] },
    ],
  };
}

describe("toChartDetail", () => {
  it("adapts the scenario detail to the simulation shape the chart panel renders", () => {
    const expected: SimulationResponse = {
      id: "scenario-2",
      ticker: "Escenario 3",
      source: "SIMULATED",
      market: null,
      startDate: "2026-12-05",
      days: 3,
      pathCount: 1,
      seed: 44,
      initialPrice: 100,
      model: MODEL,
      paths: [{ index: 0, candles: CANDLES }],
    };

    expect(toChartDetail(REQUEST, detail())).toEqual(expected);
  });

  it.each([
    [0, 42, "scenario-0", "Escenario 1"],
    [2, 44, "scenario-2", "Escenario 3"],
    [99, 141, "scenario-99", "Escenario 100"],
  ])(
    "names scenario index %i with seed %i after its one-based position",
    (index, seed, id, ticker) => {
      const chart = toChartDetail(REQUEST, detail(index, seed));

      expect(chart.id).toBe(id);
      expect(chart.ticker).toBe(ticker);
      expect(chart.seed).toBe(seed);
    },
  );

  it("takes the asset parameters from the request and the seed from the detail", () => {
    const request = {
      ...REQUEST,
      seed: 7,
      initialPrice: 50,
    };

    const chart = toChartDetail(request, detail(2, 9));

    expect(chart.seed).toBe(9);
    expect(chart.initialPrice).toBe(50);
  });

  it("takes the model from the scenario detail, so the header and the chart read the model used", () => {
    const model = {
      ...MODEL,
      referenceVolatility: 0.4,
      parameters: [
        { name: "annualVolatility", label: "Volatilidad anual", type: "PERCENT", value: "0.4" },
      ],
    };

    const chart = toChartDetail(REQUEST, { ...detail(), model });

    expect(chart.model).toEqual(model);
  });

  it("counts the days from the candles of the detail, not from the request", () => {
    expect(REQUEST.days).toBe(252);
    expect(toChartDetail(REQUEST, detail()).days).toBe(CANDLES.length);
  });
});

describe("scenarioTitle", () => {
  it.each([
    [2, 44, "Escenario 3 · semilla 44"],
    [0, 42, "Escenario 1 · semilla 42"],
    [99, 141, "Escenario 100 · semilla 141"],
  ])("titles scenario index %i with seed %i", (index, seed, expected) => {
    expect(scenarioTitle(detail(index, seed))).toBe(expected);
  });
});

describe("scenario detail and chart overlay", () => {
  it("detail feeds the existing overlay", () => {
    const scenario = detail();

    expect(buildOverlay(scenario.candles, scenario)).toEqual({
      lines: [
        { label: "SMA 7", values: [null, 102, 103] },
        { label: "SMA 21", values: [null, null, 103.5] },
      ],
      markers: [
        { index: 0, kind: "buy" },
        { index: 2, kind: "sell" },
      ],
    });
  });

  it("places the markers on the candles of the adapted chart path", () => {
    const scenario = detail();
    const chart = toChartDetail(REQUEST, scenario);

    expect(buildOverlay(chart.paths[0]?.candles ?? [], scenario).markers).toEqual([
      { index: 0, kind: "buy" },
      { index: 2, kind: "sell" },
    ]);
  });
});

import { describe, expect, it } from "vitest";
import type { Candle, SimulationResponse, StrategyParameter } from "../api/client";
import { formatDate, formatPercent, formatVolatility } from "../format";
import { formatParameterValue } from "../parameters";
import {
  REAL_TAG,
  chartTitle,
  isReal,
  marketFacts,
  modelFacts,
  referenceVolatility,
  sourceBadge,
} from "./source";

type MarketData = NonNullable<SimulationResponse["market"]>;

const ANNUALIZED_RETURN = 48.783385971121234;
const ANNUALIZED_VOLATILITY = 0.6117988008864013;

const REAL_CANDLES: Candle[] = [
  { date: "2025-01-02", open: 248.93, high: 249.1, low: 241.82, close: 243.85, volume: 55740700 },
  { date: "2025-01-03", open: 243.36, high: 244.18, low: 241.89, close: 243.36, volume: 40244100 },
  { date: "2025-01-06", open: 244.31, high: 247.33, low: 243.2, close: 245.0, volume: 45045600 },
  { date: "2025-01-08", open: 241.92, high: 243.71, low: 240.05, close: 242.7, volume: 37628900 },
];

const MARKET: MarketData = {
  symbol: "AAPL",
  name: "Apple Inc.",
  currency: "USD",
  annualizedReturn: ANNUALIZED_RETURN,
  annualizedVolatility: ANNUALIZED_VOLATILITY,
};

function realDetail(market: Partial<MarketData> = {}): SimulationResponse {
  return {
    id: "6f1c2a8e-3b0d-4c7a-9e51-2d4f8b6a1c03",
    ticker: "AAPL",
    source: "TWELVE_DATA",
    market: { ...MARKET, ...market },
    startDate: "2025-01-02",
    days: REAL_CANDLES.length,
    pathCount: 1,
    seed: 0,
    initialPrice: 248.93,
    model: null,
    paths: [{ index: 0, candles: REAL_CANDLES }],
  };
}

const DRIFT: StrategyParameter = {
  name: "annualDrift",
  label: "Deriva anual",
  type: "PERCENT",
  defaultValue: "0.08",
  min: -1,
  max: 1,
  options: [],
};
const VOLATILITY: StrategyParameter = {
  name: "annualVolatility",
  label: "Volatilidad anual",
  type: "PERCENT",
  defaultValue: "0.25",
  min: 0,
  max: 2,
  options: [],
};

const GBM: NonNullable<SimulationResponse["model"]> = {
  id: "gbm",
  name: "Browniano geométrico",
  referenceVolatility: 0.25,
  parameters: [
    { name: "annualDrift", label: "Deriva anual", type: "PERCENT", value: "0.08" },
    { name: "annualVolatility", label: "Volatilidad anual", type: "PERCENT", value: "0.25" },
  ],
};

function simulatedDetail(model: SimulationResponse["model"] = GBM): SimulationResponse {
  return {
    id: "0b7d4e2f-91a3-4c6e-8f20-5a1b3c9d7e64",
    ticker: "ACME",
    source: "SIMULATED",
    market: null,
    startDate: "2026-12-05",
    days: 2,
    pathCount: 1,
    seed: 42,
    initialPrice: 100,
    model,
    paths: [
      {
        index: 0,
        candles: [
          { date: "2026-12-07", open: 100, high: 102, low: 99, close: 101, volume: 1000 },
          { date: "2026-12-08", open: 101, high: 104, low: 100, close: 103, volume: 1200 },
        ],
      },
    ],
  };
}

const NO_VALUE = "—";

describe("isReal", () => {
  it.each([
    ["TWELVE_DATA", true],
    ["SIMULATED", false],
  ] as const)("treats any source other than SIMULATED as real: %s → %s", (source, expected) => {
    expect(isReal({ source })).toBe(expected);
  });
});

describe("REAL_TAG", () => {
  it("is the label the watchlist shows next to real tickers", () => {
    expect(REAL_TAG).toBe("Real");
  });
});

describe("referenceVolatility", () => {
  it("uses the model volatility of a simulated asset", () => {
    expect(referenceVolatility(simulatedDetail())).toBe(0.25);
  });

  it("takes the reference volatility of the model, not its volatility parameter", () => {
    const model = { ...GBM, referenceVolatility: 0.4 };

    expect(referenceVolatility(simulatedDetail(model))).toBe(0.4);
  });

  it("uses the realized volatility of the period for a real ticker, which has no model", () => {
    expect(referenceVolatility(realDetail())).toBe(ANNUALIZED_VOLATILITY);
  });

  it("returns 0, meaning no reference line, when the realized volatility is unknown", () => {
    const detail = realDetail({ annualizedVolatility: null });

    expect(referenceVolatility(detail)).toBe(0);
  });
});

describe("marketFacts", () => {
  it("lists origin, currency, period, sessions, annualized return and realized volatility in order", () => {
    expect(marketFacts(realDetail())).toEqual([
      { label: "Origen", value: "Twelve Data" },
      { label: "Moneda", value: "USD" },
      { label: "Periodo", value: `${formatDate("2025-01-02")} → ${formatDate("2025-01-08")}` },
      { label: "Sesiones", value: "4" },
      { label: "Rent. anual", value: formatPercent(ANNUALIZED_RETURN * 100) },
      { label: "Vol. realizada", value: formatVolatility(ANNUALIZED_VOLATILITY) },
    ]);
  });

  it("formats the realized volatility as a percentage with two decimals", () => {
    const facts = marketFacts(realDetail());

    expect(facts.find((fact) => fact.label === "Vol. realizada")?.value).toBe("61.18 %");
  });

  it.each<[string, Partial<MarketData>]>([
    ["Moneda", { currency: null }],
    ["Rent. anual", { annualizedReturn: null }],
    ["Vol. realizada", { annualizedVolatility: null }],
  ])("shows a dash in %s when its value is null", (label, market) => {
    const facts = marketFacts(realDetail(market));

    expect(facts.find((fact) => fact.label === label)?.value).toBe(NO_VALUE);
  });
});

describe("modelFacts", () => {
  it("lists the model name and then its parameters in order for a generated asset", () => {
    expect(modelFacts(simulatedDetail())).toEqual([
      { label: "Modelo", value: "Browniano geométrico" },
      { label: "Deriva anual", value: formatParameterValue(DRIFT, "0.08") },
      { label: "Volatilidad anual", value: formatParameterValue(VOLATILITY, "0.25") },
    ]);
  });

  it("shows PERCENT parameters as percentages with two decimals, not as fractions", () => {
    const values = modelFacts(simulatedDetail()).map((fact) => fact.value);

    expect(values).toEqual(["Browniano geométrico", "8.00 %", "25.00 %"]);
  });

  it("shows the parameters that are not PERCENT as stored", () => {
    const model = {
      ...GBM,
      parameters: [{ name: "window", label: "Ventana", type: "INTEGER", value: "21" }],
    };

    expect(modelFacts(simulatedDetail(model))).toEqual([
      { label: "Modelo", value: "Browniano geométrico" },
      { label: "Ventana", value: "21" },
    ]);
  });

  it("shows no model rows for an imported asset", () => {
    expect(modelFacts(realDetail())).toEqual([]);
  });
});

describe("chartTitle", () => {
  it("joins the symbol and the instrument name for a real ticker", () => {
    expect(chartTitle(realDetail())).toBe("AAPL · Apple Inc.");
  });

  it("shows only the ticker when the source gives no instrument name", () => {
    expect(chartTitle(realDetail({ name: "AAPL" }))).toBe("AAPL");
  });

  it("keeps the stored ticker when the name is the symbol", () => {
    const detail = { ...realDetail({ symbol: "AAPL", name: "AAPL" }), ticker: "AAPL-001" };

    expect(chartTitle(detail)).toBe("AAPL-001");
  });

  it("keeps the bare ticker for a simulated asset", () => {
    expect(chartTitle(simulatedDetail())).toBe("ACME");
  });
});

describe("sourceBadge", () => {
  it("tags a real ticker with its currency", () => {
    expect(sourceBadge(realDetail())).toBe("Real · USD");
  });

  it("tags a real ticker without currency with the bare label", () => {
    expect(sourceBadge(realDetail({ currency: null }))).toBe("Real");
  });

  it("has no badge for a simulated asset", () => {
    expect(sourceBadge(simulatedDetail())).toBeNull();
  });
});

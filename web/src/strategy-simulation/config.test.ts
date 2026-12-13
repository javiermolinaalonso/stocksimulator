import { describe, expect, it } from "vitest";
import { ApiError, type PriceModel, type PriceModelRequest } from "../api/client";
import { ASSET_DEFAULTS, type AssetParameters } from "../asset/params";
import { type BacktestFormValues, toBacktestRequest } from "../backtest/form";
import { BUY_THE_DIP, MA_CROSSOVER } from "../backtest/strategies.fixture";
import { assetFieldsMarkup } from "../components/asset-fields";
import { formatMoney } from "../format";
import {
  STRATEGY_SIMULATION_DEFAULTS,
  configSummary,
  loadingMessage,
  simulationErrorMessage,
  toSimulationConfig,
} from "./config";

const ASSET: AssetParameters = {
  startDate: "2026-12-05",
  days: 252,
  paths: 50,
  initialPrice: 100,
};

const SEED = 42;

const MODEL_REQUEST: PriceModelRequest = {
  modelId: "gbm",
  parameters: { annualDrift: "0.08", annualVolatility: "0.25" },
};

const GBM: PriceModel = {
  id: "gbm",
  name: "Browniano geométrico",
  parameters: [
    {
      name: "annualDrift",
      label: "Deriva anual",
      type: "PERCENT",
      defaultValue: "0.08",
      min: -1,
      max: 1,
      options: [],
    },
    {
      name: "annualVolatility",
      label: "Volatilidad anual",
      type: "PERCENT",
      defaultValue: "0.25",
      min: 0,
      max: 2,
      options: [],
    },
  ],
  defaultProfileId: "large-cap",
  profiles: [],
};

function strategyValues(overrides: Partial<BacktestFormValues> = {}): BacktestFormValues {
  return {
    parameters: { maType: "SMA", shortWindow: "7", longWindow: "21" },
    initialCapital: 10000,
    monthlyContribution: 0,
    commissionPercent: 0,
    ...overrides,
  };
}

function build(values: BacktestFormValues = strategyValues()) {
  return toSimulationConfig(ASSET, MODEL_REQUEST, MA_CROSSOVER, values);
}

const GENERIC_ERROR = "No se pudo completar la simulación. Inténtalo de nuevo.";

describe("STRATEGY_SIMULATION_DEFAULTS", () => {
  it("uses 50 scenarios and the new stock defaults for the rest", () => {
    expect(STRATEGY_SIMULATION_DEFAULTS).toEqual({
      initialPrice: 100,
      days: 2520,
      paths: 50,
    });
  });

  it("renders the strategy form with the same sessions as the new stock form", () => {
    const markup = assetFieldsMarkup("strategy-", STRATEGY_SIMULATION_DEFAULTS);
    const input = (name: string) =>
      new RegExp(`<input\\b[^>]*\\bname="${name}"[^>]*>`).exec(markup)?.[0] ?? "";

    expect(input("days")).toContain('value="2520"');
    expect(input("paths")).toContain('value="50"');
  });

  it("inherits every default but paths from the new stock form", () => {
    expect(STRATEGY_SIMULATION_DEFAULTS).toEqual({ ...ASSET_DEFAULTS, paths: 50 });
  });

  it("does not mutate the new stock defaults", () => {
    expect(ASSET_DEFAULTS.paths).toBe(1);
  });
});

describe("toSimulationConfig", () => {
  it("has no seed property", () => {
    expect(build()).not.toHaveProperty("seed");
  });

  it("returns the asset with the model and the strategy nested", () => {
    expect({ ...build(), seed: SEED }).toEqual({
      startDate: "2026-12-05",
      days: 252,
      paths: 50,
      seed: 42,
      initialPrice: 100,
      model: {
        modelId: "gbm",
        parameters: { annualDrift: "0.08", annualVolatility: "0.25" },
      },
      strategy: {
        strategyId: "ma-crossover",
        parameters: { maType: "SMA", shortWindow: "7", longWindow: "21" },
        initialCapital: 10000,
        monthlyContribution: 0,
        commissionPercent: 0,
      },
    });
  });

  it("builds the strategy block with toBacktestRequest, contribution included", () => {
    const values = strategyValues({ initialCapital: 0, monthlyContribution: 250.5 });

    expect(build(values).strategy).toEqual(toBacktestRequest(MA_CROSSOVER, values));
    expect(build(values).strategy.monthlyContribution).toBe(250.5);
  });

  it("does not send drift or volatility at the top level", () => {
    const request = build();

    expect(request).not.toHaveProperty("annualDrift");
    expect(request).not.toHaveProperty("annualVolatility");
  });

  it("keeps the model parameters as fractions and commission as a percentage", () => {
    const request = build(strategyValues({ commissionPercent: 0.1 }));

    expect(request.model.parameters).toEqual({ annualDrift: "0.08", annualVolatility: "0.25" });
    expect(request.strategy.commissionPercent).toBe(0.1);
  });

  it("copies the parameters so later edits do not change the request", () => {
    const values = strategyValues();
    const request = build(values);

    values.parameters["shortWindow"] = "9";

    expect(request.strategy.parameters).toEqual({
      maType: "SMA",
      shortWindow: "7",
      longWindow: "21",
    });
  });
});

describe("configSummary", () => {
  it("summarizes the collapsed configuration with the model after the seed", () => {
    expect(configSummary(build(), MA_CROSSOVER, GBM, SEED)).toEqual([
      { label: "Escenarios", value: "50" },
      { label: "Sesiones", value: "252" },
      { label: "Semilla", value: "42" },
      { label: "Modelo", value: "Browniano geométrico" },
      { label: "Deriva anual", value: "8.00 %" },
      { label: "Volatilidad anual", value: "25.00 %" },
      { label: "Estrategia", value: "Cruce de medias" },
      { label: "Parámetros", value: "SMA · 7 · 21" },
      { label: "Capital", value: "$10.000" },
      { label: "Aportación mensual", value: formatMoney(0) },
      { label: "Comisión", value: "0 %" },
    ]);
  });

  it("omits the seed row when there is no seed yet", () => {
    const labels = configSummary(build(), MA_CROSSOVER, GBM, null).map((row) => row.label);

    expect(labels).toEqual([
      "Escenarios",
      "Sesiones",
      "Modelo",
      "Deriva anual",
      "Volatilidad anual",
      "Estrategia",
      "Parámetros",
      "Capital",
      "Aportación mensual",
      "Comisión",
    ]);
  });

  it("shows a seed of zero", () => {
    expect(configSummary(build(), MA_CROSSOVER, GBM, 0)).toContainEqual({
      label: "Semilla",
      value: "0",
    });
  });

  it("lists the parameters in the order of the object", () => {
    const request = build(
      strategyValues({ parameters: { longWindow: "21", shortWindow: "7", maType: "EMA" } }),
    );

    expect(configSummary(request, MA_CROSSOVER, GBM, SEED)).toContainEqual({
      label: "Parámetros",
      value: "21 · 7 · EMA",
    });
  });

  it("shows the monthly contribution formatted as money right after the capital", () => {
    const rows = configSummary(
      build(strategyValues({ monthlyContribution: 1234.5 })),
      MA_CROSSOVER,
      GBM,
      SEED,
    );
    const capital = rows.findIndex((row) => row.label === "Capital");

    expect(rows[capital + 1]).toEqual({
      label: "Aportación mensual",
      value: formatMoney(1234.5),
    });
  });

  it("shows a fractional commission as typed", () => {
    const request = build(strategyValues({ commissionPercent: 0.1 }));

    expect(configSummary(request, MA_CROSSOVER, GBM, SEED)).toContainEqual({
      label: "Comisión",
      value: "0.1 %",
    });
  });
});

describe("buy-the-dip percent parameters", () => {
  function dipRequest(drawdown: string) {
    return toSimulationConfig(ASSET, MODEL_REQUEST, BUY_THE_DIP, {
      parameters: { drawdown, peakWindow: "252" },
      initialCapital: 10000,
      monthlyContribution: 0,
      commissionPercent: 0,
    });
  }

  it("sends the buy-the-dip drawdown as a fraction to the strategy simulation", () => {
    expect(dipRequest("10").strategy.parameters).toEqual({ drawdown: "0.1", peakWindow: "252" });
  });

  it.each([
    ["10", "10 · 252"],
    ["12.5", "12.5 · 252"],
  ])("summarizes the drawdown %s in percent units", (drawdown, parameters) => {
    const rows = configSummary(dipRequest(drawdown), BUY_THE_DIP, GBM, SEED);

    expect(rows).toContainEqual({ label: "Estrategia", value: "Compra tras caídas" });
    expect(rows).toContainEqual({ label: "Parámetros", value: parameters });
  });

  it("shows a request parameter the descriptor does not declare as is", () => {
    const request = build();
    const withExtra = {
      ...request,
      strategy: { ...request.strategy, parameters: { extra: "x" } },
    };

    expect(configSummary(withExtra, MA_CROSSOVER, GBM, SEED)).toContainEqual({
      label: "Parámetros",
      value: "x",
    });
  });
});

describe("loadingMessage", () => {
  it.each([
    [1, "Simulando 1 escenario…"],
    [50, "Simulando 50 escenarios…"],
  ])("announces %i scenarios", (paths, expected) => {
    expect(loadingMessage(paths)).toBe(expected);
  });
});

describe("simulationErrorMessage", () => {
  it("shows the server message of a strategy parameter error", () => {
    const error = new ApiError("La ventana corta debe ser menor que la larga", 400, "shortWindow");

    expect(simulationErrorMessage(error)).toBe("La ventana corta debe ser menor que la larga");
  });

  it.each([
    ["a server error", new ApiError("x", 500)],
    ["a network error", new Error("Failed to fetch")],
  ])("shows a generic Spanish message for %s", (_case, error) => {
    expect(simulationErrorMessage(error)).toBe(GENERIC_ERROR);
  });
});

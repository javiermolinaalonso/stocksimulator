import { describe, expect, it } from "vitest";
import { ApiError } from "../api/client";
import { ASSET_DEFAULTS, type AssetParameters } from "../asset/params";
import type { BacktestFormValues } from "../backtest/form";
import { assetFieldsMarkup } from "../components/asset-fields";
import {
  STRATEGY_SIMULATION_DEFAULTS,
  configSummary,
  loadingMessage,
  simulationErrorMessage,
  toSimulationRequest,
} from "./config";

const ASSET: AssetParameters = {
  startDate: "2026-12-05",
  days: 252,
  paths: 50,
  seed: 42,
  initialPrice: 100,
  annualDrift: 0.08,
  annualVolatility: 0.25,
};

const STRATEGY_ID = "ma-crossover";
const STRATEGY_NAME = "Cruce de medias";

function strategyValues(overrides: Partial<BacktestFormValues> = {}): BacktestFormValues {
  return {
    parameters: { maType: "SMA", shortWindow: "7", longWindow: "21" },
    initialCapital: 10000,
    commissionPercent: 0,
    ...overrides,
  };
}

const GENERIC_ERROR = "No se pudo completar la simulación. Inténtalo de nuevo.";

describe("STRATEGY_SIMULATION_DEFAULTS", () => {
  it("uses 50 scenarios and the new stock defaults for the rest", () => {
    expect(STRATEGY_SIMULATION_DEFAULTS).toEqual({
      initialPrice: 100,
      drift: 8,
      volatility: 25,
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

describe("toSimulationRequest", () => {
  it("returns the asset with the strategy nested under strategy", () => {
    expect(toSimulationRequest(ASSET, STRATEGY_ID, strategyValues())).toEqual({
      startDate: "2026-12-05",
      days: 252,
      paths: 50,
      seed: 42,
      initialPrice: 100,
      annualDrift: 0.08,
      annualVolatility: 0.25,
      strategy: {
        strategyId: "ma-crossover",
        parameters: { maType: "SMA", shortWindow: "7", longWindow: "21" },
        initialCapital: 10000,
        commissionPercent: 0,
      },
    });
  });

  it("keeps drift and volatility as fractions and commission as a percentage", () => {
    const request = toSimulationRequest(
      ASSET,
      STRATEGY_ID,
      strategyValues({ commissionPercent: 0.1 }),
    );

    expect(request.annualDrift).toBe(0.08);
    expect(request.annualVolatility).toBe(0.25);
    expect(request.strategy.commissionPercent).toBe(0.1);
  });

  it("copies the parameters so later edits do not change the request", () => {
    const values = strategyValues();
    const request = toSimulationRequest(ASSET, STRATEGY_ID, values);

    values.parameters["shortWindow"] = "9";

    expect(request.strategy.parameters).toEqual({
      maType: "SMA",
      shortWindow: "7",
      longWindow: "21",
    });
  });
});

describe("configSummary", () => {
  it("summarizes the collapsed configuration", () => {
    const request = toSimulationRequest(ASSET, STRATEGY_ID, strategyValues());

    expect(configSummary(request, STRATEGY_NAME)).toEqual([
      { label: "Escenarios", value: "50" },
      { label: "Sesiones", value: "252" },
      { label: "Semilla", value: "42" },
      { label: "Estrategia", value: "Cruce de medias" },
      { label: "Parámetros", value: "SMA · 7 · 21" },
      { label: "Capital", value: "10.000,00" },
      { label: "Comisión", value: "0 %" },
    ]);
  });

  it("lists the parameters in the order of the object", () => {
    const request = toSimulationRequest(
      ASSET,
      STRATEGY_ID,
      strategyValues({ parameters: { longWindow: "21", shortWindow: "7", maType: "EMA" } }),
    );

    expect(configSummary(request, STRATEGY_NAME)).toContainEqual({
      label: "Parámetros",
      value: "21 · 7 · EMA",
    });
  });

  it("shows a fractional commission as typed", () => {
    const request = toSimulationRequest(
      ASSET,
      STRATEGY_ID,
      strategyValues({ commissionPercent: 0.1 }),
    );

    expect(configSummary(request, STRATEGY_NAME)).toContainEqual({
      label: "Comisión",
      value: "0.1 %",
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

import { describe, expect, it } from "vitest";
import type { PriceModel } from "../api/client";
import { modelDefaults, toModelRequest, validateModelValues } from "./model";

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

const DEFAULT_VALUES = { annualDrift: "8", annualVolatility: "25" };

describe("modelDefaults", () => {
  it("shows the percent defaults of the model in percent units", () => {
    expect(modelDefaults(GBM)).toEqual(DEFAULT_VALUES);
  });
});

describe("toModelRequest", () => {
  it("sends the model id with the percent values as exact fractions", () => {
    expect(toModelRequest(GBM, DEFAULT_VALUES)).toEqual({
      modelId: "gbm",
      parameters: { annualDrift: "0.08", annualVolatility: "0.25" },
    });
  });

  // CA-2: la misma operación que hacía parseAssetParameters, para que la misma semilla dé las mismas velas.
  it.each([
    ["8", "0.08"],
    ["25", "0.25"],
    ["7", "0.07"],
    ["-5", "-0.05"],
    ["0", "0"],
  ])("sends %s as the fraction %s", (typed, fraction) => {
    const request = toModelRequest(GBM, { annualDrift: typed, annualVolatility: "25" });

    expect(request.parameters?.["annualDrift"]).toBe(fraction);
  });

  it("sends the same text as the legacy division by 100", () => {
    const request = toModelRequest(GBM, { annualDrift: "8.3", annualVolatility: "17.5" });

    expect(request.parameters).toEqual({
      annualDrift: String(8.3 / 100),
      annualVolatility: String(17.5 / 100),
    });
  });

  it("trims the typed values before converting them", () => {
    const request = toModelRequest(GBM, { annualDrift: " 8 ", annualVolatility: "25" });

    expect(request.parameters?.["annualDrift"]).toBe("0.08");
  });
});

describe("validateModelValues", () => {
  it("accepts the defaults and the limits of the ranges", () => {
    expect(validateModelValues(GBM, DEFAULT_VALUES)).toEqual({});
    expect(validateModelValues(GBM, { annualDrift: "-100", annualVolatility: "200" })).toEqual({});
    expect(validateModelValues(GBM, { annualDrift: "100", annualVolatility: "0" })).toEqual({});
  });

  it("reports a volatility below its range on that parameter", () => {
    expect(validateModelValues(GBM, { annualDrift: "8", annualVolatility: "-1" })).toEqual({
      annualVolatility: "Debe estar entre 0 % y 200 %",
    });
  });

  it("reports an empty drift as not a number", () => {
    expect(validateModelValues(GBM, { annualDrift: "", annualVolatility: "25" })).toEqual({
      annualDrift: "Introduce un número",
    });
  });

  it("reports every invalid parameter at once", () => {
    expect(validateModelValues(GBM, { annualDrift: "abc", annualVolatility: "201" })).toEqual({
      annualDrift: "Introduce un número",
      annualVolatility: "Debe estar entre 0 % y 200 %",
    });
  });

  it("reports a drift above its range", () => {
    expect(validateModelValues(GBM, { annualDrift: "101", annualVolatility: "25" })).toEqual({
      annualDrift: "Debe estar entre -100 % y 100 %",
    });
  });
});

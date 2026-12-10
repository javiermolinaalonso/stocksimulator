import { describe, expect, it } from "vitest";
import type { PriceModel } from "../api/client";
import { modelDefaults } from "./model";
import {
  CUSTOM_PROFILE_ID,
  initialSelection,
  profileDisplayValues,
  profileOptions,
  selectionAfterEdit,
  selectionForModelChange,
  type ProfileSelection,
} from "./profiles";

// El guard del arnés no permite un fixture compartido fuera de *.test.ts: el catálogo vive aquí.
type StrategyParameter = PriceModel["parameters"][number];

const parameter = (
  name: string,
  type: string,
  defaultValue: string,
  min: number,
  max: number,
): StrategyParameter => ({ name, label: name, type, defaultValue, min, max, options: [] });

const GBM_PARAMETERS = [
  parameter("annualDrift", "PERCENT", "0.08", -1, 1),
  parameter("annualVolatility", "PERCENT", "0.25", 0, 2),
];
const GJR_GARCH_PARAMETERS = [
  parameter("annualDrift", "PERCENT", "0.08", -1, 1),
  parameter("longRunVolatility", "PERCENT", "0.25", 0.01, 2),
  parameter("alpha", "DECIMAL", "0.05", 0, 1),
  parameter("beta", "DECIMAL", "0.88", 0, 1),
  parameter("gamma", "DECIMAL", "0.06", 0, 1),
  parameter("degreesOfFreedom", "DECIMAL", "7.0", 2, 100),
];

const profile = (
  id: string,
  name: string,
  parameters: StrategyParameter[],
  contractValues: string[],
): PriceModel["profiles"][number] => ({
  id,
  name,
  values: parameters.map((source, index) => ({
    name: source.name,
    label: source.label,
    type: source.type,
    value: contractValues[index] ?? "",
  })),
});

// Por perfil: deriva, volatilidad, α, β, γ y ν; GBM usa solo los dos primeros.
const PROFILE_TABLE: [string, string, string[]][] = [
  ["global-index", "Índice global", ["0.07", "0.15", "0.03", "0.9", "0.1", "10.0"]],
  ["sector-index", "Índice sectorial", ["0.08", "0.2", "0.04", "0.89", "0.08", "8.0"]],
  ["large-cap", "Acción de gran capitalización", ["0.08", "0.25", "0.05", "0.88", "0.06", "7.0"]],
  ["small-cap", "Acción de pequeña capitalización", ["0.1", "0.4", "0.08", "0.85", "0.04", "6.0"]],
];

const priceModel = (id: string, name: string, parameters: StrategyParameter[]): PriceModel => ({
  id,
  name,
  parameters,
  defaultProfileId: "large-cap",
  profiles: PROFILE_TABLE.map(([profileId, profileName, values]) =>
    profile(profileId, profileName, parameters, values),
  ),
});

const GBM = priceModel("gbm", "Movimiento browniano geométrico", GBM_PARAMETERS);
const GJR_GARCH = priceModel("gjr-garch-t", "GJR-GARCH (t de Student)", GJR_GARCH_PARAMETERS);

const PROFILE_IDS = ["global-index", "sector-index", "large-cap", "small-cap"];
const NAMES = [
  "Índice global",
  "Índice sectorial",
  "Acción de gran capitalización",
  "Acción de pequeña capitalización",
];
const LARGE_CAP: ProfileSelection = { current: "large-cap", named: "large-cap" };
const NO_PROFILES: PriceModel = { ...GBM, profiles: [] };

describe("initialSelection", () => {
  it("selects the default profile of the catalog as current and named", () => {
    expect(initialSelection(GBM)).toEqual(LARGE_CAP);
  });

  it("fills the fields of the default profile with the model defaults", () => {
    expect(profileDisplayValues(GBM, "large-cap")).toEqual(modelDefaults(GBM));
    expect(profileDisplayValues(GBM, "large-cap")).toEqual({
      annualDrift: "8",
      annualVolatility: "25",
    });
  });
});

describe("profileOptions", () => {
  it("lists the four profiles in order without the custom option", () => {
    expect(profileOptions(GBM, LARGE_CAP)).toEqual(
      PROFILE_IDS.map((id, index) => ({ id, name: NAMES[index] })),
    );
  });

  it("appends the custom option at the end only while custom is current", () => {
    const options = profileOptions(GBM, { current: CUSTOM_PROFILE_ID, named: "large-cap" });

    expect(options).toHaveLength(5);
    expect(options[4]).toEqual({ id: "custom", name: "Personalizado" });
  });

  it("returns no options for a model without profiles", () => {
    expect(profileOptions(NO_PROFILES, LARGE_CAP)).toEqual([]);
  });
});

describe("profileDisplayValues", () => {
  it("fills the percent fields of a GBM profile in screen units", () => {
    expect(profileDisplayValues(GBM, "small-cap")).toEqual({
      annualDrift: "10",
      annualVolatility: "40",
    });
  });

  it("fills the six GJR-GARCH fields without floating point noise", () => {
    expect(profileDisplayValues(GJR_GARCH, "global-index")).toEqual({
      annualDrift: "7",
      longRunVolatility: "15",
      alpha: "0.03",
      beta: "0.9",
      gamma: "0.1",
      degreesOfFreedom: "10",
    });
  });

  it("falls back to the model defaults for an unknown profile", () => {
    expect(profileDisplayValues(GBM, "desconocido")).toEqual(modelDefaults(GBM));
  });

  it("falls back to the model defaults for a model without profiles", () => {
    expect(profileDisplayValues(NO_PROFILES, "large-cap")).toEqual(modelDefaults(NO_PROFILES));
  });

  // CA-6: misma deriva y misma volatilidad en los dos modelos para cada perfil.
  it.each(PROFILE_IDS)("shows the same drift and volatility in both models for %s", (id) => {
    const gbm = profileDisplayValues(GBM, id);
    const gjr = profileDisplayValues(GJR_GARCH, id);

    expect(gbm["annualDrift"]).toBe(gjr["annualDrift"]);
    expect(gbm["annualVolatility"]).toBe(gjr["longRunVolatility"]);
  });
});

describe("selectionAfterEdit", () => {
  it("switches to custom and keeps the last named profile when no profile matches", () => {
    const selection = selectionAfterEdit(GBM, LARGE_CAP, {
      annualDrift: "8",
      annualVolatility: "30",
    });

    expect(selection).toEqual({ current: "custom", named: "large-cap" });
  });

  it.each([
    [{ annualDrift: "8", annualVolatility: "25" }, "large-cap"],
    [{ annualDrift: "8.0", annualVolatility: "25" }, "large-cap"],
    [{ annualDrift: "10", annualVolatility: "40" }, "small-cap"],
    [{ annualDrift: "7", annualVolatility: "15.0" }, "global-index"],
  ])("detects the profile whose values match %j", (values, expected) => {
    expect(selectionAfterEdit(GBM, { current: "custom", named: "large-cap" }, values)).toEqual({
      current: expected,
      named: expected,
    });
  });

  it.each([
    ["empty", ""],
    ["not numeric", "abc"],
  ])("does not match when a field is %s", (_label, typed) => {
    const selection = selectionAfterEdit(
      GBM,
      { current: "small-cap", named: "small-cap" },
      {
        annualDrift: typed,
        annualVolatility: "25",
      },
    );

    expect(selection).toEqual({ current: "custom", named: "small-cap" });
  });

  it("matches a GJR-GARCH profile only when all six fields coincide", () => {
    const values = profileDisplayValues(GJR_GARCH, "sector-index");

    expect(selectionAfterEdit(GJR_GARCH, LARGE_CAP, values)).toEqual({
      current: "sector-index",
      named: "sector-index",
    });
    expect(selectionAfterEdit(GJR_GARCH, LARGE_CAP, { ...values, beta: "0.9" }).current).toBe(
      "custom",
    );
  });

  it("is custom for a model without profiles", () => {
    expect(
      selectionAfterEdit(NO_PROFILES, LARGE_CAP, { annualDrift: "8", annualVolatility: "25" })
        .current,
    ).toBe("custom");
  });
});

describe("selectionForModelChange", () => {
  it("returns to the last named profile when custom was active", () => {
    expect(selectionForModelChange({ current: "custom", named: "sector-index" })).toEqual({
      current: "sector-index",
      named: "sector-index",
    });
  });

  it("fills the new model with the named profile, not with the edits of the old one", () => {
    const selection = selectionForModelChange({ current: "custom", named: "sector-index" });

    expect(profileDisplayValues(GJR_GARCH, selection.current)).toEqual({
      annualDrift: "8",
      longRunVolatility: "20",
      alpha: "0.04",
      beta: "0.89",
      gamma: "0.08",
      degreesOfFreedom: "8",
    });
  });

  it("keeps a named profile as it is", () => {
    const selection: ProfileSelection = { current: "small-cap", named: "small-cap" };

    expect(selectionForModelChange(selection)).toEqual(selection);
  });
});

import { describe, expect, it } from "vitest";
import { assetFieldsMarkup } from "../components/asset-fields";
import { STRATEGY_SIMULATION_DEFAULTS } from "../strategy-simulation/config";
import {
  ASSET_DEFAULTS,
  type AssetDefaults,
  type AssetFieldName,
  DEFAULT_DAYS,
  MAX_DAYS,
  MAX_PATHS,
  parseAssetParameters,
} from "./params";

type FormValues = Record<AssetFieldName, string>;

// Valores que hoy envía «Nueva acción» con sus valores por defecto y una semilla fija.
const VALID: FormValues = {
  startDate: "2026-12-05",
  initialPrice: "100",
  days: "2520",
  paths: "1",
};

// Diez años bursátiles de 252 sesiones; el literal es deliberado para no derivar el test del código.
const TEN_TRADING_YEARS = 10 * 252;

const FIELDS: readonly AssetFieldName[] = ["startDate", "initialPrice", "days", "paths"];

function parse(overrides: Partial<FormValues> = {}) {
  const values: FormValues = { ...VALID, ...overrides };
  return parseAssetParameters((name) => values[name]);
}

function inputTag(markup: string, name: string): string {
  const tag = new RegExp(`<input\\b[^>]*\\bname="${name}"[^>]*>`).exec(markup);
  expect(tag, `input ${name}`).not.toBeNull();
  return tag?.[0] ?? "";
}

describe("asset defaults", () => {
  it("keeps the defaults of the new stock form", () => {
    expect(ASSET_DEFAULTS).toEqual({
      initialPrice: 100,
      days: 2520,
      paths: 1,
    });
  });

  it("keeps the current limits", () => {
    expect(DEFAULT_DAYS).toBe(2520);
    expect(MAX_DAYS).toBe(5040);
    expect(MAX_PATHS).toBe(100);
  });

  it("covers ten trading years by default", () => {
    expect(DEFAULT_DAYS).toBe(TEN_TRADING_YEARS);
    expect(DEFAULT_DAYS).toBeLessThanOrEqual(MAX_DAYS);
  });
});

describe("parseAssetParameters", () => {
  it("parses valid defaults", () => {
    expect(parse()).toEqual({
      ok: true,
      value: {
        startDate: "2026-12-05",
        days: 2520,
        paths: 1,
        initialPrice: 100,
      },
    });
  });

  it("returns neither drift, volatility nor seed", () => {
    const result = parse();

    expect(result.ok && Object.keys(result.value).sort()).toEqual([
      "days",
      "initialPrice",
      "paths",
      "startDate",
    ]);
  });

  it("accepts limits", () => {
    expect(parse({ days: "5040", paths: "100" })).toEqual({
      ok: true,
      value: {
        startDate: "2026-12-05",
        days: 5040,
        paths: 100,
        initialPrice: 100,
      },
    });
  });

  it("accepts the lower bound of sessions and scenarios", () => {
    const result = parse({ days: "1", paths: "1" });
    expect(result.ok).toBe(true);
  });

  it.each<[AssetFieldName, string, string]>([
    ["startDate", "", "La fecha de inicio no es válida."],
    ["startDate", "2026-13", "La fecha de inicio no es válida."],
    ["initialPrice", "0", "El precio inicial debe ser mayor que cero."],
    ["initialPrice", "", "El precio inicial debe ser mayor que cero."],
    ["days", "0", "Las sesiones deben estar entre 1 y 5040."],
    ["days", "5041", "Las sesiones deben estar entre 1 y 5040."],
    ["days", "2.5", "Las sesiones deben estar entre 1 y 5040."],
    ["paths", "0", "Los escenarios deben estar entre 1 y 100."],
    ["paths", "101", "Los escenarios deben estar entre 1 y 100."],
  ])("rejects invalid field %s = %j", (field, raw, message) => {
    expect(parse({ [field]: raw })).toEqual({ ok: false, field, message });
  });

  it("reports the first invalid field in form order", () => {
    expect(parse({ initialPrice: "0", days: "0" })).toEqual({
      ok: false,
      field: "initialPrice",
      message: "El precio inicial debe ser mayor que cero.",
    });
  });

  it("reports the start date before any numeric field", () => {
    const allInvalid: FormValues = {
      startDate: "",
      initialPrice: "0",
      days: "0",
      paths: "0",
    };
    expect(parse(allInvalid)).toMatchObject({ ok: false, field: "startDate" });
  });
});

describe("assetFieldsMarkup", () => {
  it("prefixes every id and label target", () => {
    const markup = assetFieldsMarkup("create-");
    const ids = [...markup.matchAll(/\bid="([^"]*)"/g)].map((match) => match[1]);
    const targets = [...markup.matchAll(/\bfor="([^"]*)"/g)].map((match) => match[1]);

    expect(ids.length).toBeGreaterThan(0);
    for (const value of [...ids, ...targets]) {
      expect(value).toMatch(/^create-/);
    }
    expect(ids).toEqual(expect.arrayContaining(targets));
  });

  it("does not repeat ids between two prefixes", () => {
    const ids = (prefix: string) =>
      [...assetFieldsMarkup(prefix).matchAll(/\bid="([^"]*)"/g)].map((match) => match[1]);
    const first = ids("create-");
    const second = ids("strategy-");

    expect(first.filter((id) => second.includes(id))).toEqual([]);
  });

  it("uses the asset defaults when none are given", () => {
    const markup = assetFieldsMarkup("create-");

    expect(inputTag(markup, "initialPrice")).toContain('value="100"');
    expect(inputTag(markup, "days")).toContain('value="2520"');
    expect(inputTag(markup, "days")).toContain('min="1"');
    expect(inputTag(markup, "days")).toContain('max="5040"');
    expect(inputTag(markup, "paths")).toContain('value="1"');
  });

  it("uses the defaults it receives", () => {
    const defaults: AssetDefaults = {
      initialPrice: 50,
      days: 504,
      paths: 50,
    };
    const markup = assetFieldsMarkup("strategy-", defaults);

    expect(inputTag(markup, "initialPrice")).toContain('value="50"');
    expect(inputTag(markup, "days")).toContain('value="504"');
    expect(inputTag(markup, "paths")).toContain('value="50"');
  });

  it("has no fixed drift or volatility inputs and leaves a slot for the model fields", () => {
    const markup = assetFieldsMarkup("create-");

    expect(markup).not.toMatch(/\bname="drift"/);
    expect(markup).not.toMatch(/\bname="volatility"/);
    expect(markup).toContain('data-role="model-fields"');
  });

  it("places the model slot between the initial price and the sessions", () => {
    const markup = assetFieldsMarkup("create-");
    const slot = markup.indexOf('data-role="model-fields"');

    expect(markup.indexOf('name="initialPrice"')).toBeLessThan(slot);
    expect(slot).toBeLessThan(markup.indexOf('name="days"'));
  });

  it("keeps the current limits on sessions and scenarios", () => {
    const markup = assetFieldsMarkup("create-");

    expect(inputTag(markup, "days")).toContain('max="5040"');
    expect(inputTag(markup, "paths")).toContain('max="100"');
  });

  it("renders every asset field with its error slot and no ticker", () => {
    const markup = assetFieldsMarkup("create-");

    for (const field of FIELDS) {
      inputTag(markup, field);
      expect(markup).toMatch(
        new RegExp(`<p\\b[^>]*class="field-error"[^>]*data-field-error="${field}"[^>]*hidden`),
      );
    }
    expect(markup).not.toContain('name="ticker"');
  });

  it.each([
    ["new stock", assetFieldsMarkup("create-")],
    ["strategies", assetFieldsMarkup("strategy-", STRATEGY_SIMULATION_DEFAULTS)],
  ])("has no seed field, dice or seed label in the %s form", (_form, markup) => {
    expect(markup).not.toContain('name="seed"');
    expect(markup).not.toContain('data-role="random-seed"');
    expect(markup).not.toContain("Semilla");
  });
});

import { describe, expect, it } from "vitest";
import {
  addYears,
  DEFAULT_IMPORT_YEARS,
  defaultImportPeriod,
  type ImportFieldName,
  importFieldError,
  importingLabel,
  MAX_IMPORT_YEARS,
  parseImportForm,
} from "./params";

type FormValues = Record<ImportFieldName, string>;

// «Hoy» se inyecta siempre: el test nunca depende del reloj del navegador.
const TODAY = "2026-12-07";

const VALID: FormValues = { ticker: "AAPL", from: "2025-12-07", to: TODAY };

const TICKER_MESSAGE =
  "El ticker debe tener entre 1 y 20 caracteres: letras, números, punto, guion, ^ o =.";
const FROM_INVALID = "La fecha «desde» no es válida.";
const TO_INVALID = "La fecha «hasta» no es válida.";
const TO_NOT_AFTER_FROM = "La fecha «hasta» debe ser posterior a «desde».";
const TO_AFTER_TODAY = "La fecha «hasta» no puede ser posterior a hoy.";
const PERIOD_TOO_LONG = "El periodo no puede superar 20 años.";

function parse(overrides: Partial<FormValues> = {}) {
  const values: FormValues = { ...VALID, ...overrides };
  return parseImportForm((name) => values[name], TODAY);
}

describe("addYears", () => {
  it.each([
    ["2026-12-07", -1, "2025-12-07"],
    ["2026-12-07", -20, "2006-12-07"],
    // Igual que LocalDate.minusYears: el 29 de febrero cae al 28 en un año no bisiesto.
    ["2024-02-29", -1, "2023-02-28"],
    ["2026-12-07", -10, "2016-12-07"],
  ] as const)("moves %s by %i years to %s", (date, years, expected) => {
    expect(addYears(date, years)).toBe(expected);
  });
});

describe("defaultImportPeriod", () => {
  it("covers the last ten years up to today", () => {
    expect(defaultImportPeriod(TODAY)).toEqual({ from: "2016-12-07", to: "2026-12-07" });
  });

  it("moves February 29 to February 28 ten years earlier", () => {
    expect(defaultImportPeriod("2024-02-29")).toEqual({ from: "2014-02-28", to: "2024-02-29" });
  });

  it("is accepted by parseImportForm within the 20-year limit", () => {
    const period = defaultImportPeriod(TODAY);
    expect(parse(period)).toEqual({ ok: true, value: { ticker: "AAPL", ...period } });
  });
});

describe("DEFAULT_IMPORT_YEARS", () => {
  it("is ten years and does not exceed the import limit", () => {
    expect(DEFAULT_IMPORT_YEARS).toBe(10);
    expect(DEFAULT_IMPORT_YEARS).toBeLessThanOrEqual(MAX_IMPORT_YEARS);
  });
});

describe("MAX_IMPORT_YEARS", () => {
  it("matches the backend limit", () => {
    expect(MAX_IMPORT_YEARS).toBe(20);
  });
});

describe("parseImportForm", () => {
  it.each([
    [" aapl ", "AAPL"],
    ["san.mc", "SAN.MC"],
    ["^gspc", "^GSPC"],
    ["brk-b", "BRK-B"],
    ["eurusd=x", "EURUSD=X"],
    ["A".repeat(20), "A".repeat(20)],
  ])("normalizes the ticker %j to %j", (raw, ticker) => {
    expect(parse({ ticker: raw })).toEqual({
      ok: true,
      value: { ticker, from: VALID.from, to: VALID.to },
    });
  });

  it.each(["", "AA PL", "AAPL$", "A".repeat(21)])("rejects the ticker %j", (ticker) => {
    expect(parse({ ticker })).toEqual({ ok: false, field: "ticker", message: TICKER_MESSAGE });
  });

  it.each<[ImportFieldName, string, string]>([
    ["from", "", FROM_INVALID],
    ["from", "2026-02-30", FROM_INVALID],
    ["to", "", TO_INVALID],
    ["to", "2026-02-30", TO_INVALID],
  ])("rejects an invalid date in %s = %j", (field, raw, message) => {
    expect(parse({ [field]: raw })).toEqual({ ok: false, field, message });
  });

  it("rejects a period whose end is not after its start", () => {
    expect(parse({ from: TODAY, to: TODAY })).toEqual({
      ok: false,
      field: "to",
      message: TO_NOT_AFTER_FROM,
    });
  });

  it("rejects an end date after today", () => {
    expect(parse({ to: "2026-12-08" })).toEqual({
      ok: false,
      field: "to",
      message: TO_AFTER_TODAY,
    });
  });

  it("accepts today as the end date", () => {
    expect(parse({ to: TODAY }).ok).toBe(true);
  });

  it("rejects a period longer than 20 years", () => {
    expect(parse({ from: "2006-12-06", to: TODAY })).toEqual({
      ok: false,
      field: "from",
      message: PERIOD_TOO_LONG,
    });
  });

  it("accepts a period of exactly 20 years", () => {
    expect(parse({ from: "2006-12-07", to: TODAY })).toEqual({
      ok: true,
      value: { ticker: "AAPL", from: "2006-12-07", to: TODAY },
    });
  });

  it.each<[string, Partial<FormValues>, ImportFieldName, string]>([
    ["ticker before from", { ticker: "", from: "" }, "ticker", TICKER_MESSAGE],
    ["from before to", { from: "", to: "" }, "from", FROM_INVALID],
    ["to validity before order", { from: "2026-12-09", to: "2026-02-30" }, "to", TO_INVALID],
    ["order before today", { from: "2026-12-09", to: "2026-12-08" }, "to", TO_NOT_AFTER_FROM],
    ["today before 20 years", { from: "2006-12-01", to: "2026-12-08" }, "to", TO_AFTER_TODAY],
  ])("checks %s", (_name, overrides, field, message) => {
    expect(parse(overrides)).toEqual({ ok: false, field, message });
  });
});

describe("importFieldError", () => {
  it.each<ImportFieldName>(["ticker", "from", "to"])(
    "attaches a 400 with parameter %s to its field",
    (parameter) => {
      const message = "No existe el ticker «ZZZZ» en Twelve Data";
      expect(importFieldError({ status: 400, message, parameter })).toEqual({
        field: parameter,
        message,
      });
    },
  );

  it("ignores a parameter that is not an import field", () => {
    expect(importFieldError({ status: 400, message: "x", parameter: "seed" })).toBeNull();
  });

  it("returns null for an error without parameter, such as a 502", () => {
    const message = "No se pudo conectar con Twelve Data. Inténtalo de nuevo.";
    expect(importFieldError({ status: 502, message })).toBeNull();
  });
});

describe("importingLabel", () => {
  it("names the ticker being imported with a single ellipsis character", () => {
    expect(importingLabel("AAPL")).toBe("Importando AAPL…");
  });
});

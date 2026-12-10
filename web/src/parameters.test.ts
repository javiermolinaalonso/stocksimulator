import { describe, expect, it } from "vitest";
import type { StrategyParameter } from "./api/client";
import {
  defaultDisplayValue,
  fieldErrorsFromProblem,
  formatParameterValue,
  parameterFieldHtml,
  toContractValue,
  toDisplayValue,
  validateParameter,
} from "./parameters";

const drift: StrategyParameter = {
  name: "annualDrift",
  label: "Deriva anual",
  type: "PERCENT",
  defaultValue: "0.08",
  min: -1,
  max: 1,
  options: [],
};
const vol: StrategyParameter = {
  name: "annualVolatility",
  label: "Volatilidad anual",
  type: "PERCENT",
  defaultValue: "0.25",
  min: 0,
  max: 2,
  options: [],
};
const shortWindow: StrategyParameter = {
  name: "shortWindow",
  label: "Ventana corta",
  type: "INTEGER",
  defaultValue: "7",
  min: 2,
  max: 250,
  options: [],
};
const maType: StrategyParameter = {
  name: "maType",
  label: "Tipo de media",
  type: "CHOICE",
  defaultValue: "SMA",
  min: null,
  max: null,
  options: ["SMA", "EMA"],
};
const withDefault = (defaultValue: string): StrategyParameter => ({ ...drift, defaultValue });
const alpha: StrategyParameter = {
  name: "alpha",
  label: "α (reacción)",
  type: "DECIMAL",
  defaultValue: "0.05",
  min: 0,
  max: 1,
  options: [],
};
const nu: StrategyParameter = {
  name: "degreesOfFreedom",
  label: "ν (grados de libertad)",
  type: "DECIMAL",
  defaultValue: "7.0",
  min: 2,
  max: 100,
  options: [],
};

describe("defaultDisplayValue", () => {
  it.each([
    [drift, "8"],
    [vol, "25"],
    [shortWindow, "7"],
    [maType, "SMA"],
  ])("shows the default of %j in screen units", (parameter, expected) => {
    expect(defaultDisplayValue(parameter)).toBe(expected);
  });

  // 0.07 * 100, 0.29 * 100 y 0.57 * 100 dan 7.000000000000001, 28.999999999999996 y 56.99999999999999.
  it.each([
    ["0.07", "7"],
    ["0.29", "29"],
    ["0.57", "57"],
    ["-0.05", "-5"],
    ["0.083", "8.3"],
    ["0", "0"],
  ])("shows a PERCENT default of %s as %s without floating point noise", (fraction, expected) => {
    expect(defaultDisplayValue(withDefault(fraction))).toBe(expected);
  });
});

describe("toDisplayValue", () => {
  it.each([
    [drift, "0.07", "7"],
    [vol, "0.4", "40"],
    [nu, "10.0", "10"],
    [alpha, "0.9", "0.9"],
    [shortWindow, "10", "10"],
    [maType, "EMA", "EMA"],
  ])("shows the contract value of %j as screen units", (parameter, contractValue, expected) => {
    expect(toDisplayValue(parameter, contractValue)).toBe(expected);
  });
});

describe("validateParameter for PERCENT", () => {
  it.each(["8", "8.3", "-100", "100", "0", " 8 "])("accepts %j (limits included)", (raw) => {
    expect(validateParameter(drift, raw)).toBeNull();
  });

  it.each([
    [drift, "100.1", "Debe estar entre -100 % y 100 %"],
    [drift, "-100.1", "Debe estar entre -100 % y 100 %"],
    [vol, "-0.1", "Debe estar entre 0 % y 200 %"],
    [vol, "200.01", "Debe estar entre 0 % y 200 %"],
  ])("rejects %j out of range with its range message", (parameter, raw, message) => {
    expect(validateParameter(parameter, raw)).toBe(message);
  });

  it.each(["200", "0", "0.0"])("accepts %j for the volatility limits", (raw) => {
    expect(validateParameter(vol, raw)).toBeNull();
  });

  it.each(["", "   ", "abc", "8%", "1e", "NaN", "Infinity"])(
    "rejects %j as not a number",
    (raw) => {
      expect(validateParameter(drift, raw)).toBe("Introduce un número");
    },
  );

  it("reports only the missing bound when the range is open", () => {
    const openMax = { ...drift, max: null };
    const openMin = { ...drift, min: null };
    expect(validateParameter(openMax, "-100.5")).toBe("Debe ser como mínimo -100 %");
    expect(validateParameter(openMin, "100.5")).toBe("Debe ser como máximo 100 %");
    expect(validateParameter(openMax, "5000")).toBeNull();
  });
});

describe("validateParameter for INTEGER and CHOICE", () => {
  it.each(["2", "7", "250", " 7 "])("accepts the integer %j", (raw) => {
    expect(validateParameter(shortWindow, raw)).toBeNull();
  });

  it.each(["", "7.5", "abc", "1e2"])("rejects %j as not an integer", (raw) => {
    expect(validateParameter(shortWindow, raw)).toBe("Introduce un número entero");
  });

  it.each(["1", "251"])("rejects %j out of range", (raw) => {
    expect(validateParameter(shortWindow, raw)).toBe("Debe estar entre 2 y 250");
  });

  it("reports only the missing bound for an integer", () => {
    expect(validateParameter({ ...shortWindow, max: null }, "1")).toBe("Debe ser como mínimo 2");
    expect(validateParameter({ ...shortWindow, min: null }, "251")).toBe(
      "Debe ser como máximo 250",
    );
  });

  it.each(["SMA", "EMA"])("accepts the option %s", (raw) => {
    expect(validateParameter(maType, raw)).toBeNull();
  });

  it.each(["", "WMA", "sma"])("rejects the option %j", (raw) => {
    expect(validateParameter(maType, raw)).toBe("Elige una opción de la lista");
  });
});

describe("toContractValue", () => {
  it.each([
    ["8", "0.08"],
    [" 25 ", "0.25"],
    ["7", "0.07"],
    ["25", "0.25"],
    ["100", "1"],
    ["-100", "-1"],
    ["0", "0"],
    ["-5", "-0.05"],
  ])("converts the PERCENT %j to the fraction %j", (raw, expected) => {
    expect(toContractValue(drift, raw)).toBe(expected);
  });

  it("matches the division the asset form did before (same seed, same candles)", () => {
    expect(toContractValue(drift, "8.3")).toBe(String(8.3 / 100));
  });

  it.each(["0.1", "1.1", "8.3", "12.34", "33.3", "57", "99.99", "200", "0.01"])(
    "loses no precision: %s round-trips to the same double the backend parses",
    (raw) => {
      expect(Number(toContractValue(vol, raw))).toBe(Number(raw) / 100);
    },
  );

  it("never emits exponent notation for the volatility range", () => {
    expect(toContractValue(vol, "0.01")).toBe("0.0001");
    expect(toContractValue(vol, "200")).toBe("2");
  });

  it.each([
    [shortWindow, " 7 ", "7"],
    [shortWindow, "21", "21"],
    [maType, "EMA", "EMA"],
  ])("sends %j value %j unchanged (trimmed)", (parameter, raw, expected) => {
    expect(toContractValue(parameter, raw)).toBe(expected);
  });
});

describe("formatParameterValue", () => {
  it.each([
    [drift, "0.08", "8.00 %"],
    [drift, "-0.05", "-5.00 %"],
    [vol, "0.25", "25.00 %"],
    [shortWindow, "7", "7"],
    [maType, "EMA", "EMA"],
  ])("formats %j value %j as %j", (parameter, value, expected) => {
    expect(formatParameterValue(parameter, value)).toBe(expected);
  });
});

describe("fieldErrorsFromProblem", () => {
  const parameters = [drift, vol];

  it("maps a 400 with a known parameter to that field", () => {
    expect(
      fieldErrorsFromProblem(parameters, {
        status: 400,
        message: "Debe estar entre 0 % y 200 %",
        parameter: "annualVolatility",
      }),
    ).toEqual({ annualVolatility: "Debe estar entre 0 % y 200 %" });
  });

  it.each([
    [{ status: 500, message: "boom", parameter: "annualDrift" }],
    [{ status: 404, message: "no", parameter: "annualDrift" }],
    [{ status: 400, message: "sin campo" }],
    [{ status: 400, message: "ajeno", parameter: "other" }],
  ])("returns no field errors for %j", (problem) => {
    expect(fieldErrorsFromProblem(parameters, problem)).toEqual({});
  });
});

describe("parameterFieldHtml", () => {
  const html = (parameter: StrategyParameter, value: string): string =>
    parameterFieldHtml(parameter, value, "p-");

  it("renders a PERCENT input in percentage units", () => {
    const markup = html(drift, "8");
    expect(markup).toContain('type="number"');
    expect(markup).toContain('step="0.1"');
    expect(markup).toContain('inputmode="decimal"');
    expect(markup).toContain('min="-100"');
    expect(markup).toContain('max="100"');
    expect(markup).toContain('value="8"');
    expect(markup).toContain('name="annualDrift"');
    expect(markup).toContain('id="p-field-annualDrift"');
  });

  it("adds the (%) suffix to the PERCENT label only", () => {
    expect(html(drift, "8")).toContain("Deriva anual (%)</label>");
    expect(html(shortWindow, "7")).toContain("Ventana corta</label>");
    expect(html(maType, "SMA")).toContain("Tipo de media</label>");
  });

  it("shows the volatility range as 0 to 200", () => {
    const markup = html(vol, "25");
    expect(markup).toContain('min="0"');
    expect(markup).toContain('max="200"');
  });

  it("shows range bounds without floating point noise", () => {
    const markup = html({ ...drift, min: 0.29, max: 0.57 }, "30");
    expect(markup).toContain('min="29"');
    expect(markup).toContain('max="57"');
  });

  it("omits min and max attributes for an open PERCENT range", () => {
    const markup = html({ ...drift, min: null, max: null }, "8");
    expect(markup).not.toContain("min=");
    expect(markup).not.toContain("max=");
  });

  it("renders an INTEGER input with step 1 and its own range", () => {
    const markup = html(shortWindow, "7");
    expect(markup).toContain('step="1"');
    expect(markup).toContain('inputmode="numeric"');
    expect(markup).toContain('min="2"');
    expect(markup).toContain('max="250"');
    expect(markup).toContain('value="7"');
  });

  it("renders a CHOICE select with the current value selected", () => {
    const markup = html(maType, "EMA");
    expect(markup).toContain("<select");
    expect(markup).toContain('name="maType"');
    expect(markup).toContain('<option value="EMA" selected>EMA</option>');
    expect(markup).toContain('<option value="SMA">SMA</option>');
  });

  it("links an empty error slot to the control", () => {
    const markup = html(drift, "8");
    expect(markup).toContain('aria-describedby="p-error-annualDrift"');
    expect(markup).toContain('id="p-error-annualDrift"');
    expect(markup).toContain('data-field-error="annualDrift"');
    expect(markup).toContain("hidden");
  });

  it("escapes label and value", () => {
    const markup = html({ ...shortWindow, label: "<b>x</b>" }, '"><script>');
    expect(markup).not.toContain("<b>");
    expect(markup).not.toContain("<script>");
    expect(markup).toContain("&lt;b&gt;x&lt;/b&gt;");
  });
});

describe("DECIMAL parameters", () => {
  const html = (parameter: StrategyParameter, value: string): string =>
    parameterFieldHtml(parameter, value, "p-");

  it.each([
    [alpha, "0.05"],
    [nu, "7"],
  ])("shows the default of %j unscaled and without trailing zeros", (parameter, expected) => {
    expect(defaultDisplayValue(parameter)).toBe(expected);
  });

  it.each(["0.05", "0", "1", " 0.5 ", ".5"])("accepts %j for alpha (limits included)", (raw) => {
    expect(validateParameter(alpha, raw)).toBeNull();
  });

  it.each(["1.5", "-0.1", "1.01"])("rejects %j out of range without a percent unit", (raw) => {
    expect(validateParameter(alpha, raw)).toBe("Debe estar entre 0 y 1");
  });

  it.each(["abc", "", "   ", "5%", "NaN"])("rejects %j as not a number", (raw) => {
    expect(validateParameter(alpha, raw)).toBe("Introduce un número");
  });

  it.each([
    ["2.5", null],
    ["2", null],
    ["100", null],
    ["1.5", "Debe estar entre 2 y 100"],
    ["100.5", "Debe estar entre 2 y 100"],
  ])("validates nu %j as %j", (raw, expected) => {
    expect(validateParameter(nu, raw)).toBe(expected);
  });

  it("reports only the missing bound when the range is open", () => {
    expect(validateParameter({ ...nu, max: null }, "1.5")).toBe("Debe ser como mínimo 2");
    expect(validateParameter({ ...nu, min: null }, "100.5")).toBe("Debe ser como máximo 100");
  });

  it.each([
    [alpha, " 0.05 ", "0.05"],
    [nu, "7", "7"],
    [alpha, "0.88", "0.88"],
    [alpha, "0.07", "0.07"],
  ])("sends %j value %j unscaled and trimmed as %j", (parameter, raw, expected) => {
    expect(toContractValue(parameter, raw)).toBe(expected);
  });

  it.each([
    [nu, "7.0", "7"],
    [alpha, "0.88", "0.88"],
    [alpha, "0.05", "0.05"],
  ])("formats %j value %j as %j", (parameter, value, expected) => {
    expect(formatParameterValue(parameter, value)).toBe(expected);
  });

  it("renders the input unscaled, with step 0.01 and no (%) suffix", () => {
    const markup = html(alpha, "0.05");
    expect(markup).toContain('type="number"');
    expect(markup).toContain('step="0.01"');
    expect(markup).toContain('inputmode="decimal"');
    expect(markup).toContain('min="0"');
    expect(markup).toContain('max="1"');
    expect(markup).toContain('value="0.05"');
    expect(markup).toContain("α (reacción)</label>");
    expect(markup).not.toContain("(%)");
  });

  it("renders the nu range as 2 to 100", () => {
    const markup = html(nu, "7");
    expect(markup).toContain('min="2"');
    expect(markup).toContain('max="100"');
  });

  it("maps a 400 for a DECIMAL parameter to its field", () => {
    expect(
      fieldErrorsFromProblem([drift, alpha, nu], {
        status: 400,
        message: "Debe ser mayor que 2",
        parameter: "degreesOfFreedom",
      }),
    ).toEqual({ degreesOfFreedom: "Debe ser mayor que 2" });
  });
});

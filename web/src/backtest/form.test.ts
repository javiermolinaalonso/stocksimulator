import { describe, expect, it } from "vitest";
import type { StrategyDescriptor } from "../api/client";
import {
  type BacktestFormValues,
  defaultFormValues,
  fieldErrorsFromProblem,
  toBacktestRequest,
  validateForm,
} from "./form";
import { BUY_THE_DIP, MA_CROSSOVER } from "./strategies.fixture";

// Estrategia ficticia: el formulario debe funcionar con cualquier descriptor del catálogo (CA-17).
const otherStrategy: StrategyDescriptor = {
  id: "other",
  name: "Otra",
  parameters: [
    {
      name: "period",
      label: "Periodo",
      type: "INTEGER",
      defaultValue: "14",
      min: 5,
      max: 50,
      options: [],
    },
    {
      name: "offset",
      label: "Desfase",
      type: "INTEGER",
      defaultValue: "0",
      min: null,
      max: null,
      options: [],
    },
  ],
};

function withParameter(name: string, value: string): BacktestFormValues {
  const values = defaultFormValues(MA_CROSSOVER);
  return { ...values, parameters: { ...values.parameters, [name]: value } };
}

function withCommon(changes: Partial<Omit<BacktestFormValues, "parameters">>): BacktestFormValues {
  return { ...defaultFormValues(MA_CROSSOVER), ...changes };
}

describe("defaultFormValues", () => {
  it("fills every parameter with its default plus capital 10000, contribution 500 and commission 0", () => {
    expect(defaultFormValues(MA_CROSSOVER)).toEqual({
      parameters: { maType: "SMA", shortWindow: "7", longWindow: "21" },
      initialCapital: 10000,
      monthlyContribution: 500,
      commissionPercent: 0,
    });
  });

  it("is generated from any strategy descriptor", () => {
    expect(defaultFormValues(otherStrategy)).toEqual({
      parameters: { period: "14", offset: "0" },
      initialCapital: 10000,
      monthlyContribution: 500,
      commissionPercent: 0,
    });
  });
});

describe("validateForm", () => {
  it("returns no errors for the default values", () => {
    expect(validateForm(MA_CROSSOVER, defaultFormValues(MA_CROSSOVER))).toEqual({});
  });

  it.each(["7.5", "", "abc"])("rejects non-integer value %j", (value) => {
    expect(validateForm(MA_CROSSOVER, withParameter("shortWindow", value))).toEqual({
      shortWindow: "Introduce un número entero",
    });
  });

  it.each([
    ["shortWindow", "1", "Debe estar entre 2 y 200"],
    ["shortWindow", "201", "Debe estar entre 2 y 200"],
    ["longWindow", "2", "Debe estar entre 3 y 400"],
    ["longWindow", "401", "Debe estar entre 3 y 400"],
  ])("rejects %s %j outside the descriptor range", (name, value, message) => {
    expect(validateForm(MA_CROSSOVER, withParameter(name, value))).toEqual({ [name]: message });
  });

  it.each([
    ["shortWindow", "2"],
    ["shortWindow", "200"],
    ["longWindow", "3"],
    ["longWindow", "400"],
  ])("accepts %s %j at the range bounds", (name, value) => {
    expect(validateForm(MA_CROSSOVER, withParameter(name, value))).toEqual({});
  });

  it("uses the range of the given descriptor", () => {
    const values = defaultFormValues(otherStrategy);
    expect(
      validateForm(otherStrategy, { ...values, parameters: { ...values.parameters, period: "4" } }),
    ).toEqual({ period: "Debe estar entre 5 y 50" });
  });

  it("accepts any integer when the descriptor has no range", () => {
    const values = defaultFormValues(otherStrategy);
    expect(
      validateForm(otherStrategy, {
        ...values,
        parameters: { ...values.parameters, offset: "-1000" },
      }),
    ).toEqual({});
  });

  it("rejects an option that is not listed", () => {
    expect(validateForm(MA_CROSSOVER, withParameter("maType", "WMA"))).toEqual({
      maType: "Elige una opción de la lista",
    });
  });

  it("accepts every listed option", () => {
    expect(validateForm(MA_CROSSOVER, withParameter("maType", "EMA"))).toEqual({});
  });

  // Las reglas cruzadas (corta < larga, larga < nº de velas) son de cada estrategia: las valida la
  // API y llegan como 400 con `parameter` (ver fieldErrorsFromProblem). El formulario es genérico.
  it("leaves strategy-specific cross rules to the server", () => {
    const values = defaultFormValues(MA_CROSSOVER);
    expect(
      validateForm(MA_CROSSOVER, {
        ...values,
        parameters: { ...values.parameters, shortWindow: "30", longWindow: "21" },
      }),
    ).toEqual({});
  });

  it.each([-1, Number.NaN])("rejects initial capital %s", (initialCapital) => {
    expect(validateForm(MA_CROSSOVER, withCommon({ initialCapital }))).toEqual({
      initialCapital: "El capital inicial debe ser 0 o mayor",
    });
  });

  it.each([-1, Number.NaN])("rejects monthly contribution %s", (monthlyContribution) => {
    expect(validateForm(MA_CROSSOVER, withCommon({ monthlyContribution }))).toEqual({
      monthlyContribution: "La aportación mensual debe ser 0 o mayor",
    });
  });

  it("rejects initial capital and monthly contribution both 0", () => {
    expect(
      validateForm(MA_CROSSOVER, withCommon({ initialCapital: 0, monthlyContribution: 0 })),
    ).toEqual({
      initialCapital: "El capital inicial y la aportación mensual no pueden ser ambos 0",
    });
  });

  it.each([
    [0, 100],
    [1000, 0],
  ])("accepts capital %s with contribution %s", (initialCapital, monthlyContribution) => {
    expect(validateForm(MA_CROSSOVER, withCommon({ initialCapital, monthlyContribution }))).toEqual(
      {},
    );
  });

  it.each([-0.1, 5.1, Number.NaN])("rejects commission %s", (commissionPercent) => {
    expect(validateForm(MA_CROSSOVER, withCommon({ commissionPercent }))).toEqual({
      commissionPercent: "La comisión debe estar entre 0 y 5 %",
    });
  });

  it.each([0, 5])("accepts commission %s at the bounds", (commissionPercent) => {
    expect(validateForm(MA_CROSSOVER, withCommon({ commissionPercent }))).toEqual({});
  });

  it("reports every invalid field at once", () => {
    const values = defaultFormValues(MA_CROSSOVER);
    expect(
      validateForm(MA_CROSSOVER, {
        parameters: { ...values.parameters, maType: "WMA", longWindow: "x" },
        initialCapital: 0,
        monthlyContribution: 0,
        commissionPercent: 6,
      }),
    ).toEqual({
      maType: "Elige una opción de la lista",
      longWindow: "Introduce un número entero",
      initialCapital: "El capital inicial y la aportación mensual no pueden ser ambos 0",
      commissionPercent: "La comisión debe estar entre 0 y 5 %",
    });
  });
});

describe("toBacktestRequest", () => {
  it("builds the request body of the backtest contract", () => {
    const values: BacktestFormValues = {
      parameters: { maType: "EMA", shortWindow: "10", longWindow: "50" },
      initialCapital: 2500.5,
      monthlyContribution: 150.25,
      commissionPercent: 0.1,
    };

    expect(toBacktestRequest(MA_CROSSOVER, values)).toEqual({
      strategyId: "ma-crossover",
      parameters: { maType: "EMA", shortWindow: "10", longWindow: "50" },
      initialCapital: 2500.5,
      monthlyContribution: 150.25,
      commissionPercent: 0.1,
    });
  });

  it("keeps the rest of the request unchanged with a zero contribution", () => {
    const values = { ...defaultFormValues(MA_CROSSOVER), monthlyContribution: 0 };
    expect(toBacktestRequest(MA_CROSSOVER, values)).toEqual({
      strategyId: "ma-crossover",
      parameters: { maType: "SMA", shortWindow: "7", longWindow: "21" },
      initialCapital: 10000,
      monthlyContribution: 0,
      commissionPercent: 0,
    });
  });
});

describe("buy-the-dip percent parameters", () => {
  const RANGE_MESSAGE = "Debe estar entre 1 % y 90 %";

  function withDrawdown(drawdown: string): BacktestFormValues {
    const values = defaultFormValues(BUY_THE_DIP);
    return { ...values, parameters: { ...values.parameters, drawdown } };
  }

  it("shows the buy-the-dip drawdown default in percent units", () => {
    expect(defaultFormValues(BUY_THE_DIP).parameters).toEqual({
      drawdown: "10",
      peakWindow: "252",
    });
  });

  it("sends the default drawdown as the fraction 0.1", () => {
    expect(toBacktestRequest(BUY_THE_DIP, defaultFormValues(BUY_THE_DIP))).toEqual({
      strategyId: "buy-the-dip",
      parameters: { drawdown: "0.1", peakWindow: "252" },
      initialCapital: 10000,
      monthlyContribution: 500,
      commissionPercent: 0,
    });
  });

  it.each([
    ["1", "0.01"],
    ["10", "0.1"],
    ["12.5", "0.125"],
    ["90", "0.9"],
  ])("sends the drawdown %s as the fraction %s", (shown, fraction) => {
    const request = toBacktestRequest(BUY_THE_DIP, withDrawdown(shown));

    expect(request.parameters.drawdown).toBe(fraction);
  });

  it("does not change the displayed values when building the request", () => {
    const values = defaultFormValues(BUY_THE_DIP);
    const request = toBacktestRequest(BUY_THE_DIP, values);

    expect(values.parameters.drawdown).toBe("10");
    values.parameters.drawdown = "50";
    expect(request.parameters.drawdown).toBe("0.1");
  });

  it.each(["0.5", "91"])("rejects the drawdown %s with the percent range message", (value) => {
    expect(validateForm(BUY_THE_DIP, withDrawdown(value))).toEqual({ drawdown: RANGE_MESSAGE });
  });

  it.each(["1", "90", "12.5"])("accepts the drawdown %s at the percent bounds", (value) => {
    expect(validateForm(BUY_THE_DIP, withDrawdown(value))).toEqual({});
  });

  it("shows the server range error next to the drawdown field", () => {
    expect(
      fieldErrorsFromProblem(BUY_THE_DIP, {
        status: 400,
        message: RANGE_MESSAGE,
        parameter: "drawdown",
      }),
    ).toEqual({ drawdown: RANGE_MESSAGE });
  });
});

describe("fieldErrorsFromProblem", () => {
  it.each([
    ["shortWindow", "La ventana corta debe ser menor que la larga"],
    ["longWindow", "No hay suficientes sesiones para esta ventana"],
  ])("shows the server detail next to %s", (parameter, message) => {
    expect(fieldErrorsFromProblem(MA_CROSSOVER, { status: 400, message, parameter })).toEqual({
      [parameter]: message,
    });
  });

  it("returns no field error when the problem names no parameter", () => {
    expect(
      fieldErrorsFromProblem(MA_CROSSOVER, {
        status: 400,
        message: "No existe la estrategia «x»",
      }),
    ).toEqual({});
  });

  it("returns no field error for a parameter the form does not show", () => {
    expect(
      fieldErrorsFromProblem(MA_CROSSOVER, {
        status: 400,
        message: "Parámetro desconocido",
        parameter: "unknown",
      }),
    ).toEqual({});
  });

  it("returns no field error for responses other than 400", () => {
    expect(
      fieldErrorsFromProblem(MA_CROSSOVER, {
        status: 404,
        message: "Escenario no encontrado",
        parameter: "shortWindow",
      }),
    ).toEqual({});
  });
});

import { describe, expect, it } from "vitest";
import type { StrategyDescriptor } from "../api/client";
import {
  type BacktestFormValues,
  defaultFormValues,
  fieldErrorsFromProblem,
  toBacktestRequest,
  validateForm,
} from "./form";

// Descriptor idéntico al valor actual de GET /api/v1/strategies (contrato de #1).
const maCrossover: StrategyDescriptor = {
  id: "ma-crossover",
  name: "Cruce de medias",
  parameters: [
    {
      name: "maType",
      label: "Tipo de media",
      type: "CHOICE",
      defaultValue: "SMA",
      min: null,
      max: null,
      options: ["SMA", "EMA"],
    },
    {
      name: "shortWindow",
      label: "Ventana corta",
      type: "INTEGER",
      defaultValue: "7",
      min: 2,
      max: 200,
      options: [],
    },
    {
      name: "longWindow",
      label: "Ventana larga",
      type: "INTEGER",
      defaultValue: "21",
      min: 3,
      max: 400,
      options: [],
    },
  ],
};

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
  const values = defaultFormValues(maCrossover);
  return { ...values, parameters: { ...values.parameters, [name]: value } };
}

function withCommon(changes: Partial<Omit<BacktestFormValues, "parameters">>): BacktestFormValues {
  return { ...defaultFormValues(maCrossover), ...changes };
}

describe("defaultFormValues", () => {
  it("fills every parameter with its default plus capital 10000, contribution 500 and commission 0", () => {
    expect(defaultFormValues(maCrossover)).toEqual({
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
    expect(validateForm(maCrossover, defaultFormValues(maCrossover))).toEqual({});
  });

  it.each(["7.5", "", "abc"])("rejects non-integer value %j", (value) => {
    expect(validateForm(maCrossover, withParameter("shortWindow", value))).toEqual({
      shortWindow: "Introduce un número entero",
    });
  });

  it.each([
    ["shortWindow", "1", "Debe estar entre 2 y 200"],
    ["shortWindow", "201", "Debe estar entre 2 y 200"],
    ["longWindow", "2", "Debe estar entre 3 y 400"],
    ["longWindow", "401", "Debe estar entre 3 y 400"],
  ])("rejects %s %j outside the descriptor range", (name, value, message) => {
    expect(validateForm(maCrossover, withParameter(name, value))).toEqual({ [name]: message });
  });

  it.each([
    ["shortWindow", "2"],
    ["shortWindow", "200"],
    ["longWindow", "3"],
    ["longWindow", "400"],
  ])("accepts %s %j at the range bounds", (name, value) => {
    expect(validateForm(maCrossover, withParameter(name, value))).toEqual({});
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
    expect(validateForm(maCrossover, withParameter("maType", "WMA"))).toEqual({
      maType: "Elige una opción de la lista",
    });
  });

  it("accepts every listed option", () => {
    expect(validateForm(maCrossover, withParameter("maType", "EMA"))).toEqual({});
  });

  // Las reglas cruzadas (corta < larga, larga < nº de velas) son de cada estrategia: las valida la
  // API y llegan como 400 con `parameter` (ver fieldErrorsFromProblem). El formulario es genérico.
  it("leaves strategy-specific cross rules to the server", () => {
    const values = defaultFormValues(maCrossover);
    expect(
      validateForm(maCrossover, {
        ...values,
        parameters: { ...values.parameters, shortWindow: "30", longWindow: "21" },
      }),
    ).toEqual({});
  });

  it.each([-1, Number.NaN])("rejects initial capital %s", (initialCapital) => {
    expect(validateForm(maCrossover, withCommon({ initialCapital }))).toEqual({
      initialCapital: "El capital inicial debe ser 0 o mayor",
    });
  });

  it.each([-1, Number.NaN])("rejects monthly contribution %s", (monthlyContribution) => {
    expect(validateForm(maCrossover, withCommon({ monthlyContribution }))).toEqual({
      monthlyContribution: "La aportación mensual debe ser 0 o mayor",
    });
  });

  it("rejects initial capital and monthly contribution both 0", () => {
    expect(
      validateForm(maCrossover, withCommon({ initialCapital: 0, monthlyContribution: 0 })),
    ).toEqual({
      initialCapital: "El capital inicial y la aportación mensual no pueden ser ambos 0",
    });
  });

  it.each([
    [0, 100],
    [1000, 0],
  ])("accepts capital %s with contribution %s", (initialCapital, monthlyContribution) => {
    expect(validateForm(maCrossover, withCommon({ initialCapital, monthlyContribution }))).toEqual(
      {},
    );
  });

  it.each([-0.1, 5.1, Number.NaN])("rejects commission %s", (commissionPercent) => {
    expect(validateForm(maCrossover, withCommon({ commissionPercent }))).toEqual({
      commissionPercent: "La comisión debe estar entre 0 y 5 %",
    });
  });

  it.each([0, 5])("accepts commission %s at the bounds", (commissionPercent) => {
    expect(validateForm(maCrossover, withCommon({ commissionPercent }))).toEqual({});
  });

  it("reports every invalid field at once", () => {
    const values = defaultFormValues(maCrossover);
    expect(
      validateForm(maCrossover, {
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

    expect(toBacktestRequest("ma-crossover", values)).toEqual({
      strategyId: "ma-crossover",
      parameters: { maType: "EMA", shortWindow: "10", longWindow: "50" },
      initialCapital: 2500.5,
      monthlyContribution: 150.25,
      commissionPercent: 0.1,
    });
  });

  it("keeps the rest of the request unchanged with a zero contribution", () => {
    const values = { ...defaultFormValues(maCrossover), monthlyContribution: 0 };
    expect(toBacktestRequest("ma-crossover", values)).toEqual({
      strategyId: "ma-crossover",
      parameters: { maType: "SMA", shortWindow: "7", longWindow: "21" },
      initialCapital: 10000,
      monthlyContribution: 0,
      commissionPercent: 0,
    });
  });
});

describe("fieldErrorsFromProblem", () => {
  it.each([
    ["shortWindow", "La ventana corta debe ser menor que la larga"],
    ["longWindow", "No hay suficientes sesiones para esta ventana"],
  ])("shows the server detail next to %s", (parameter, message) => {
    expect(fieldErrorsFromProblem(maCrossover, { status: 400, message, parameter })).toEqual({
      [parameter]: message,
    });
  });

  it("returns no field error when the problem names no parameter", () => {
    expect(
      fieldErrorsFromProblem(maCrossover, {
        status: 400,
        message: "No existe la estrategia «x»",
      }),
    ).toEqual({});
  });

  it("returns no field error for a parameter the form does not show", () => {
    expect(
      fieldErrorsFromProblem(maCrossover, {
        status: 400,
        message: "Parámetro desconocido",
        parameter: "unknown",
      }),
    ).toEqual({});
  });

  it("returns no field error for responses other than 400", () => {
    expect(
      fieldErrorsFromProblem(maCrossover, {
        status: 404,
        message: "Escenario no encontrado",
        parameter: "shortWindow",
      }),
    ).toEqual({});
  });
});

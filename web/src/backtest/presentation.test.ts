import { describe, expect, it } from "vitest";
import { ApiError, type BacktestResponse } from "../api/client";
import { formatPercent, formatPrice } from "../format";
import {
  NO_TRADES_MESSAGE,
  backtestErrorMessage,
  hasTrades,
  metricRows,
  tradeRows,
} from "./presentation";

type Trade = BacktestResponse["trades"][number];

const winningTrade: Trade = {
  entryDate: "2024-01-15",
  entryPrice: 100,
  exitDate: "2024-02-20",
  exitPrice: 125.25,
  shares: 100,
  profit: 2525,
  returnPercent: 25.25,
  closedAtEnd: false,
};

const losingTradeClosedAtEnd: Trade = {
  entryDate: "2024-03-01",
  entryPrice: 130,
  exitDate: "2024-03-29",
  exitPrice: 128.5,
  shares: 97.134615,
  profit: -145.7,
  returnPercent: -1.15,
  closedAtEnd: true,
};

function backtest(overrides: Partial<BacktestResponse> = {}): BacktestResponse {
  return {
    simulationId: "00000000-0000-0000-0000-000000000001",
    pathIndex: 0,
    strategyId: "ma-crossover",
    metrics: {
      initialCapital: 10000,
      finalCapital: 12525,
      totalReturnPercent: 25.25,
      buyAndHoldReturnPercent: 60.25,
      excessReturnPoints: -35,
      tradeCount: 3,
      winningTrades: 2,
      winRatePercent: 66.67,
      maxDrawdownPercent: 12.3,
      contributedCapital: 10000,
      profit: 2525,
      uninvestedCash: 0,
      dcaFinalCapital: 16025,
      dcaReturnPercent: 60.25,
      dcaDifference: -3500,
    },
    trades: [winningTrade, losingTradeClosedAtEnd],
    indicators: [],
    ...overrides,
  };
}

// Respuesta de una serie sin cruces (CA-11): 0 operaciones, rentabilidad 0 % y % ganadoras null.
const withoutTrades = backtest({
  metrics: {
    initialCapital: 10000,
    finalCapital: 10000,
    totalReturnPercent: 0,
    buyAndHoldReturnPercent: 4.5,
    excessReturnPoints: -4.5,
    tradeCount: 0,
    winningTrades: 0,
    winRatePercent: null,
    maxDrawdownPercent: 0,
    contributedCapital: 10000,
    profit: 0,
    uninvestedCash: 0,
    dcaFinalCapital: 10450,
    dcaReturnPercent: 4.5,
    dcaDifference: -450,
  },
  trades: [],
});

function valueOf(rows: { label: string; value: string }[], label: string): string | undefined {
  return rows.find((row) => row.label === label)?.value;
}

describe("metricRows", () => {
  it("lists the contribution, DCA and CA-12 metrics in display order", () => {
    expect(metricRows(backtest()).map((row) => row.label)).toEqual([
      "Aportado",
      "Capital final",
      "Ganancia",
      "Rentabilidad total",
      "Valor final DCA",
      "Rentabilidad DCA",
      "Diferencia vs DCA",
      "Efectivo sin invertir",
      "Buy & hold",
      "Diferencia (p. p.)",
      "Nº de operaciones",
      "% ganadoras",
      "Máximo drawdown",
    ]);
  });

  it("formats every metric in Spanish", () => {
    expect(metricRows(backtest()).map((row) => row.value)).toEqual([
      formatPrice(10000),
      formatPrice(12525),
      formatPrice(2525),
      "+25.25 %",
      formatPrice(16025),
      formatPercent(60.25),
      formatPrice(-3500),
      formatPrice(0),
      "+60.25 %",
      "-35.00 p. p.",
      "3",
      "66.67 %",
      "12.30 %",
    ]);
  });

  it.each([
    ["contributedCapital", "Aportado", 24000],
    ["profit", "Ganancia", -1234.5],
    ["dcaFinalCapital", "Valor final DCA", 27500.25],
    ["dcaDifference", "Diferencia vs DCA", 410.75],
    ["uninvestedCash", "Efectivo sin invertir", 8765.43],
  ] as const)("formats %s as money under %s", (field, label, amount) => {
    const response = backtest({ metrics: { ...backtest().metrics, [field]: amount } });
    expect(valueOf(metricRows(response), label)).toBe(formatPrice(amount));
  });

  it("formats the DCA return as a signed percentage", () => {
    const response = backtest({ metrics: { ...backtest().metrics, dcaReturnPercent: -7.5 } });
    expect(valueOf(metricRows(response), "Rentabilidad DCA")).toBe(formatPercent(-7.5));
  });

  it("shows_a_negative_difference_against_dca", () => {
    const response = backtest({ metrics: { ...backtest().metrics, dcaDifference: -125 } });
    expect(valueOf(metricRows(response), "Diferencia vs DCA")).toBe(formatPrice(-125));
  });

  it("reads like buy and hold when nothing is contributed", () => {
    const rows = metricRows(withoutTrades);
    expect(valueOf(rows, "Aportado")).toBe(formatPrice(10000));
    expect(valueOf(rows, "Rentabilidad DCA")).toBe(valueOf(rows, "Buy & hold"));
    expect(valueOf(rows, "Efectivo sin invertir")).toBe(formatPrice(0));
  });

  it.each([
    [10, "+10.00 p. p."],
    [-35, "-35.00 p. p."],
    [0, "0.00 p. p."],
  ])("shows the excess return %d as signed percentage points", (points, expected) => {
    const response = backtest({ metrics: { ...backtest().metrics, excessReturnPoints: points } });
    expect(valueOf(metricRows(response), "Diferencia (p. p.)")).toBe(expected);
  });

  it("shows a dash as win rate when there are no trades", () => {
    const rows = metricRows(withoutTrades);
    expect(valueOf(rows, "% ganadoras")).toBe("—");
    expect(valueOf(rows, "Nº de operaciones")).toBe("0");
    expect(valueOf(rows, "Rentabilidad total")).toBe("0.00 %");
  });
});

describe("tradeRows", () => {
  it("formats entry, exit and result of each trade in order", () => {
    expect(tradeRows(backtest())).toEqual([
      {
        entryDate: "15 ene 2024",
        entryPrice: "100,00",
        exitDate: "20 feb 2024",
        exitPrice: "125,25",
        returnPercent: "+25.25 %",
        profit: "2525,00",
        closedAtEnd: "",
        trend: "up",
      },
      {
        entryDate: "01 mar 2024",
        entryPrice: "130,00",
        exitDate: "29 mar 2024",
        exitPrice: "128,50",
        returnPercent: "-1.15 %",
        profit: "-145,70",
        closedAtEnd: "Cerrada al final",
        trend: "down",
      },
    ]);
  });

  it("marks only trades force-closed at the last candle", () => {
    const marks = tradeRows(backtest()).map((row) => row.closedAtEnd);
    expect(marks).toEqual(["", "Cerrada al final"]);
  });

  it("returns no rows without trades", () => {
    expect(tradeRows(withoutTrades)).toEqual([]);
  });
});

// Importes y precios comparten formateador: 4 cifras sin separador de miles, 5 con él (es-ES).
describe("amounts", () => {
  it.each([9876.5, 12525])("formats final capital %d like a price", (finalCapital) => {
    const response = backtest({ metrics: { ...backtest().metrics, finalCapital } });
    expect(valueOf(metricRows(response), "Capital final")).toBe(formatPrice(finalCapital));
  });

  it.each([2525, -1234.5, 12525])("formats trade profit %d like a price", (profit) => {
    const response = backtest({ trades: [{ ...winningTrade, profit }] });
    expect(tradeRows(response)[0]?.profit).toBe(formatPrice(profit));
  });
});

describe("hasTrades", () => {
  it("is true when the backtest produced trades", () => {
    expect(hasTrades(backtest())).toBe(true);
  });

  it("is false with an empty trade list", () => {
    expect(hasTrades(withoutTrades)).toBe(false);
  });

  it("exposes the empty-state message of CA-11", () => {
    expect(NO_TRADES_MESSAGE).toBe("La estrategia no generó operaciones en este escenario");
  });
});

describe("backtestErrorMessage", () => {
  it("explains a 404 in Spanish whatever the server title", () => {
    expect(backtestErrorMessage(new ApiError("Simulation not found", 404))).toBe(
      "El activo o el escenario ya no existe",
    );
    expect(backtestErrorMessage(new ApiError("Escenario no encontrado", 404))).toBe(
      "El activo o el escenario ya no existe",
    );
  });

  it("keeps the message of any other API error", () => {
    const error = new ApiError("No existe la estrategia «x»", 400);
    expect(backtestErrorMessage(error)).toBe("No existe la estrategia «x»");
  });

  it("keeps the message of a non-API error", () => {
    expect(backtestErrorMessage(new Error("Failed to fetch"))).toBe("Failed to fetch");
  });
});

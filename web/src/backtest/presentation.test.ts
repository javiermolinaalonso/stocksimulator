import { describe, expect, it } from "vitest";
import { ApiError, type BacktestResponse } from "../api/client";
import { formatMoney, formatPercent } from "../format";
import {
  NO_TRADES_MESSAGE,
  backtestErrorMessage,
  hasTrades,
  metricGroups,
  strategyNameFor,
  tradeRows,
} from "./presentation";

type Trade = BacktestResponse["trades"][number];

const winningTrade: Trade = {
  entryDate: "2024-01-15",
  entryPrice: 100,
  exitDate: "2024-02-20",
  exitPrice: 125.25,
  shares: 100,
  entryCapital: 10000,
  exitCapital: 12525,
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
  entryCapital: 12625.0,
  exitCapital: 12479.3,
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
      dcaMaxDrawdownPercent: 0,
      dcaTradeCount: 1,
      dcaWinningTrades: 1,
      dcaWinRatePercent: 100,
    },
    trades: [winningTrade, losingTradeClosedAtEnd],
    indicators: [],
    contributions: [],
    equity: { strategy: [], dca: [], contributed: [] },
    ...overrides,
  };
}

// Respuesta de una serie sin cruces (CA-11): 0 operaciones, rentabilidad 0 % y % ganadoras null.
const withoutTrades = backtest({
  metrics: {
    initialCapital: 10000,
    finalCapital: 10000,
    totalReturnPercent: 0,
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
    dcaMaxDrawdownPercent: 0,
    dcaTradeCount: 1,
    dcaWinningTrades: 1,
    dcaWinRatePercent: 100,
  },
  trades: [],
});

function valueOf(rows: { label: string; value: string }[], label: string): string | undefined {
  return rows.find((row) => row.label === label)?.value;
}

const NAME = "Cruce de medias";

function rowsOf(response: BacktestResponse) {
  return metricGroups(response, NAME).flatMap((group) => group.rows);
}

describe("strategyNameFor", () => {
  const catalog = [
    { id: "ma-crossover", name: "Cruce de medias", parameters: [] },
    { id: "rsi", name: "RSI", parameters: [] },
  ];

  it("returns the catalog name of the strategy", () => {
    expect(strategyNameFor(catalog, "rsi")).toBe("RSI");
  });

  it("falls back to the id when the catalog does not know it", () => {
    expect(strategyNameFor(catalog, "unknown")).toBe("unknown");
    expect(strategyNameFor([], "ma-crossover")).toBe("ma-crossover");
  });
});

describe("metricGroups", () => {
  it("puts the reference before the strategy", () => {
    const groups = metricGroups(backtest(), NAME);
    expect(groups.map((group) => group.id)).toEqual(["reference", "strategy"]);
    expect(groups.map((group) => group.title)).toEqual([
      "Referencia (DCA)",
      "Estrategia: Cruce de medias",
    ]);
  });

  it("lists the dca reference metrics", () => {
    const rows = metricGroups(backtest(), NAME)[0]?.rows ?? [];
    expect(rows.map((row) => row.label)).toEqual([
      "Aportado",
      "Valor final DCA",
      "Rentabilidad DCA",
    ]);
    expect(rows.map((row) => row.value)).toEqual([
      formatMoney(10000),
      formatMoney(16025),
      formatPercent(60.25),
    ]);
  });

  it("lists the strategy metrics in display order", () => {
    const rows = metricGroups(backtest(), NAME)[1]?.rows ?? [];
    expect(rows.map((row) => row.label)).toEqual([
      "Capital final",
      "Ganancia",
      "Rentabilidad total",
      "Diferencia vs DCA",
      "Efectivo sin invertir",
      "Nº de operaciones",
      "% ganadoras",
      "Máximo drawdown",
    ]);
    expect(rows.map((row) => row.value)).toEqual([
      formatMoney(12525),
      formatMoney(2525),
      "+25.25 %",
      formatMoney(-3500),
      formatMoney(0),
      "3",
      "66.67 %",
      "12.30 %",
    ]);
  });

  it("keeps every metric exactly once", () => {
    const labels = rowsOf(backtest()).map((row) => row.label);
    expect(new Set(labels).size).toBe(11);
    expect([...labels].sort()).toEqual(
      [
        "Aportado",
        "Capital final",
        "Ganancia",
        "Rentabilidad total",
        "Valor final DCA",
        "Rentabilidad DCA",
        "Diferencia vs DCA",
        "Efectivo sin invertir",
        "Nº de operaciones",
        "% ganadoras",
        "Máximo drawdown",
      ].sort(),
    );
  });

  it("keeps both groups without monthly contribution", () => {
    const groups = metricGroups(withoutTrades, NAME);
    expect(groups.map((group) => group.rows.length)).toEqual([3, 8]);
    const rows = groups.flatMap((group) => group.rows);
    expect(valueOf(rows, "Aportado")).toBe(formatMoney(10000));
    expect(valueOf(rows, "Rentabilidad DCA")).toBe(formatPercent(4.5));
    expect(valueOf(rows, "% ganadoras")).toBe("—");
  });

  it("uses the strategy name verbatim in the title", () => {
    expect(metricGroups(backtest(), "Medias <7/21>")[1]?.title).toBe("Estrategia: Medias <7/21>");
  });

  it.each([
    ["contributedCapital", "Aportado", 24000],
    ["profit", "Ganancia", -1234.5],
    ["dcaFinalCapital", "Valor final DCA", 27500.25],
    ["dcaDifference", "Diferencia vs DCA", 410.75],
    ["uninvestedCash", "Efectivo sin invertir", 8765.43],
  ] as const)("formats %s as money under %s", (field, label, amount) => {
    const response = backtest({ metrics: { ...backtest().metrics, [field]: amount } });
    expect(valueOf(rowsOf(response), label)).toBe(formatMoney(amount));
  });

  it("formats the DCA return as a signed percentage", () => {
    const response = backtest({ metrics: { ...backtest().metrics, dcaReturnPercent: -7.5 } });
    expect(valueOf(rowsOf(response), "Rentabilidad DCA")).toBe(formatPercent(-7.5));
  });

  it("shows_a_negative_difference_against_dca", () => {
    const response = backtest({ metrics: { ...backtest().metrics, dcaDifference: -125 } });
    expect(valueOf(rowsOf(response), "Diferencia vs DCA")).toBe(formatMoney(-125));
  });

  it("shows the dca return when nothing is contributed", () => {
    const rows = rowsOf(withoutTrades);
    expect(valueOf(rows, "Aportado")).toBe(formatMoney(10000));
    expect(valueOf(rows, "Rentabilidad DCA")).toBe(formatPercent(4.5));
    expect(valueOf(rows, "Efectivo sin invertir")).toBe(formatMoney(0));
  });

  it("does not show buy and hold rows", () => {
    const labels = rowsOf(backtest()).map((row) => row.label);
    const forbidden = labels.filter(
      (label) => label.includes("Buy & hold") || label.includes("p. p."),
    );
    expect(forbidden).toEqual([]);
  });

  it("shows a dash as win rate when there are no trades", () => {
    const rows = rowsOf(withoutTrades);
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
        entryCapital: "$10.000,00",
        exitCapital: "$12.525,00",
        returnPercent: "+25.25 %",
        profit: "$2525,00",
        closedAtEnd: "",
        trend: "up",
      },
      {
        entryDate: "01 mar 2024",
        entryPrice: "130,00",
        exitDate: "29 mar 2024",
        exitPrice: "128,50",
        entryCapital: "$12.625,00",
        exitCapital: "$12.479,30",
        returnPercent: "-1.15 %",
        profit: "-$145,70",
        closedAtEnd: "Cerrada al final",
        trend: "down",
      },
    ]);
  });

  it("shows invested and recovered capital", () => {
    const response = backtest();
    const rows = tradeRows(response);
    expect(rows.map((row) => row.entryCapital)).toEqual(
      response.trades.map((trade) => formatMoney(trade.entryCapital)),
    );
    expect(rows.map((row) => row.exitCapital)).toEqual(
      response.trades.map((trade) => formatMoney(trade.exitCapital)),
    );
  });

  it("profit is shown as returned by the API", () => {
    const trade = { ...winningTrade, profit: 1 };
    expect(tradeRows(backtest({ trades: [trade] }))[0]?.profit).toBe(formatMoney(1));
  });

  it("marks only trades force-closed at the last candle", () => {
    const marks = tradeRows(backtest()).map((row) => row.closedAtEnd);
    expect(marks).toEqual(["", "Cerrada al final"]);
  });

  it("returns no rows without trades", () => {
    expect(tradeRows(withoutTrades)).toEqual([]);
  });
});

// Los importes usan «$» y el formato es-ES de precios: 4 cifras sin separador de miles, 5 con él.
describe("amounts", () => {
  it.each([9876.5, 12525])("formats final capital %d as money", (finalCapital) => {
    const response = backtest({ metrics: { ...backtest().metrics, finalCapital } });
    expect(valueOf(rowsOf(response), "Capital final")).toBe(formatMoney(finalCapital));
  });

  it.each([2525, -1234.5, 12525])("formats trade profit %d as money", (profit) => {
    const response = backtest({ trades: [{ ...winningTrade, profit }] });
    expect(tradeRows(response)[0]?.profit).toBe(formatMoney(profit));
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

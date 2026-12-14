import { describe, expect, it } from "vitest";
import type { BacktestResponse, Candle } from "../api/client";
import {
  buildOverlay,
  contributionMarkers,
  lineSegments,
  overlayColor,
  sliceOverlay,
  tradeMarkers,
  type ChartOverlay,
} from "./chart-overlay";

type Trade = BacktestResponse["trades"][number];

// Diez sesiones consecutivas: el índice de vela coincide con (día - 1).
const candles: Candle[] = Array.from({ length: 10 }, (_, index) => ({
  date: `2024-01-${String(index + 1).padStart(2, "0")}`,
  open: 100 + index,
  high: 102 + index,
  low: 98 + index,
  close: 101 + index,
  volume: 1000,
}));

function trade(entryDate: string, exitDate: string, closedAtEnd = false): Trade {
  return {
    entryDate,
    entryPrice: 100,
    exitDate,
    exitPrice: 110,
    shares: 10,
    entryCapital: 1000,
    exitCapital: 1100,
    profit: 100,
    returnPercent: 10,
    closedAtEnd,
  };
}

describe("tradeMarkers", () => {
  it("marks a buy at the entry candle and a sell at the exit candle", () => {
    expect(tradeMarkers(candles, [trade("2024-01-03", "2024-01-06")])).toEqual([
      { index: 2, kind: "buy" },
      { index: 5, kind: "sell" },
    ]);
  });

  it("keeps the trade order for several trades", () => {
    const trades = [trade("2024-01-02", "2024-01-04"), trade("2024-01-06", "2024-01-08")];

    expect(tradeMarkers(candles, trades)).toEqual([
      { index: 1, kind: "buy" },
      { index: 3, kind: "sell" },
      { index: 5, kind: "buy" },
      { index: 7, kind: "sell" },
    ]);
  });

  it("marks the sell of a trade closed at the end on the last candle", () => {
    expect(tradeMarkers(candles, [trade("2024-01-08", "2024-01-10", true)])).toEqual([
      { index: 7, kind: "buy" },
      { index: 9, kind: "sell" },
    ]);
  });

  it("leaves a single sell marker when several trades exit in the same session", () => {
    const trades = [
      trade("2024-01-02", "2024-01-08"),
      trade("2024-01-04", "2024-01-08"),
      trade("2024-01-06", "2024-01-08"),
    ];

    expect(tradeMarkers(candles, trades)).toEqual([
      { index: 1, kind: "buy" },
      { index: 7, kind: "sell" },
      { index: 3, kind: "buy" },
      { index: 5, kind: "buy" },
    ]);
  });

  it("keeps one sell marker per exit session when the exit dates differ", () => {
    const trades = [
      trade("2024-01-01", "2024-01-05"),
      trade("2024-01-02", "2024-01-05"),
      trade("2024-01-03", "2024-01-07"),
    ];

    const sells = tradeMarkers(candles, trades).filter((marker) => marker.kind === "sell");

    expect(sells).toEqual([
      { index: 4, kind: "sell" },
      { index: 6, kind: "sell" },
    ]);
  });

  it("keeps one buy marker per purchase on its own session", () => {
    const trades = [
      trade("2024-01-02", "2024-01-10", true),
      trade("2024-01-04", "2024-01-10", true),
      trade("2024-01-06", "2024-01-10", true),
    ];

    const buys = tradeMarkers(candles, trades).filter((marker) => marker.kind === "buy");

    expect(buys).toEqual([
      { index: 1, kind: "buy" },
      { index: 3, kind: "buy" },
      { index: 5, kind: "buy" },
    ]);
  });

  it("marks a single sell on the last candle for purchases closed at the end", () => {
    const trades = [
      trade("2024-01-02", "2024-01-10", true),
      trade("2024-01-04", "2024-01-10", true),
    ];

    expect(tradeMarkers(candles, trades)).toEqual([
      { index: 1, kind: "buy" },
      { index: 9, kind: "sell" },
      { index: 3, kind: "buy" },
    ]);
  });

  it("does not let a trade with unknown dates hide the sell of a later trade", () => {
    const trades = [trade("2023-12-29", "2024-01-05"), trade("2024-01-02", "2024-01-05")];

    expect(tradeMarkers(candles, trades)).toEqual([
      { index: 1, kind: "buy" },
      { index: 4, kind: "sell" },
    ]);
  });

  it.each([
    ["entry date", "2023-12-29", "2024-01-05"],
    ["exit date", "2024-01-05", "2024-02-01"],
    ["both dates", "2023-12-29", "2024-02-01"],
  ])("ignores a trade whose %s is not among the candles", (_, entryDate, exitDate) => {
    const trades = [trade(entryDate, exitDate), trade("2024-01-02", "2024-01-03")];

    expect(tradeMarkers(candles, trades)).toEqual([
      { index: 1, kind: "buy" },
      { index: 2, kind: "sell" },
    ]);
  });

  it("returns no markers without trades or without candles", () => {
    expect(tradeMarkers(candles, [])).toEqual([]);
    expect(tradeMarkers([], [trade("2024-01-02", "2024-01-03")])).toEqual([]);
  });
});

describe("contributionMarkers", () => {
  it("marks each contribution at its candle", () => {
    expect(
      contributionMarkers(candles, [
        { date: "2024-01-01", amount: 10500 },
        { date: "2024-01-05", amount: 500 },
      ]),
    ).toEqual([
      { index: 0, kind: "contribution" },
      { index: 4, kind: "contribution" },
    ]);
  });

  it("ignores contributions outside the candles", () => {
    expect(contributionMarkers(candles, [{ date: "2023-12-29", amount: 500 }])).toEqual([]);
  });
});

describe("lineSegments", () => {
  it("splits a line at null values without joining the gaps", () => {
    expect(lineSegments([1, 2, null, 4, 5, null, null, 8])).toEqual([
      [
        { index: 0, value: 1 },
        { index: 1, value: 2 },
      ],
      [
        { index: 3, value: 4 },
        { index: 4, value: 5 },
      ],
      [{ index: 7, value: 8 }],
    ]);
  });

  it("starts the first segment where the indicator begins to exist", () => {
    expect(lineSegments([null, null, 10, 11])).toEqual([
      [
        { index: 2, value: 10 },
        { index: 3, value: 11 },
      ],
    ]);
  });

  it.each([[[]], [[null, null, null]]])("returns no segments for %j", (values) => {
    expect(lineSegments(values)).toEqual([]);
  });
});

describe("overlayColor", () => {
  const palette = ["first", "second"] as const;

  it.each([
    [0, "first"],
    [1, "second"],
    [2, "first"],
    [5, "second"],
  ])("assigns line %i the palette colour %s in order, cycling", (lineIndex, colour) => {
    expect(overlayColor(lineIndex, palette)).toBe(colour);
  });
});

describe("buildOverlay", () => {
  it.each([[undefined], [null]])("returns an empty overlay without backtest (%s)", (backtest) => {
    expect(buildOverlay(candles, backtest)).toEqual({ lines: [], markers: [] });
  });

  it("keeps every indicator line with its label and nulls, in order", () => {
    // Tres líneas con etiquetas arbitrarias: el overlay no sabe de qué estrategia vienen (CA-17).
    const indicators = [
      { label: "SMA 3", values: [null, null, 101, 102, 103, 104, 105, 106, 107, 108] },
      { label: "Banda superior", values: [null, 110, 111, 112, 113, 114, 115, 116, 117, 118] },
      { label: "RSI", values: [50, 51, null, 53, 54, 55, 56, 57, 58, 59] },
    ];

    const overlay = buildOverlay(candles, { trades: [], indicators });

    expect(overlay.lines).toEqual(indicators);
    expect(overlay.lines.map((line) => line.label)).toEqual(["SMA 3", "Banda superior", "RSI"]);
  });

  it("builds the markers from the trades", () => {
    const overlay = buildOverlay(candles, {
      trades: [trade("2024-01-04", "2024-01-10", true)],
      indicators: [],
    });

    expect(overlay.markers).toEqual([
      { index: 3, kind: "buy" },
      { index: 9, kind: "sell" },
    ]);
  });

  it("adds contribution markers before the trade markers", () => {
    const overlay = buildOverlay(candles, {
      trades: [trade("2024-01-02", "2024-01-05")],
      indicators: [],
      contributions: [{ date: "2024-01-01", amount: 10000 }],
    });

    expect(overlay.markers).toEqual([
      { index: 0, kind: "contribution" },
      { index: 1, kind: "buy" },
      { index: 4, kind: "sell" },
    ]);
  });

  it("without contributions only marks trades", () => {
    const overlay = buildOverlay(candles, {
      trades: [trade("2024-01-02", "2024-01-05")],
      indicators: [],
    });

    expect(overlay.markers).toEqual([
      { index: 1, kind: "buy" },
      { index: 4, kind: "sell" },
    ]);
  });

  it("accepts a backtest response from the API", () => {
    const response: BacktestResponse = {
      simulationId: "00000000-0000-0000-0000-000000000001",
      pathIndex: 0,
      strategyId: "ma-crossover",
      metrics: {
        initialCapital: 10000,
        finalCapital: 11000,
        totalReturnPercent: 10,
        tradeCount: 1,
        winningTrades: 1,
        winRatePercent: 100,
        maxDrawdownPercent: 2,
        contributedCapital: 10000,
        profit: 1000,
        uninvestedCash: 0,
        dcaFinalCapital: 10900,
        dcaReturnPercent: 9,
        dcaDifference: 100,
        dcaMaxDrawdownPercent: 0,
        dcaTradeCount: 1,
        dcaWinningTrades: 1,
        dcaWinRatePercent: 100,
      },
      trades: [trade("2024-01-02", "2024-01-05")],
      indicators: [{ label: "SMA 7", values: [1, 2, 3, 4, 5, 6, 7, 8, 9, 10] }],
      contributions: [{ date: "2024-01-01", amount: 10000 }],
      equity: { strategy: [], dca: [], contributed: [] },
    };

    expect(buildOverlay(candles, response)).toEqual({
      lines: [{ label: "SMA 7", values: [1, 2, 3, 4, 5, 6, 7, 8, 9, 10] }],
      markers: [
        { index: 0, kind: "contribution" },
        { index: 1, kind: "buy" },
        { index: 4, kind: "sell" },
      ],
      equity: { strategy: [], dca: [], contributed: [] },
    });
  });

  it("carries the equity curve of the response", () => {
    const equity = {
      strategy: [10000, 10100, 10300],
      dca: [10000, 10050, 10200],
      contributed: [10000, 10000, 10000],
    };

    const overlay = buildOverlay(candles, { trades: [], indicators: [], equity });

    expect(overlay.equity).toEqual(equity);
  });

  it("has no equity without it", () => {
    const overlay = buildOverlay(candles, { trades: [], indicators: [] });

    expect(overlay).not.toHaveProperty("equity");
  });
});

describe("sliceOverlay", () => {
  const overlay: ChartOverlay = {
    lines: [
      { label: "SMA 3", values: [null, null, 1, 2, 3, 4, 5, 6, 7, 8] },
      { label: "SMA 7", values: [null, null, null, null, null, null, 1, 2, 3, 4] },
    ],
    markers: [
      { index: 3, kind: "buy" },
      { index: 4, kind: "sell" },
      { index: 6, kind: "buy" },
      { index: 9, kind: "sell" },
    ],
  };

  it("reindexes markers to the visible range and drops those before it", () => {
    expect(sliceOverlay(overlay, 4).markers).toEqual([
      { index: 0, kind: "sell" },
      { index: 2, kind: "buy" },
      { index: 5, kind: "sell" },
    ]);
  });

  it("reindexes contribution markers and drops the earlier ones", () => {
    const contributions: ChartOverlay = {
      lines: [],
      markers: [
        { index: 0, kind: "contribution" },
        { index: 4, kind: "contribution" },
      ],
    };

    expect(sliceOverlay(contributions, 3).markers).toEqual([{ index: 1, kind: "contribution" }]);
  });

  it("cuts the lines to the visible range keeping labels and nulls", () => {
    expect(sliceOverlay(overlay, 4).lines).toEqual([
      { label: "SMA 3", values: [3, 4, 5, 6, 7, 8] },
      { label: "SMA 7", values: [null, null, 1, 2, 3, 4] },
    ]);
  });

  it("returns the same content when the range starts at zero", () => {
    expect(sliceOverlay(overlay, 0)).toEqual(overlay);
  });

  it("does not modify the original overlay", () => {
    const before = structuredClone(overlay);

    sliceOverlay(overlay, 4);

    expect(overlay).toEqual(before);
  });

  it("keeps an empty overlay empty", () => {
    expect(sliceOverlay({ lines: [], markers: [] }, 4)).toEqual({ lines: [], markers: [] });
  });

  it("slices the equity curve with the candles", () => {
    const equity = {
      strategy: [1, 2, 3, 4, 5, 6],
      dca: [11, 12, 13, 14, 15, 16],
      contributed: [21, 22, 23, 24, 25, 26],
    };

    expect(sliceOverlay({ lines: [], markers: [], equity }, 3).equity).toEqual({
      strategy: [4, 5, 6],
      dca: [14, 15, 16],
      contributed: [24, 25, 26],
    });
  });

  it("keeps the overlay without equity", () => {
    expect(sliceOverlay({ lines: [], markers: [] }, 3)).not.toHaveProperty("equity");
  });
});

import { describe, expect, it } from "vitest";
import type { Candle } from "./api/client";
import { DEFAULT_VOLATILITY_WINDOW, realizedVolatilitySeries } from "./volatility";

function candle(close: number): Candle {
  return { date: "2024-01-02", open: close, high: close, low: close, close, volume: 1 };
}

describe("realizedVolatilitySeries", () => {
  it("waits for a full window of returns", () => {
    const series = realizedVolatilitySeries(
      [candle(100), candle(101), candle(102.01), candle(103.0301)],
      3,
    );

    expect(series.slice(0, 3)).toEqual([null, null, null]);
    expect(series[3]).toBeCloseTo(0, 10);
  });

  it("annualizes the sample standard deviation of log returns", () => {
    const series = realizedVolatilitySeries([candle(100), candle(101), candle(100)], 2);
    const expected = Math.sqrt(2 * Math.log(1.01) ** 2 * 252);

    expect(series[2]).toBeCloseTo(expected, 10);
  });

  it("returns nulls when there is not enough history", () => {
    const series = realizedVolatilitySeries([candle(100), candle(101)], DEFAULT_VOLATILITY_WINDOW);

    expect(series).toEqual([null, null]);
  });

  it("returns nulls for an empty series", () => {
    expect(realizedVolatilitySeries([], 3)).toEqual([]);
  });

  it("returns nulls for an invalid window", () => {
    const candles = [candle(100), candle(101), candle(102)];

    expect(realizedVolatilitySeries(candles, 1)).toEqual([null, null, null]);
    expect(realizedVolatilitySeries(candles, 2.5)).toEqual([null, null, null]);
  });
});

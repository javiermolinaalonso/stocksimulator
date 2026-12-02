import { describe, expect, it } from "vitest";
import type { Candle } from "./api/client";
import { candlesAt, changePercent, seriesStats, sliceLast } from "./series";

function candle(
  date: string,
  open: number,
  high: number,
  low: number,
  close: number,
  volume: number,
): Candle {
  return { date, open, high, low, close, volume };
}

const candles: Candle[] = [
  candle("2024-01-02", 100, 110, 95, 105, 1000),
  candle("2024-01-03", 105, 108, 101, 102, 2000),
  candle("2024-01-04", 102, 120, 100, 118, 3000),
];

describe("changePercent", () => {
  it("computes the relative change", () => {
    expect(changePercent(100, 118)).toBeCloseTo(18, 10);
    expect(changePercent(100, 50)).toBeCloseTo(-50, 10);
  });

  it("returns zero when the base is zero", () => {
    expect(changePercent(0, 10)).toBe(0);
  });
});

describe("candlesAt", () => {
  const paths = [{ candles }, { candles: candles.slice(0, 1) }];

  it("returns the requested scenario", () => {
    expect(candlesAt(paths, 1)).toHaveLength(1);
  });

  it("falls back to the first scenario when the index is out of range", () => {
    expect(candlesAt(paths, 5)).toHaveLength(3);
    expect(candlesAt(paths, -1)).toHaveLength(3);
  });

  it("returns an empty list when there are no scenarios", () => {
    expect(candlesAt([], 0)).toEqual([]);
  });
});

describe("sliceLast", () => {
  it("returns the last N candles", () => {
    expect(sliceLast(candles, 2).map((item) => item.date)).toEqual(["2024-01-03", "2024-01-04"]);
  });

  it("returns everything when N exceeds the series", () => {
    expect(sliceLast(candles, 10)).toHaveLength(3);
  });

  it("returns an empty list for non-positive counts or empty series", () => {
    expect(sliceLast(candles, 0)).toEqual([]);
    expect(sliceLast(candles, -1)).toEqual([]);
    expect(sliceLast([], 5)).toEqual([]);
  });
});

describe("seriesStats", () => {
  it("summarises the series", () => {
    const stats = seriesStats(candles);
    expect(stats).not.toBeNull();
    expect(stats?.firstClose).toBe(105);
    expect(stats?.lastClose).toBe(118);
    expect(stats?.high).toBe(120);
    expect(stats?.low).toBe(95);
    expect(stats?.averageVolume).toBe(2000);
    expect(stats?.changePercent).toBeCloseTo((118 / 105 - 1) * 100, 10);
  });

  it("returns null for an empty series", () => {
    expect(seriesStats([])).toBeNull();
  });
});

import { describe, expect, it } from "vitest";
import type { BacktestResponse } from "../api/client";
import { formatPrice } from "../format";
import { equityAt, equityDomain, hasEquity, sliceEquity, type EquityCurve } from "./equity";
import { metricGroups } from "./presentation";

const curve: EquityCurve = {
  strategy: [1000, 1200],
  dca: [900, 1100],
  contributed: [1000, 1000],
};

describe("sliceEquity", () => {
  it("keeps the sessions from start in every series", () => {
    const full: EquityCurve = {
      strategy: [1, 2, 3, 4, 5],
      dca: [11, 12, 13, 14, 15],
      contributed: [21, 22, 23, 24, 25],
    };

    expect(sliceEquity(full, 2)).toEqual({
      strategy: [3, 4, 5],
      dca: [13, 14, 15],
      contributed: [23, 24, 25],
    });
  });
});

describe("equityDomain", () => {
  it("covers the three series", () => {
    expect(equityDomain(curve)).toEqual({ min: 882, max: 1218 });
  });
});

describe("equityAt", () => {
  it("returns the three values of a session", () => {
    expect(equityAt(curve, 1)).toEqual([
      { label: "Estrategia", value: formatPrice(1200) },
      { label: "DCA", value: formatPrice(1100) },
      { label: "Aportado", value: formatPrice(1000) },
    ]);
  });

  it.each([[2], [-1]])("returns null outside the series (index %i)", (index) => {
    expect(equityAt(curve, index)).toBeNull();
  });

  it("last session matches the metrics", () => {
    const response = {
      metrics: {
        initialCapital: 10000,
        finalCapital: 12525,
        totalReturnPercent: 25.25,
        tradeCount: 0,
        winningTrades: 0,
        winRatePercent: null,
        maxDrawdownPercent: 0,
        contributedCapital: 10000,
        profit: 2525,
        uninvestedCash: 0,
        dcaFinalCapital: 11800.5,
        dcaReturnPercent: 18.005,
        dcaDifference: 724.5,
        dcaMaxDrawdownPercent: 0,
        dcaTradeCount: 1,
        dcaWinningTrades: 1,
        dcaWinRatePercent: 100,
      },
      trades: [],
      equity: {
        strategy: [10000, 11000, 12525],
        dca: [10000, 10500, 11800.5],
        contributed: [10000, 10000, 10000],
      },
    } as unknown as BacktestResponse;
    const rows = metricGroups(response, "Cruce de medias").flatMap((group) => group.rows);
    const metric = (label: string) => rows.find((row) => row.label === label)?.value;

    const last = equityAt(response.equity, 2);

    expect(last?.map((row) => row.value)).toEqual([
      metric("Capital final"),
      metric("Valor final DCA"),
      metric("Aportado"),
    ]);
  });
});

describe("hasEquity", () => {
  it.each([
    [undefined, false],
    [{ strategy: [], dca: [], contributed: [] }, false],
    [curve, true],
  ])("is false for missing or empty series, true otherwise (%j)", (value, expected) => {
    expect(hasEquity(value)).toBe(expected);
  });
});

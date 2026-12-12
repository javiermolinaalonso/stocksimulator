import { describe, expect, it } from "vitest";
import type { Candle } from "../api/client";
import {
  indexToX,
  priceDomain,
  priceTicks,
  priceToY,
  valueDomain,
  yToPrice,
  type PriceDomain,
} from "./scale";

function candle(high: number, low: number): Candle {
  return { date: "2024-01-02", open: low, high, low, close: high, volume: 1 };
}

describe("priceDomain", () => {
  it("pads the min and max by six percent of the span", () => {
    expect(priceDomain([candle(110, 90)])).toEqual({ min: 88.8, max: 111.2 });
  });

  it("pads flat series by two percent or one point", () => {
    expect(priceDomain([candle(100, 100)])).toEqual({ min: 98, max: 102 });
    expect(priceDomain([candle(10, 10)])).toEqual({ min: 9, max: 11 });
  });

  it("falls back to a unit domain when empty", () => {
    expect(priceDomain([])).toEqual({ min: 0, max: 1 });
  });
});

describe("valueDomain", () => {
  it("pads six percent of the span", () => {
    expect(valueDomain([900, 1200])).toEqual({ min: 882, max: 1218 });
  });

  it("pads a flat series", () => {
    expect(valueDomain([1000, 1000])).toEqual({ min: 980, max: 1020 });
  });

  it("falls back to 0..1 without values", () => {
    expect(valueDomain([])).toEqual({ min: 0, max: 1 });
  });
});

describe("priceToY", () => {
  const domain: PriceDomain = { min: 0, max: 100 };

  it("maps prices to canvas coordinates", () => {
    expect(priceToY(0, domain, 10, 100)).toBe(110);
    expect(priceToY(100, domain, 10, 100)).toBe(10);
    expect(priceToY(50, domain, 10, 100)).toBe(60);
  });

  it("centres degenerate domains", () => {
    expect(priceToY(5, { min: 5, max: 5 }, 0, 100)).toBe(50);
  });
});

describe("yToPrice", () => {
  const domain: PriceDomain = { min: 0, max: 100 };

  it("is the inverse of priceToY", () => {
    const y = priceToY(25, domain, 10, 100);
    expect(yToPrice(y, domain, 10, 100)).toBeCloseTo(25, 10);
  });

  it("returns the minimum for zero height", () => {
    expect(yToPrice(50, domain, 10, 0)).toBe(0);
  });
});

describe("indexToX", () => {
  it("centres each index in its slot", () => {
    expect(indexToX(0, 2, 10, 100)).toBe(35);
    expect(indexToX(1, 2, 10, 100)).toBe(85);
  });

  it("returns the left edge for empty series", () => {
    expect(indexToX(0, 0, 10, 100)).toBe(10);
  });
});

describe("priceTicks", () => {
  const domain: PriceDomain = { min: 0, max: 100 };

  it("splits the domain into evenly spaced ticks", () => {
    expect(priceTicks(domain, 3)).toEqual([0, 50, 100]);
  });

  it("returns the minimum when fewer than two ticks are requested", () => {
    expect(priceTicks(domain, 1)).toEqual([0]);
  });
});

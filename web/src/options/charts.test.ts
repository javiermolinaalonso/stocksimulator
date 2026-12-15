import { describe, expect, it } from "vitest";
import type { OptionChain, OptionExpiry, OptionStrike } from "../api/client";
import { atmStrike } from "./chain";
import { atmTermStructure, lineChartGeometry, smilePoints } from "./charts";

const BASE = {
  bid: 1,
  mid: 1.05,
  ask: 1.1,
  impliedVolatility: 0.25,
  delta: 0.5,
  gamma: 0.01,
  theta: -0.02,
  vega: 0.1,
  volume: 10,
  openInterest: 100,
};

function strike(k: number, callIv: number, putIv: number): OptionStrike {
  return {
    strike: k,
    call: { ...BASE, impliedVolatility: callIv },
    put: { ...BASE, impliedVolatility: putIv },
  };
}

function expiry(
  date: string,
  tenor: OptionExpiry["tenor"],
  days: number,
  strikes: OptionStrike[],
): OptionExpiry {
  return { expiry: date, tenor, daysToExpiry: days, strikes };
}

const SMILE_STRIKES = [strike(90, 0.31, 0.3), strike(100, 0.25, 0.26), strike(110, 0.21, 0.22)];
const SMILE = expiry("2026-02-06", "MONTHLY", 35, SMILE_STRIKES);

const A = expiry("2026-01-06", "ZERO_DTE", 0, [strike(99, 0.4, 0.41), strike(101, 0.39, 0.38)]);
const B = expiry("2026-02-10", "MONTHLY", 35, SMILE_STRIKES);
const C = expiry("2026-04-10", "QUARTERLY", 95, []);
const D = expiry("2026-07-10", "QUARTERLY", 186, [strike(100, 0.22, 0.23)]);

const CHAIN: OptionChain = {
  simulationId: "00000000-0000-0000-0000-000000000001",
  ticker: "ACME",
  pathIndex: 0,
  session: "2026-01-06",
  spot: 100,
  riskFreeRate: 0.04,
  expiries: [A, B, C, D],
};

describe("smilePoints", () => {
  it("uses the call IV at the exact ATM and the put below the spot", () => {
    expect(smilePoints(SMILE, 100)).toEqual([
      { x: 90, iv: 0.3 },
      { x: 100, iv: 0.25 },
      { x: 110, iv: 0.21 },
    ]);
  });

  it("uses the put IV for a strike just below the spot", () => {
    expect(smilePoints(SMILE, 100.5)).toEqual([
      { x: 90, iv: 0.3 },
      { x: 100, iv: 0.26 },
      { x: 110, iv: 0.21 },
    ]);
  });

  it("returns no points for an expiry without strikes", () => {
    expect(smilePoints(C, 100)).toEqual([]);
  });

  it("keeps the API order of the strikes", () => {
    const reversed = expiry("2026-02-06", "MONTHLY", 35, [...SMILE_STRIKES].reverse());
    expect(smilePoints(reversed, 100).map((p) => p.x)).toEqual([110, 100, 90]);
  });
});

describe("atmTermStructure", () => {
  it("returns one point per expiry with strikes, in API order", () => {
    expect(atmTermStructure(CHAIN)).toEqual([
      { x: 0, iv: 0.41, expiry: "2026-01-06", tenor: "ZERO_DTE" },
      { x: 35, iv: 0.25, expiry: "2026-02-10", tenor: "MONTHLY" },
      { x: 186, iv: 0.22, expiry: "2026-07-10", tenor: "QUARTERLY" },
    ]);
  });

  it("omits expiries without strikes", () => {
    const points = atmTermStructure(CHAIN);
    expect(points).toHaveLength(3);
    expect(points.map((p) => p.x)).toEqual([0, 35, 186]);
    expect(points.map((p) => p.expiry)).not.toContain(C.expiry);
  });

  it("returns no points for a chain without expiries", () => {
    expect(atmTermStructure({ ...CHAIN, expiries: [] })).toEqual([]);
  });

  it.each([A, B, D])("matches the smile at the ATM strike for $expiry", (exp) => {
    const atm = atmStrike(exp.strikes, CHAIN.spot);
    const smile = smilePoints(exp, CHAIN.spot).find((p) => p.x === atm);
    const term = atmTermStructure(CHAIN).find((p) => p.expiry === exp.expiry);
    expect(smile).toBeDefined();
    expect(term?.iv).toBe(smile?.iv);
  });
});

describe("lineChartGeometry", () => {
  const THREE = [
    { x: 90, iv: 0.3 },
    { x: 100, iv: 0.25 },
    { x: 110, iv: 0.3 },
  ];
  const ONE = [{ x: 100, iv: 0.25 }];
  const FLAT = [
    { x: 90, iv: 0.25 },
    { x: 110, iv: 0.25 },
  ];
  const FLOOR = [
    { x: 100, iv: 0.01 },
    { x: 110, iv: 0.5 },
  ];
  const TERM = [
    { x: 0, iv: 0.41 },
    { x: 35, iv: 0.25 },
    { x: 186, iv: 0.22 },
  ];
  const TERM_ZERO = [{ x: 0, iv: 0.25 }];
  const TERM_FAR = [
    { x: 100, iv: 0.25 },
    { x: 200, iv: 0.22 },
  ];

  function geometry(points: { x: number; iv: number }[], marker: number | null = null) {
    const result = lineChartGeometry(points, 200, 100, marker);
    if (result === null) throw new Error("expected a geometry");
    return result;
  }

  it("returns null without points", () => {
    expect(lineChartGeometry([], 200, 100, 100)).toBeNull();
  });

  it("computes the domains with a 6 percent margin", () => {
    const g = geometry(THREE);
    expect(g.xDomain.min).toBeCloseTo(88.8, 9);
    expect(g.xDomain.max).toBeCloseTo(111.2, 9);
    expect(g.yDomain.min).toBeCloseTo(0.247, 9);
    expect(g.yDomain.max).toBeCloseTo(0.303, 9);
  });

  it("maps the points to pixels in input order with y growing downwards", () => {
    const g = geometry(THREE);
    const xs = [10.714285714, 100, 189.285714286];
    const ys = [5.357142857, 94.642857143, 5.357142857];
    expect(g.points).toHaveLength(3);
    g.points.forEach((p, i) => {
      expect(p.x).toBeCloseTo(xs[i] ?? Number.NaN, 9);
      expect(p.y).toBeCloseTo(ys[i] ?? Number.NaN, 9);
    });
  });

  it("builds 5 x ticks and 3 y ticks", () => {
    const g = geometry(THREE);
    const xValues = [88.8, 94.4, 100, 105.6, 111.2];
    const xPixels = [0, 50, 100, 150, 200];
    const yValues = [0.247, 0.275, 0.303];
    const yPixels = [100, 50, 0];
    expect(g.xTicks).toHaveLength(5);
    expect(g.yTicks).toHaveLength(3);
    g.xTicks.forEach((t, i) => {
      expect(t.value).toBeCloseTo(xValues[i] ?? Number.NaN, 9);
      expect(t.x).toBeCloseTo(xPixels[i] ?? Number.NaN, 9);
    });
    g.yTicks.forEach((t, i) => {
      expect(t.value).toBeCloseTo(yValues[i] ?? Number.NaN, 9);
      expect(t.y).toBeCloseTo(yPixels[i] ?? Number.NaN, 9);
    });
  });

  it.each([
    [100, 100],
    [88.8, 0],
    [120, null],
    [null, null],
  ])("places the marker %s at %s", (marker, expected) => {
    const result = geometry(THREE, marker).markerX;
    if (expected === null) {
      expect(result).toBeNull();
    } else {
      expect(result).toBeCloseTo(expected, 9);
    }
  });

  it("centres a single point and clamps the y domain at zero", () => {
    const g = geometry(ONE);
    expect(g.xDomain.min).toBeCloseTo(98, 9);
    expect(g.xDomain.max).toBeCloseTo(102, 9);
    expect(g.yDomain.min).toBe(0);
    expect(g.yDomain.max).toBeCloseTo(1.25, 9);
    expect(g.points[0]?.x).toBeCloseTo(100, 9);
    expect(g.points[0]?.y).toBeCloseTo(80, 9);
  });

  it("floors the y domain at exactly zero when the margin would go negative", () => {
    expect(geometry(FLOOR).yDomain.min).toBe(0);
  });

  it("draws a flat IV range as a horizontal line", () => {
    const g = geometry(FLAT);
    expect(g.yDomain.min).toBe(0);
    expect(g.yDomain.max).toBeCloseTo(1.25, 9);
    expect(g.points[0]?.y).toBeCloseTo(80, 9);
    expect(g.points[1]?.y).toBeCloseTo(80, 9);
  });

  it.each([
    ["three points", THREE],
    ["a single point", ONE],
    ["a flat range", FLAT],
    ["a floored range", FLOOR],
    ["a term structure starting at zero", TERM],
    ["a single point at zero", TERM_ZERO],
  ])("keeps every point inside the plot for %s", (_name, points) => {
    for (const p of geometry(points).points) {
      expect(p.x).toBeGreaterThanOrEqual(0);
      expect(p.x).toBeLessThanOrEqual(200);
      expect(p.y).toBeGreaterThanOrEqual(0);
      expect(p.y).toBeLessThanOrEqual(100);
    }
  });

  it("floors the x domain at zero for days to expiry", () => {
    const g = geometry(TERM);
    expect(g.xDomain.min).toBe(0);
    expect(g.xDomain.max).toBeCloseTo(197.16, 9);
    expect(g.xTicks[0]?.value).toBe(0);
    expect(g.xTicks[0]?.x).toBe(0);
    expect(g.points[0]?.x).toBe(0);
    expect(g.points[1]?.x).toBeCloseTo(35.5, 2);
    expect(g.points[2]?.x).toBeCloseTo(188.68, 2);
    for (const tick of g.xTicks) {
      expect(tick.value).toBeGreaterThanOrEqual(0);
    }
  });

  it("builds the x ticks of the term structure from zero", () => {
    const g = geometry(TERM);
    const values = [0, 49.29, 98.58, 147.87, 197.16];
    const pixels = [0, 50, 100, 150, 200];
    g.xTicks.forEach((t, i) => {
      expect(t.value).toBeCloseTo(values[i] ?? Number.NaN, 9);
      expect(t.x).toBeCloseTo(pixels[i] ?? Number.NaN, 9);
    });
  });

  it("floors the x domain of a single point at zero days to [0, 1]", () => {
    const g = geometry(TERM_ZERO);
    expect(g.xDomain.min).toBe(0);
    expect(g.xDomain.max).toBeCloseTo(1, 9);
    expect(g.points[0]?.x).toBe(0);
  });

  it("keeps the margin on both sides when the points start far from zero", () => {
    const g = geometry(TERM_FAR);
    expect(g.xDomain.min).toBeCloseTo(94, 9);
    expect(g.xDomain.max).toBeCloseTo(206, 9);
    expect(g.points[0]?.x).toBeCloseTo(10.714285714, 9);
    expect(g.points[1]?.x).toBeCloseTo(189.285714286, 9);
  });

  it("gives a smaller y to a larger IV and a larger x to a larger strike", () => {
    const [low, high] = geometry(FLOOR).points;
    expect(high?.y).toBeLessThan(low?.y ?? Number.NaN);
    expect(high?.x).toBeGreaterThan(low?.x ?? Number.NaN);
  });
});

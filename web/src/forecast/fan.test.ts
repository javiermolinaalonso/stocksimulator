import { describe, expect, it } from "vitest";
import type { Candle } from "../api/client";
import { priceToY, type PriceDomain } from "../chart/scale";
import {
  priceFanGeometry,
  visibleHistory,
  volatilityFanGeometry,
  type Band,
  type FanPoint,
  type FanStep,
} from "./fan";

// Las coordenadas salen de divisiones en coma flotante; 9 decimales sobran para un píxel.
const DIGITS = 9;
const WIDTH = 100;
const HEIGHT = 100;

function candle(date: string, open: number, high: number, low: number, close: number): Candle {
  return { date, open, high, low, close, volume: 1000 };
}

const CANDLES: Candle[] = [
  candle("2026-12-01", 100, 104, 98, 102),
  candle("2026-12-02", 102, 106, 101, 105),
  candle("2026-12-03", 105, 107, 100, 103),
];

function band(p5: number, p25: number, p50: number, p75: number, p95: number): Band {
  return { p5, p25, p50, p75, p95 };
}

function flat(value: number): Band {
  return band(value, value, value, value, value);
}

function step(date: string, price: Band, volatility: Band): FanStep {
  return { date, price, volatility };
}

const STEPS: FanStep[] = [
  step("2026-12-04", band(95, 101, 104, 106, 112), band(0.18, 0.2, 0.22, 0.25, 0.3)),
  step("2026-12-07", band(90, 99, 105, 109, 118), band(0.15, 0.19, 0.23, 0.27, 0.35)),
];

const HISTORY_VOLATILITY = [0.2, 0.24, 0.21];

function priceGeometry(candles: readonly Candle[] = CANDLES, steps: readonly FanStep[] = STEPS) {
  const geometry = priceFanGeometry(candles, steps, WIDTH, HEIGHT);
  if (geometry === null) {
    throw new Error("expected a price fan geometry");
  }
  return geometry;
}

function volatilityGeometry(
  history: readonly (number | null)[] = HISTORY_VOLATILITY,
  steps: readonly FanStep[] = STEPS,
) {
  const geometry = volatilityFanGeometry(history, steps, WIDTH, HEIGHT);
  if (geometry === null) {
    throw new Error("expected a volatility fan geometry");
  }
  return geometry;
}

function at(domain: PriceDomain, x: number, value: number): FanPoint {
  return { x, y: priceToY(value, domain, 0, HEIGHT) };
}

function expectPoints(actual: readonly FanPoint[], expected: readonly FanPoint[]): void {
  expect(actual).toHaveLength(expected.length);
  expected.forEach((point, index) => {
    expect(actual[index]?.x).toBeCloseTo(point.x, DIGITS);
    expect(actual[index]?.y).toBeCloseTo(point.y, DIGITS);
  });
}

// El contrato admite cerrar el polígono repitiendo el primer punto.
function vertices(polygon: readonly FanPoint[]): readonly FanPoint[] {
  const first = polygon[0];
  const last = polygon.at(-1);
  const repeatsFirst = polygon.length > 1 && first?.x === last?.x && first?.y === last?.y;
  return repeatsFirst ? polygon.slice(0, -1) : polygon;
}

function ysAt(points: readonly FanPoint[], x: number): number[] {
  return points.filter((point) => Math.abs(point.x - x) < 1e-6).map((point) => point.y);
}

type Geometry = ReturnType<typeof priceGeometry> | ReturnType<typeof volatilityGeometry>;

function bandPoints(geometry: Geometry): FanPoint[] {
  return [...geometry.outerBand, ...geometry.innerBand, ...geometry.median];
}

// En cada x, de arriba abajo: p95, p75, p50, p25, p5.
function expectNested(geometry: Geometry, xs: readonly number[]): void {
  for (const x of xs) {
    const outer = ysAt(geometry.outerBand, x);
    const inner = ysAt(geometry.innerBand, x);
    const median = ysAt(geometry.median, x);
    expect(median).toHaveLength(1);
    const ordered = [
      Math.min(...outer),
      Math.min(...inner),
      ...median,
      Math.max(...inner),
      Math.max(...outer),
    ];
    ordered.slice(1).forEach((y, index) => {
      expect(y).toBeGreaterThanOrEqual((ordered[index] ?? Number.NaN) - 1e-9);
    });
  }
}

function expectInsideCanvas(ys: readonly number[]): void {
  expect(ys.length).toBeGreaterThan(0);
  for (const y of ys) {
    expect(y).toBeGreaterThanOrEqual(0);
    expect(y).toBeLessThanOrEqual(HEIGHT);
  }
}

describe("priceFanGeometry", () => {
  it("places the history first and the fan after it", () => {
    const geometry = priceGeometry();

    expect(geometry.candles).toHaveLength(3);
    [10, 30, 50].forEach((x, index) => {
      expect(geometry.candles[index]?.x).toBeCloseTo(x, DIGITS);
    });
    expect(geometry.median).toHaveLength(3);
    [50, 70, 90].forEach((x, index) => {
      expect(geometry.median[index]?.x).toBeCloseTo(x, DIGITS);
    });
  });

  it("maps every candle price on the shared price axis", () => {
    const geometry = priceGeometry();

    CANDLES.forEach((source, index) => {
      const drawn = geometry.candles[index];
      expect(drawn?.openY).toBeCloseTo(at(geometry.domain, 0, source.open).y, DIGITS);
      expect(drawn?.highY).toBeCloseTo(at(geometry.domain, 0, source.high).y, DIGITS);
      expect(drawn?.lowY).toBeCloseTo(at(geometry.domain, 0, source.low).y, DIGITS);
      expect(drawn?.closeY).toBeCloseTo(at(geometry.domain, 0, source.close).y, DIGITS);
    });
  });

  it("anchors the fan at the last close", () => {
    const geometry = priceGeometry();
    const anchor = at(geometry.domain, 50, 103);

    expectPoints(geometry.median.slice(0, 1), [anchor]);
    expectPoints(geometry.outerBand.slice(0, 1), [anchor]);
    expectPoints(geometry.innerBand.slice(0, 1), [anchor]);
  });

  it("draws the median through the p50 of every step", () => {
    const geometry = priceGeometry();
    const y = geometry.domain;

    expectPoints(geometry.median, [at(y, 50, 103), at(y, 70, 104), at(y, 90, 105)]);
  });

  it("closes each band as a polygon", () => {
    const geometry = priceGeometry();
    const y = geometry.domain;

    expectPoints(vertices(geometry.outerBand), [
      at(y, 50, 103),
      at(y, 70, 112),
      at(y, 90, 118),
      at(y, 90, 90),
      at(y, 70, 95),
    ]);
    expectPoints(vertices(geometry.innerBand), [
      at(y, 50, 103),
      at(y, 70, 106),
      at(y, 90, 109),
      at(y, 90, 99),
      at(y, 70, 101),
    ]);
  });

  it.each([
    { case: "a band wider than the candles", steps: STEPS, lowest: 90, highest: 118 },
    {
      case: "candles wider than the band",
      steps: [step("2026-12-04", band(101, 102, 103, 104, 105), flat(0.2))],
      lowest: 98,
      highest: 107,
    },
  ])("covers candles and the outer band with $case", ({ steps, lowest, highest }) => {
    const geometry = priceGeometry(CANDLES, steps);

    expect(geometry.domain.min).toBeLessThanOrEqual(lowest);
    expect(geometry.domain.max).toBeGreaterThanOrEqual(highest);
    expectInsideCanvas([
      ...geometry.candles.flatMap((c) => [c.openY, c.highY, c.lowY, c.closeY]),
      ...bandPoints(geometry).map((point) => point.y),
    ]);
  });

  it("nests the bands", () => {
    expectNested(priceGeometry(), [50, 70, 90]);
  });

  it("without a fan draws only the history", () => {
    const geometry = priceGeometry(CANDLES, []);

    [100 / 6, 50, 500 / 6].forEach((x, index) => {
      expect(geometry.candles[index]?.x).toBeCloseTo(x, DIGITS);
    });
    expect(bandPoints(geometry)).toEqual([]);
    expectInsideCanvas(geometry.candles.flatMap((c) => [c.highY, c.lowY]));
  });

  it("returns null without candles", () => {
    expect(priceFanGeometry([], STEPS, WIDTH, HEIGHT)).toBeNull();
  });
});

describe("volatilityFanGeometry", () => {
  it("places the history first and the unanchored fan after it", () => {
    const geometry = volatilityGeometry();
    const y = geometry.domain;

    expect(geometry.history).toHaveLength(1);
    expectPoints(geometry.history[0] ?? [], [at(y, 10, 0.2), at(y, 30, 0.24), at(y, 50, 0.21)]);
    expectPoints(geometry.median, [at(y, 70, 0.22), at(y, 90, 0.23)]);
  });

  it("closes each band as a polygon", () => {
    const geometry = volatilityGeometry();
    const y = geometry.domain;

    expectPoints(vertices(geometry.outerBand), [
      at(y, 70, 0.3),
      at(y, 90, 0.35),
      at(y, 90, 0.15),
      at(y, 70, 0.18),
    ]);
    expectPoints(vertices(geometry.innerBand), [
      at(y, 70, 0.25),
      at(y, 90, 0.27),
      at(y, 90, 0.19),
      at(y, 70, 0.2),
    ]);
  });

  it("covers history and the outer band", () => {
    const geometry = volatilityGeometry([0.5, 0.05, 0.21]);

    expect(geometry.domain.min).toBeLessThanOrEqual(0.05);
    expect(geometry.domain.max).toBeGreaterThanOrEqual(0.5);
    expectInsideCanvas(
      [...geometry.history.flat(), ...bandPoints(geometry)].map((point) => point.y),
    );
  });

  it("nests the bands", () => {
    expectNested(volatilityGeometry(), [70, 90]);
  });

  it.each([
    { case: "a history that varies", history: HISTORY_VOLATILITY },
    { case: "a history equal to the band", history: [0.25, 0.25, 0.25] },
  ])("keeps a collapsed band finite with $case", ({ history }) => {
    const steps = [
      step("2026-12-04", flat(103), flat(0.25)),
      step("2026-12-07", flat(103), flat(0.25)),
    ];

    const geometry = volatilityGeometry(history, steps);

    const all = [...geometry.history.flat(), ...bandPoints(geometry)];
    expect(all.every((point) => Number.isFinite(point.x) && Number.isFinite(point.y))).toBe(true);
    for (const x of [70, 90]) {
      const ys = ysAt(bandPoints(geometry), x);
      expect(ys.length).toBeGreaterThan(0);
      expect(Math.max(...ys) - Math.min(...ys)).toBeCloseTo(0, DIGITS);
    }
  });

  it("skips missing volatility", () => {
    const geometry = volatilityGeometry([null, null, 0.2, null, 0.3, 0.25], []);
    const y = geometry.domain;
    const x = (index: number) => ((index + 0.5) * WIDTH) / 6;

    expect(geometry.history).toHaveLength(2);
    expectPoints(geometry.history[0] ?? [], [at(y, x(2), 0.2)]);
    expectPoints(geometry.history[1] ?? [], [at(y, x(4), 0.3), at(y, x(5), 0.25)]);
    // Un hueco tratado como cero hundiría el eje.
    expect(y.min).toBeGreaterThan(0);
  });

  it("without a fan draws only the history", () => {
    const geometry = volatilityGeometry(HISTORY_VOLATILITY, []);

    expect(geometry.history.flat()).toHaveLength(3);
    expect(bandPoints(geometry)).toEqual([]);
  });

  it("returns null without candles", () => {
    expect(volatilityFanGeometry([], STEPS, WIDTH, HEIGHT)).toBeNull();
  });
});

describe("visibleHistory", () => {
  const sessions = (count: number): Candle[] =>
    Array.from({ length: count }, (_, index) => candle(`session-${index}`, 100, 101, 99, 100));

  it.each([
    { total: 300, kept: 120 },
    { total: 121, kept: 120 },
    { total: 120, kept: 120 },
    { total: 80, kept: 80 },
    { total: 0, kept: 0 },
  ])("keeps the last $kept of $total candles", ({ total, kept }) => {
    const candles = sessions(total);

    expect(visibleHistory(candles)).toEqual(candles.slice(total - kept));
  });
});

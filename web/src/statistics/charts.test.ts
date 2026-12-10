import { describe, expect, it } from "vitest";
import type { Correlogram, StatisticsBin } from "../api/client";
import { correlogramGeometry, formatCorrelation, histogramGeometry } from "./charts";

// Las coordenadas salen de divisiones en coma flotante; 9 decimales sobran para un píxel.
const DIGITS = 9;

function expectClose(actual: number[], expected: number[]): void {
  expect(actual).toHaveLength(expected.length);
  expected.forEach((value, index) => {
    expect(actual[index]).toBeCloseTo(value, DIGITS);
  });
}

const BINS: StatisticsBin[] = [
  { lower: 0, upper: 1, share: 0.25, normalShare: 0.2 },
  { lower: 1, upper: 2, share: 0.5, normalShare: 0.4 },
  { lower: 2, upper: 3, share: 0.25, normalShare: 0.2 },
];

function correlogram(overrides: Partial<Correlogram> = {}): Correlogram {
  return {
    id: "returns",
    band: 0.25,
    points: [
      { lag: 1, value: 0.5 },
      { lag: 2, value: -0.25 },
      { lag: 3, value: null },
    ],
    ...overrides,
  };
}

describe("histogramGeometry", () => {
  it("lays the bars side by side across the width", () => {
    const geometry = histogramGeometry(BINS, 300, 100);

    expectClose(geometry?.bars.map((bar) => bar.x) ?? [], [0, 100, 200]);
    expectClose(geometry?.bars.map((bar) => bar.width) ?? [], [100, 100, 100]);
  });

  it("scales the bar heights to the highest share", () => {
    const geometry = histogramGeometry(BINS, 300, 100);

    expectClose(geometry?.bars.map((bar) => bar.height) ?? [], [50, 100, 50]);
    expectClose(geometry?.bars.map((bar) => bar.y) ?? [], [50, 0, 50]);
  });

  it("scales to the normal reference when it is higher than every share", () => {
    const taller = BINS.map((bin) => ({ ...bin, normalShare: bin.share * 2 }));

    const geometry = histogramGeometry(taller, 300, 100);

    expectClose(geometry?.bars.map((bar) => bar.height) ?? [], [25, 50, 25]);
    expectClose(geometry?.normal?.map((point) => point.y) ?? [], [50, 0, 50]);
  });

  it("draws the normal reference at the middle of every bin", () => {
    const normal = histogramGeometry(BINS, 300, 100)?.normal ?? [];

    expectClose(
      normal.map((point) => point.x),
      [50, 150, 250],
    );
    expectClose(
      normal.map((point) => point.y),
      [60, 20, 60],
    );
  });

  it("drops the normal reference when any bin lacks it", () => {
    const partial = BINS.map((bin, index) => (index === 1 ? { ...bin, normalShare: null } : bin));

    const geometry = histogramGeometry(partial, 300, 100);

    expect(geometry?.normal).toBeNull();
    expect(geometry?.bars).toEqual(histogramGeometry(BINS, 300, 100)?.bars);
  });

  it("labels the axis at the first and last edges", () => {
    const ticks = histogramGeometry(BINS, 300, 100)?.ticks ?? [];

    expect(ticks.map((tick) => tick.value)).toEqual([0, 3]);
    expectClose(
      ticks.map((tick) => tick.x),
      [0, 300],
    );
  });

  it("labels zero too when it falls inside the range", () => {
    const centred: StatisticsBin[] = [
      { lower: -1, upper: 0, share: 0.25, normalShare: 0.2 },
      { lower: 0, upper: 1, share: 0.5, normalShare: 0.4 },
      { lower: 1, upper: 2, share: 0.25, normalShare: 0.2 },
    ];

    const ticks = histogramGeometry(centred, 300, 100)?.ticks ?? [];

    expect(ticks.map((tick) => tick.value)).toEqual([-1, 0, 2]);
    expectClose(
      ticks.map((tick) => tick.x),
      [0, 100, 300],
    );
  });

  it("has nothing to draw without bins", () => {
    expect(histogramGeometry([], 300, 100)).toBeNull();
  });

  it("exposes the highest share as the top of the scale", () => {
    expect(histogramGeometry(BINS, 300, 100)?.yMax).toBeCloseTo(0.5, DIGITS);
  });

  it("exposes the highest normal share as the top of the scale when it beats every bar", () => {
    const taller = BINS.map((bin) => ({ ...bin, normalShare: bin.share * 2 }));

    expect(histogramGeometry(taller, 300, 100)?.yMax).toBeCloseTo(1, DIGITS);
  });

  it("falls back to a unit scale when every share is zero", () => {
    const flat = BINS.map((bin) => ({ ...bin, share: 0, normalShare: 0 }));

    const geometry = histogramGeometry(flat, 300, 100);

    expect(geometry?.yMax).toBe(1);
    expectClose(geometry?.bars.map((bar) => bar.height) ?? [], [0, 0, 0]);
  });
});

describe("formatCorrelation", () => {
  // El negativo usa el signo menos tipográfico (U+2212) y el nulo la raya (U+2014), como fija #97.
  it.each([
    { value: 0.5, expected: "0.500" },
    { value: -0.25, expected: "−0.250" },
    { value: 0, expected: "0.000" },
    { value: null, expected: "—" },
  ])("formats $value as $expected", ({ value, expected }) => {
    expect(formatCorrelation(value)).toBe(expected);
  });

  it("is the same text the accessible lag labels carry", () => {
    const geometry = correlogramGeometry(correlogram(), 300, 200);

    expect(geometry.bars.map((bar) => bar.label)).toEqual(
      correlogram().points.map(
        (point) => `Retardo ${point.lag}: ${formatCorrelation(point.value)}`,
      ),
    );
  });
});

describe("correlogramGeometry", () => {
  it("centres the domain on zero with the largest value or band", () => {
    const geometry = correlogramGeometry(correlogram(), 300, 200);

    expect(geometry.domain).toBeCloseTo(0.5, DIGITS);
    expect(geometry.zeroY).toBeCloseTo(100, DIGITS);
  });

  it("draws a positive correlation upwards from zero in the middle of its slot", () => {
    const bar = correlogramGeometry(correlogram(), 300, 200).bars[0];

    expect(bar?.lag).toBe(1);
    expect(bar?.missing).toBe(false);
    expectClose(
      [bar?.rect?.x ?? NaN, bar?.rect?.width ?? NaN, bar?.rect?.y ?? NaN, bar?.rect?.height ?? NaN],
      [20, 60, 0, 100],
    );
  });

  it("draws a negative correlation downwards from zero", () => {
    const bar = correlogramGeometry(correlogram(), 300, 200).bars[1];

    expectClose(
      [bar?.rect?.x ?? NaN, bar?.rect?.width ?? NaN, bar?.rect?.y ?? NaN, bar?.rect?.height ?? NaN],
      [120, 60, 100, 50],
    );
  });

  it("marks a lag without value as missing and draws no rectangle", () => {
    const bar = correlogramGeometry(correlogram(), 300, 200).bars[2];

    expect(bar?.lag).toBe(3);
    expect(bar?.missing).toBe(true);
    expect(bar?.rect).toBeNull();
  });

  it("draws the white noise band on both sides of zero", () => {
    const bands = correlogramGeometry(correlogram(), 300, 200).bands;

    expectClose(bands, [50, 150]);
  });

  it("draws no band when the correlogram has none", () => {
    const geometry = correlogramGeometry(correlogram({ band: null }), 300, 200);

    expect(geometry.bands).toEqual([]);
    expect(geometry.domain).toBeCloseTo(0.5, DIGITS);
  });

  it("widens the domain to a band larger than every value", () => {
    const geometry = correlogramGeometry(correlogram({ band: 0.8 }), 300, 200);

    expect(geometry.domain).toBeCloseTo(0.8, DIGITS);
  });

  it("falls back to a unit domain when there is nothing to scale to", () => {
    const empty = correlogram({
      band: null,
      points: [
        { lag: 1, value: null },
        { lag: 2, value: null },
      ],
    });

    const geometry = correlogramGeometry(empty, 300, 200);

    expect(geometry.domain).toBe(1);
    expect(geometry.zeroY).toBeCloseTo(100, DIGITS);
    expect(geometry.bars.every((bar) => bar.missing && bar.rect === null)).toBe(true);
  });

  it("gives every bar an accessible label", () => {
    const labels = correlogramGeometry(correlogram(), 300, 200).bars.map((bar) => bar.label);

    // El negativo usa el signo menos tipográfico (U+2212) que fija el issue para la etiqueta.
    expect(labels).toEqual(["Retardo 1: 0.500", "Retardo 2: −0.250", "Retardo 3: —"]);
  });
});

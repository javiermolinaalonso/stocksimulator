import { afterEach, describe, expect, it, vi } from "vitest";
import { SEED_LIMIT, nextSeed } from "./seed";

afterEach(() => {
  vi.restoreAllMocks();
});

describe("SEED_LIMIT", () => {
  it("keeps the range of the former dice", () => {
    expect(SEED_LIMIT).toBe(1_000_000);
  });
});

describe("nextSeed", () => {
  it.each([
    [0, 0],
    [0.5, 500_000],
    [0.9999999, 999_999],
  ])("draws from random %s without a previous seed", (random, expected) => {
    expect(nextSeed(null, () => random)).toBe(expected);
  });

  it.each([
    [500_000, 0.5, 500_001],
    [999_999, 0.9999999, 0],
    [7, 0.5, 500_000],
  ])("given previous %i and random %s returns %i", (previous, random, expected) => {
    expect(nextSeed(previous, () => random)).toBe(expected);
  });

  it("never repeats the previous seed even when random is constant", () => {
    const results: number[] = [];
    let previous: number | null = null;
    for (let i = 0; i < 10; i++) {
      const seed = nextSeed(previous, () => 0.25);
      results.push(seed);
      previous = seed;
    }

    expect(results.slice(0, 3)).toEqual([250_000, 250_001, 250_000]);
    results.forEach((seed, index) => {
      if (index > 0) {
        expect(seed).not.toBe(results[index - 1]);
      }
    });
  });

  it("returns integers inside [0, SEED_LIMIT) for any random value", () => {
    for (let k = 0; k < 1000; k++) {
      const seed = nextSeed(null, () => k / 1000);

      expect(Number.isInteger(seed)).toBe(true);
      expect(seed).toBeGreaterThanOrEqual(0);
      expect(seed).toBeLessThan(SEED_LIMIT);
    }
  });

  it("uses Math.random by default", () => {
    vi.spyOn(Math, "random").mockReturnValue(0.123456);

    expect(nextSeed(null)).toBe(123_456);
  });
});

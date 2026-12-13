import { describe, expect, it } from "vitest";
import {
  formatDate,
  formatMoney,
  formatPercent,
  formatPrice,
  formatShortDate,
  formatVolume,
  formatVolatility,
  toUtcDate,
  trendClass,
} from "./format";

describe("format", () => {
  it("formats prices with the Spanish locale", () => {
    expect(formatPrice(12345.6)).toBe("12.345,60");
    expect(formatPrice(9.5)).toBe("9,50");
  });

  it.each([
    [13452, "$13.452"],
    [-13452, "-$13.452"],
    [28005.4, "$28.005"],
    [9575, "$9575"],
    [9.5, "$10"],
    [2.5, "$3"],
    [0.5, "$1"],
    [-0.5, "-$1"],
    [-145.7, "-$146"],
    [-0.4, "$0"],
    [0.4, "$0"],
    [0, "$0"],
    [-0, "$0"],
  ])("formats %d as money %s", (value, expected) => {
    expect(formatMoney(value)).toBe(expected);
  });

  it("formats percentages with a sign and two decimals", () => {
    expect(formatPercent(1.234)).toBe("+1.23 %");
    expect(formatPercent(-2.5)).toBe("-2.50 %");
    expect(formatPercent(0)).toBe("0.00 %");
  });

  it("formats volumes in compact notation", () => {
    expect(formatVolume(1234567).replace(/\u00a0/g, " ")).toBe("1,2 M");
  });

  it("formats volatility as a percentage", () => {
    expect(formatVolatility(0.25)).toBe("25.00 %");
    expect(formatVolatility(0)).toBe("0.00 %");
  });

  it("formats ISO dates in UTC", () => {
    expect(formatDate("2024-01-15")).toBe("15 ene 2024");
    expect(formatShortDate("2024-01-15")).toBe("15 ene");
  });

  it("parses dates at UTC midnight", () => {
    expect(toUtcDate("2024-03-01").toISOString()).toBe("2024-03-01T00:00:00.000Z");
  });

  it("classifies trends by sign", () => {
    expect(trendClass(0.1)).toBe("up");
    expect(trendClass(-0.1)).toBe("down");
    expect(trendClass(0)).toBe("flat");
  });
});

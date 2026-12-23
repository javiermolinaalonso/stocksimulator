import { describe, expect, it } from "vitest";
import type { Candle } from "../api/client";
import {
  DEFAULT_HORIZON,
  FORECAST_MODELS,
  allowedCuts,
  cutLimits,
  historyShown,
  historyUpTo,
  insufficientHistoryMessage,
  moveCut,
  parseHorizon,
  resolveCut,
  type ForecastModelId,
} from "./cut";

const MINIMUMS: [ForecastModelId, number][] = [
  ["gbm", 60],
  ["gjr-garch-t", 252],
];

function isoDates(count: number): string[] {
  const start = Date.UTC(2024, 0, 1);
  return Array.from({ length: count }, (_, i) =>
    new Date(start + i * 86_400_000).toISOString().slice(0, 10),
  );
}

function candlesFor(dates: readonly string[]): Candle[] {
  return dates.map((date) => ({ date, open: 100, high: 101, low: 99, close: 100, volume: 10 }));
}

const DATES = isoDates(300);

function session(number: number): string {
  return DATES[number - 1]!;
}

describe("FORECAST_MODELS", () => {
  it("lists both models with their labels and minimum sessions", () => {
    expect(FORECAST_MODELS).toEqual([
      { id: "gbm", label: "Browniano geométrico", minSessions: 60 },
      { id: "gjr-garch-t", label: "GJR-GARCH (t de Student)", minSessions: 252 },
    ]);
  });
});

describe("allowedCuts", () => {
  it.each(MINIMUMS)("allows every session from the minimum of %s to the last", (model, min) => {
    expect(allowedCuts(DATES, model)).toEqual(DATES.slice(min - 1));
  });

  it.each(MINIMUMS)("allows no cut for %s with one session short", (model, min) => {
    expect(allowedCuts(isoDates(min - 1), model)).toEqual([]);
  });

  it.each(MINIMUMS)("allows a single cut for %s with exactly the minimum", (model, min) => {
    expect(allowedCuts(isoDates(min), model)).toEqual([session(min)]);
  });
});

describe("resolveCut", () => {
  it.each(MINIMUMS)("keeps an allowed cut for %s, including both ends", (model, min) => {
    for (const cut of [session(min), session(280), session(300)]) {
      expect(resolveCut(DATES, model, cut)).toBe(cut);
    }
  });

  it.each([null, "2030-01-01", "2000-01-01", "not-a-date"])(
    "falls back to the last session when the request is %s",
    (requested) => {
      expect(resolveCut(DATES, "gbm", requested)).toBe(session(300));
    },
  );

  it("moves a session before the model minimum to the first allowed cut", () => {
    expect(resolveCut(DATES, "gbm", session(100))).toBe(session(100));
    expect(resolveCut(DATES, "gjr-garch-t", session(100))).toBe(session(252));
  });

  it.each(MINIMUMS)("returns null for %s when no cut is allowed", (model, min) => {
    const dates = isoDates(min - 1);

    expect(resolveCut(dates, model, null)).toBeNull();
    expect(resolveCut(dates, model, dates[0]!)).toBeNull();
  });
});

const CUTS = DATES.slice(59, 63);
const [FIRST, SECOND, THIRD, LAST] = CUTS as [string, string, string, string];

describe("moveCut", () => {
  it("moves one session forward or back", () => {
    expect(moveCut(CUTS, SECOND, 1)).toBe(THIRD);
    expect(moveCut(CUTS, SECOND, -1)).toBe(FIRST);
  });

  it("stays on the cut at either end", () => {
    expect(moveCut(CUTS, FIRST, -1)).toBe(FIRST);
    expect(moveCut(CUTS, LAST, 1)).toBe(LAST);
  });
});

describe("cutLimits", () => {
  it.each([
    ["the first cut", CUTS, FIRST, false, true],
    ["a middle cut", CUTS, SECOND, true, true],
    ["the last cut", CUTS, LAST, true, false],
    ["a single cut", [FIRST], FIRST, false, false],
  ])("reports where it can move from %s", (_case, cuts, cut, canGoBack, canGoForward) => {
    expect(cutLimits(cuts, cut)).toEqual({ canGoBack, canGoForward });
  });
});

describe("historyUpTo", () => {
  const candles = candlesFor(isoDates(5));

  it("includes the cut candle and none after it", () => {
    expect(historyUpTo(candles, session(3))).toEqual(candles.slice(0, 3));
  });

  it("returns nothing when the cut is not a session", () => {
    expect(historyUpTo(candles, "2030-01-01")).toEqual([]);
  });

  it("does not modify the input", () => {
    const input = candlesFor(isoDates(5));

    historyUpTo(input, session(2));

    expect(input).toEqual(candles);
  });
});

describe("historyShown", () => {
  const candles = candlesFor(isoDates(5));

  it("keeps_only_the_history_up_to_the_requested_session", () => {
    expect(historyShown(candles, session(3))).toEqual(candles.slice(0, 3));
  });

  it("shows_everything_when_no_session_was_requested", () => {
    expect(historyShown(candles, null)).toEqual(candles);
  });

  it("shows_everything_when_the_request_is_not_a_session", () => {
    expect(historyShown(candles, "2030-01-01")).toEqual(candles);
  });
});

describe("parseHorizon", () => {
  it.each([
    ["1", 1],
    ["20", 20],
    ["60", 60],
  ])("accepts %j", (text, horizon) => {
    expect(parseHorizon(text)).toBe(horizon);
  });

  it.each(["0", "61", "1.5", "", "abc"])("rejects %j", (text) => {
    expect(parseHorizon(text)).toBeNull();
  });

  it("defaults to 20 sessions", () => {
    expect(DEFAULT_HORIZON).toBe(20);
  });
});

describe("insufficientHistoryMessage", () => {
  it.each([
    ["gbm", 60, 37],
    ["gjr-garch-t", 252, 180],
  ] as const)(
    "tells in Spanish the minimum of %s and the sessions available",
    (model, min, count) => {
      const message = insufficientHistoryMessage(model, count);

      expect(message).toMatch(/sesiones/);
      expect(message).toMatch(new RegExp(`\\b${min}\\b`));
      expect(message).toMatch(new RegExp(`\\b${count}\\b`));
    },
  );
});

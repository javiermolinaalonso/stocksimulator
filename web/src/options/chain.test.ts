import { describe, expect, it } from "vitest";
import {
  ApiError,
  type OptionChain,
  type OptionContract,
  type OptionExpiry,
  type OptionStrike,
} from "../api/client";
import { formatDate, formatPrice, formatVolume } from "../format";
import { MISSING_MESSAGE } from "../statistics/report";
import {
  GENERIC_ERROR,
  LOADING_MESSAGE,
  NETWORK_ERROR,
  NO_EXPIRIES_MESSAGE,
  NO_SESSIONS_MESSAGE,
  NO_STRIKES_MESSAGE,
  MIN_PRIOR_SESSIONS,
  atmStrike,
  chainFacts,
  chainRows,
  chainSessions,
  expiryOptions,
  insufficientHistoryMessage,
  optionsFailure,
  resolveExpiry,
  resolveSession,
  sessionOptions,
  tenorLabel,
} from "./chain";

const DATES = ["2026-01-02", "2026-01-05", "2026-01-06"];
const SIMULATION_ID = "00000000-0000-0000-0000-000000000001";
const MINUS = "−";

function sessionDates(count: number): string[] {
  const start = Date.UTC(2024, 0, 1);
  return Array.from({ length: count }, (_, i) =>
    new Date(start + i * 86_400_000).toISOString().slice(0, 10),
  );
}

const BASE_CONTRACT: OptionContract = {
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

function contract(overrides: Partial<OptionContract> = {}): OptionContract {
  return { ...BASE_CONTRACT, ...overrides };
}

function strike(k: number, call = contract(), put = contract()): OptionStrike {
  return { strike: k, call, put };
}

function expiry(
  date: string,
  tenor: OptionExpiry["tenor"],
  days: number,
  strikes: OptionStrike[],
): OptionExpiry {
  return { expiry: date, tenor, daysToExpiry: days, strikes };
}

function chain(expiries: OptionExpiry[], spot = 101, pathIndex = 0): OptionChain {
  return {
    simulationId: SIMULATION_ID,
    ticker: "ACME",
    pathIndex,
    session: "2026-01-06",
    spot,
    riskFreeRate: 0.04,
    expiries,
  };
}

const STRIKES = [95, 100, 105].map((k) => strike(k));
const Z = expiry("2026-01-06", "ZERO_DTE", 0, STRIKES);
const M = expiry("2026-01-16", "MONTHLY", 10, STRIKES);
const Q = expiry("2026-03-20", "QUARTERLY", 73, STRIKES);

describe("messages", () => {
  it("fixes the user-facing constants", () => {
    expect(LOADING_MESSAGE).toBe("Calculando la cadena de opciones…");
    expect(NO_SESSIONS_MESSAGE).toBe("Esta acción no tiene sesiones.");
    expect(NO_EXPIRIES_MESSAGE).toBe("No hay vencimientos listados en esta sesión.");
    expect(NO_STRIKES_MESSAGE).toBe("Este vencimiento no tiene strikes cotizados.");
    expect(GENERIC_ERROR).toBe("No se pudo calcular la cadena de opciones. Inténtalo de nuevo.");
    expect(NETWORK_ERROR).toBe("No se pudo conectar con el servidor. Inténtalo de nuevo.");
  });
});

describe("chainSessions", () => {
  it("requires 252 prior sessions", () => {
    expect(MIN_PRIOR_SESSIONS).toBe(252);
  });

  it("keeps only the last date when there are exactly 253", () => {
    const dates = sessionDates(253);
    expect(chainSessions(dates)).toEqual([dates[252]]);
  });

  it.each([252, 0])("returns no sessions for %i dates", (count) => {
    expect(chainSessions(sessionDates(count))).toEqual([]);
  });

  it("returns dates 252 to 299 in chronological order without mutating the input", () => {
    const dates = sessionDates(300);
    const copy = [...dates];
    expect(chainSessions(dates)).toEqual(dates.slice(252));
    expect(chainSessions(dates)).toHaveLength(48);
    expect(dates).toEqual(copy);
  });
});

describe("insufficientHistoryMessage", () => {
  it("mentions the required and available sessions in plain Spanish", () => {
    const message = insufficientHistoryMessage(4);
    expect(message).toContain("252");
    expect(message).toContain("4");
    expect(message).toMatch(/sesiones/);
    expect(message).not.toMatch(/lookback|warm-?up|candles|undefined/i);
  });
});

describe("resolveSession over eligible sessions", () => {
  const all = sessionDates(300);

  it("keeps an eligible requested session", () => {
    expect(resolveSession(chainSessions(all), all[270] ?? null)).toBe(all[270]);
  });

  it.each([0, 251])("falls back to the last eligible session for ineligible index %i", (index) => {
    expect(resolveSession(chainSessions(all), all[index] ?? null)).toBe(all[299]);
  });
});

describe("sessionOptions over eligible sessions", () => {
  it("lists the most recent first and only eligible ones", () => {
    const dates = sessionDates(255);
    const values = sessionOptions(chainSessions(dates)).map((option) => option.value);
    expect(values).toEqual([dates[254], dates[253], dates[252]]);
    expect(values).not.toContain(dates[251]);
  });
});

describe("resolveSession", () => {
  it("keeps the requested session when it exists", () => {
    expect(resolveSession(DATES, "2026-01-05")).toBe("2026-01-05");
  });

  it("defaults to the last session when nothing is requested", () => {
    expect(resolveSession(DATES, null)).toBe("2026-01-06");
  });

  it.each([
    ["a non-session day", "2026-01-03"],
    ["an out-of-range date", "2027-01-01"],
    ["an invalid value", "not-a-date"],
  ])("falls back to the last session for %s", (_name, requested) => {
    expect(resolveSession(DATES, requested)).toBe("2026-01-06");
  });

  it("returns null without sessions", () => {
    expect(resolveSession([], "2026-01-05")).toBeNull();
    expect(resolveSession([], null)).toBeNull();
  });
});

describe("sessionOptions", () => {
  it("lists the most recent session first without mutating the input", () => {
    const input = [...DATES];
    expect(sessionOptions(input)).toEqual([
      { value: "2026-01-06", label: formatDate("2026-01-06") },
      { value: "2026-01-05", label: formatDate("2026-01-05") },
      { value: "2026-01-02", label: formatDate("2026-01-02") },
    ]);
    expect(input).toEqual(DATES);
  });

  it("returns an empty list without sessions", () => {
    expect(sessionOptions([])).toEqual([]);
  });
});

describe("resolveExpiry", () => {
  it("keeps the requested expiry when it is listed", () => {
    expect(resolveExpiry(chain([Z, M, Q]), "2026-03-20")).toBe(Q);
  });

  it("defaults to the first non-0DTE expiry", () => {
    expect(resolveExpiry(chain([Z, M, Q]), null)).toBe(M);
  });

  it("falls back to the default when the requested expiry is not listed", () => {
    expect(resolveExpiry(chain([Z, M, Q]), "2026-02-20")).toBe(M);
  });

  it("falls back to the default when the requested value is invalid", () => {
    expect(resolveExpiry(chain([Z, M, Q]), "garbage")).toBe(M);
  });

  it("returns the 0DTE expiry when it is the only one", () => {
    expect(resolveExpiry(chain([Z]), null)).toBe(Z);
  });

  it("returns null without expiries", () => {
    expect(resolveExpiry(chain([]), null)).toBeNull();
    expect(resolveExpiry(chain([]), "2026-01-16")).toBeNull();
  });
});

describe("tenorLabel", () => {
  it.each([
    ["ZERO_DTE", "0DTE"],
    ["MONTHLY", "Mensual"],
    ["QUARTERLY", "Trimestral"],
  ] as const)("labels %s as %s", (tenor, label) => {
    expect(tenorLabel(tenor)).toBe(label);
  });
});

describe("expiryOptions", () => {
  it("keeps the API order and describes each expiry", () => {
    const options = expiryOptions(chain([Z, M, Q]));
    expect(options.map((option) => option.value)).toEqual([
      "2026-01-06",
      "2026-01-16",
      "2026-03-20",
    ]);
    expect(options[0]).toEqual({
      value: "2026-01-06",
      label: `${formatDate("2026-01-06")} · 0DTE · 0 d`,
    });
    expect(options[1]).toEqual({
      value: "2026-01-16",
      label: `${formatDate("2026-01-16")} · Mensual · 10 d`,
    });
  });

  it("returns an empty list without expiries", () => {
    expect(expiryOptions(chain([]))).toEqual([]);
  });
});

describe("atmStrike", () => {
  const strikes = STRIKES;

  it.each([
    [101, 100],
    [102.5, 100],
    [200, 105],
    [1, 95],
  ])("picks the closest strike for spot %s", (spot, expected) => {
    expect(atmStrike(strikes, spot)).toBe(expected);
  });

  it("breaks a tie towards the lower strike regardless of order", () => {
    expect(atmStrike([...strikes].reverse(), 102.5)).toBe(100);
  });

  it("returns the only strike for any spot", () => {
    expect(atmStrike([strike(50)], 10)).toBe(50);
    expect(atmStrike([strike(50)], 500)).toBe(50);
  });

  it("returns null without strikes", () => {
    expect(atmStrike([], 100)).toBeNull();
  });

  it.each([90, 97.5, 99, 103, 110])("minimises the distance to spot %s", (spot) => {
    const picked = atmStrike(strikes, spot);
    const best = Math.min(...strikes.map((s) => Math.abs(s.strike - spot)));
    expect(picked).not.toBeNull();
    expect(Math.abs((picked as number) - spot)).toBe(best);
  });
});

describe("chainRows", () => {
  it("returns one row per strike in API order with exactly one ATM", () => {
    const rows = chainRows(M, 101);
    expect(rows.map((row) => row.atm)).toEqual([false, true, false]);
    expect(rows.map((row) => row.label)).toEqual([95, 100, 105].map(formatPrice));
    expect(rows.map((row) => row.strike)).toEqual([95, 100, 105]);
  });

  it("marks one ATM row even on a tie", () => {
    const rows = chainRows(M, 102.5);
    expect(rows.filter((row) => row.atm)).toHaveLength(1);
    expect(rows[1]?.atm).toBe(true);
  });

  it("formats the call and put cells", () => {
    const call = contract({
      bid: 1.2345,
      ask: 1.3,
      impliedVolatility: 0.2512,
      delta: 0.5234,
      volume: 1500,
      openInterest: 12000,
    });
    const put = contract({ delta: -0.4766 });
    const [row] = chainRows(expiry("2026-01-16", "MONTHLY", 10, [strike(100, call, put)]), 100);
    expect(row?.call).toEqual({
      bid: formatPrice(1.2345),
      ask: formatPrice(1.3),
      iv: "25.12 %",
      delta: "0.523",
      volume: formatVolume(1500),
      openInterest: formatVolume(12000),
    });
    expect(row?.put.delta).toBe(`${MINUS}0.477`);
  });

  it("drops the sign when the rounded delta is zero", () => {
    const [row] = chainRows(
      expiry("2026-01-16", "MONTHLY", 10, [
        strike(100, contract({ delta: -0.0004 }), contract({ delta: -0 })),
      ]),
      100,
    );
    expect(row?.call.delta).toBe("0.000");
    expect(row?.put.delta).toBe("0.000");
  });

  it("formats zero volume", () => {
    const [row] = chainRows(
      expiry("2026-01-16", "MONTHLY", 10, [strike(100, contract({ volume: 0 }))]),
      100,
    );
    expect(row?.call.volume).toBe(formatVolume(0));
  });

  it("returns no rows for an expiry without strikes", () => {
    expect(chainRows(expiry("2026-01-16", "MONTHLY", 10, []), 100)).toEqual([]);
  });
});

describe("chainFacts", () => {
  it("lists session, spot, risk-free rate and path", () => {
    expect(chainFacts(chain([M], 101.2345))).toEqual([
      { label: "Sesión", value: formatDate("2026-01-06") },
      { label: "Spot", value: formatPrice(101.2345) },
      { label: "Tipo sin riesgo", value: "4.00 %" },
      { label: "Camino", value: "Camino 1" },
    ]);
  });

  it("numbers the path from one", () => {
    expect(chainFacts(chain([M], 101, 2)).at(-1)).toEqual({ label: "Camino", value: "Camino 3" });
  });
});

describe("optionsFailure", () => {
  it("treats a 404 as an empty state", () => {
    expect(optionsFailure(new ApiError("x", 404))).toEqual({
      kind: "empty",
      message: MISSING_MESSAGE,
    });
  });

  it.each([
    new ApiError("detalle interno", 400, "session"),
    new ApiError("x", 400),
    new ApiError("x", 400, "simulationId"),
    new ApiError("x", 500),
  ])("hides the backend detail of %o behind the generic error", (error) => {
    const failure = optionsFailure(error);
    expect(failure).toEqual({ kind: "error", message: GENERIC_ERROR });
    expect(failure.message).not.toContain("detalle interno");
  });

  it("reports network failures", () => {
    expect(optionsFailure(new TypeError("Failed to fetch"))).toEqual({
      kind: "error",
      message: NETWORK_ERROR,
    });
  });

  it.each([new Error("x"), "x"])("falls back to the generic error for %o", (error) => {
    expect(optionsFailure(error)).toEqual({ kind: "error", message: GENERIC_ERROR });
  });
});

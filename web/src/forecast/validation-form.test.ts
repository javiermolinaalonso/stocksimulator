import { describe, expect, it } from "vitest";
import type { ForecastModelId } from "./cut";
import {
  VALIDATION_DEFAULTS,
  countCuts,
  defaultPeriod,
  evaluableCuts,
  parseValidationForm,
} from "./validation-form";

const MONDAY = Date.UTC(2024, 0, 1);

function day(offset: number): string {
  return new Date(MONDAY + offset * 86_400_000).toISOString().slice(0, 10);
}

// Solo lunes a viernes, para poder poner límites del periodo en fin de semana.
function sessions(count: number): string[] {
  return Array.from({ length: count }, (_, i) => day(Math.floor(i / 5) * 7 + (i % 5)));
}

const DATES = sessions(300);

function session(number: number): string {
  return DATES[number - 1]!;
}

const GARCH: ForecastModelId = "gjr-garch-t";
const GBM: ForecastModelId = "gbm";

describe("VALIDATION_DEFAULTS", () => {
  it("defaults to GARCH, 14 sessions and the 50 and 90 percent intervals", () => {
    expect(VALIDATION_DEFAULTS).toEqual({ model: GARCH, horizon: 14, inner: 50, outer: 90 });
  });
});

describe("evaluableCuts", () => {
  it("goes_from_the_model_minimum_to_the_last_cut_with_a_full_horizon_ahead", () => {
    const cuts = evaluableCuts(DATES, GARCH, 14);

    expect(cuts).toHaveLength(35);
    expect(cuts).toEqual(DATES.slice(251, 286));
  });

  it("reaches_the_penultimate_session_with_a_horizon_of_one", () => {
    expect(evaluableCuts(DATES, GARCH, 1)).toEqual(DATES.slice(251, 299));
  });

  it("uses_the_minimum_of_the_chosen_model", () => {
    expect(evaluableCuts(DATES, GBM, 14)).toEqual(DATES.slice(59, 286));
  });

  it("returns_a_single_cut_when_only_one_has_enough_history_and_future", () => {
    expect(evaluableCuts(sessions(266), GARCH, 14)).toEqual([session(252)]);
  });

  it.each([
    ["history but not enough sessions ahead", 260],
    ["one session short of a full horizon", 265],
    ["not enough history", 200],
    ["fewer sessions than the horizon", 10],
    ["no sessions", 0],
  ])("returns_no_cut_with_%s", (_case, count) => {
    expect(evaluableCuts(sessions(count), GARCH, 14)).toEqual([]);
  });
});

describe("defaultPeriod", () => {
  it("spans_the_first_to_the_last_evaluable_session", () => {
    expect(defaultPeriod(DATES, GARCH, 14)).toEqual({ from: session(252), to: session(286) });
  });

  it("spans_the_whole_stock_when_no_session_is_evaluable", () => {
    expect(defaultPeriod(sessions(260), GARCH, 14)).toEqual({
      from: session(1),
      to: session(260),
    });
  });

  it("returns_null_without_sessions", () => {
    expect(defaultPeriod([], GARCH, 14)).toBeNull();
  });
});

describe("countCuts", () => {
  function count(from: string, to: string, model = GARCH, horizon = 14): number {
    return countCuts(DATES, { from, to, model, horizon, inner: 50, outer: 90 });
  }

  it("includes_both_limits_of_the_period", () => {
    expect(count(session(260), session(269))).toBe(10);
    expect(count(session(260), session(260))).toBe(1);
  });

  it("counts_the_sessions_between_limits_that_fall_on_a_weekend", () => {
    // La sesión 261 es un lunes: el periodo va de sábado a sábado alrededor de su semana.
    expect(count(day(362), day(369))).toBe(5);
  });

  it("counts_only_the_evaluable_sessions_of_a_wider_period", () => {
    expect(count(session(1), session(300))).toBe(35);
  });

  it("depends_on_the_model_and_the_horizon", () => {
    expect(count(session(1), session(300), GBM, 14)).toBe(227);
    expect(count(session(1), session(300), GARCH, 1)).toBe(48);
  });

  it.each([
    ["before the history", "2000-01-01", "2000-12-31"],
    ["after the history", "2030-01-01", "2030-12-31"],
    ["before the first evaluable session", session(1), session(251)],
    ["after the last evaluable session", session(287), session(300)],
  ])("returns_zero_for_a_period_%s", (_case, from, to) => {
    expect(count(from, to)).toBe(0);
  });
});

describe("parseValidationForm", () => {
  const VALID = {
    from: "2024-01-02",
    to: "2024-12-31",
    model: GARCH,
    horizon: "14",
    inner: "50",
    outer: "90",
  };

  const DATE_MESSAGE = /fecha|desde|hasta/i;
  const HORIZON_MESSAGE = /plazo|sesi[oó]n/i;
  const INTERVAL_MESSAGE = /interval|interior|exterior|porcentaje|entero/i;

  function errorsFor(changes: Partial<typeof VALID>): Record<string, string | undefined> {
    const result = parseValidationForm({ ...VALID, ...changes });
    if (result.ok) {
      throw new Error("expected the form to be rejected");
    }
    return { ...result.errors };
  }

  function expectOnly(changes: Partial<typeof VALID>, field: string, text: RegExp): void {
    const errors = errorsFor(changes);

    expect(Object.keys(errors)).toEqual([field]);
    expect(errors[field]).toMatch(text);
  }

  it("returns_the_converted_values_of_valid_fields", () => {
    expect(parseValidationForm(VALID)).toEqual({
      ok: true,
      values: {
        from: "2024-01-02",
        to: "2024-12-31",
        model: GARCH,
        horizon: 14,
        inner: 50,
        outer: 90,
      },
    });
  });

  it.each([
    { model: GBM },
    { from: "2024-06-03", to: "2024-06-03" },
    { horizon: "1" },
    { horizon: "60" },
    { inner: "1", outer: "2" },
    { inner: "98", outer: "99" },
  ])("accepts_the_limit_values_%o", (changes) => {
    expect(parseValidationForm({ ...VALID, ...changes }).ok).toBe(true);
  });

  it("accepts_a_period_without_evaluable_sessions", () => {
    expect(parseValidationForm({ ...VALID, from: "2000-01-01", to: "2000-01-02" }).ok).toBe(true);
  });

  it.each(["from", "to"] as const)("rejects_an_empty_%s_date", (field) => {
    expectOnly({ [field]: "" }, field, DATE_MESSAGE);
  });

  it("rejects_a_start_date_after_the_end_date", () => {
    expectOnly({ from: "2025-01-01" }, "from", DATE_MESSAGE);
  });

  it.each(["", "1.5", "0", "61"])("rejects_the_horizon_%j", (horizon) => {
    expectOnly({ horizon }, "horizon", HORIZON_MESSAGE);
  });

  it.each(["", "50.5", "0", "100"])("rejects_the_inner_interval_%j", (inner) => {
    expectOnly({ inner }, "inner", INTERVAL_MESSAGE);
  });

  it.each(["", "90.5", "0", "100"])("rejects_the_outer_interval_%j", (outer) => {
    expectOnly({ outer }, "outer", INTERVAL_MESSAGE);
  });

  it.each([
    ["equal to", "90"],
    ["above", "95"],
  ])("rejects_an_inner_interval_%s_the_outer_one", (_case, inner) => {
    const errors = errorsFor({ inner });
    const fields = Object.keys(errors);

    expect(fields.length).toBeGreaterThan(0);
    expect(fields.filter((field) => field !== "inner" && field !== "outer")).toEqual([]);
    expect(Object.values(errors).join(" ")).toMatch(INTERVAL_MESSAGE);
  });

  it("reports_every_invalid_field_at_once", () => {
    const errors = errorsFor({ from: "", to: "", horizon: "0", inner: "", outer: "100" });

    expect(Object.keys(errors).sort()).toEqual(["from", "horizon", "inner", "outer", "to"]);
  });
});

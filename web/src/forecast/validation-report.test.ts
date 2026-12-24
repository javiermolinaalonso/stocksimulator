import { afterEach, describe, expect, it, vi } from "vitest";
import {
  ApiError,
  getForecastValidation,
  type RangeDay,
  type RangeSummary,
  type RangeValidation,
} from "../api/client";
import { forecastFailure } from "./report";
import {
  coverageRows,
  csvFileName,
  exclusionText,
  groupRows,
  missRows,
  sortedMisses,
  toCsv,
  touchText,
  widthRows,
} from "./validation-report";

const STOCK_ID = "00000000-0000-0000-0000-000000000001";
const QUERY = {
  from: "2020-01-02",
  to: "2024-12-31",
  model: "gjr-garch-t",
  horizon: 14,
  inner: 50,
  outer: 90,
};
const INTERVALS = { inner: 50, outer: 90 };

const CSV_HEADER =
  "fecha_corte,fecha_vencimiento,cierre_corte,interior_inferior,interior_superior," +
  "exterior_inferior,exterior_superior,cierre_final,minimo,maximo,resultado,fallo_pct," +
  "toco_fuera,volatilidad_20_sesiones_pct";

function summary(overrides: Partial<RangeSummary> = {}): RangeSummary {
  return {
    cases: 1244,
    independentWindows: 89,
    insideInner: { count: 640, percent: 51.45, expectedPercent: 50 },
    outerOnly: { count: 490, percent: 39.39, expectedPercent: 40 },
    below: { count: 70, percent: 5.63, expectedPercent: 5 },
    above: { count: 44, percent: 3.54, expectedPercent: 5 },
    missesBelow: {
      count: 70,
      medianPercent: 1.2,
      p90Percent: 4.8,
      maxPercent: 11.3,
      over1: 40,
      over3: 15,
      over5: 6,
    },
    missesAbove: {
      count: 44,
      medianPercent: 0.8,
      p90Percent: 2.9,
      maxPercent: 5.1,
      over1: 18,
      over3: 4,
      over5: 1,
    },
    touches: { count: 190, percent: 15.27, below: 110, above: 82 },
    innerWidth: { downPercent: 1.6, upPercent: 2.3 },
    outerWidth: { downPercent: 5.1, upPercent: 5.25 },
    ...overrides,
  };
}

function day(overrides: Partial<RangeDay> = {}): RangeDay {
  return {
    date: "2020-01-02",
    expiry: "2020-01-23",
    close: 100,
    innerLower: 98.4,
    innerUpper: 102.3,
    outerLower: 94.9,
    outerUpper: 105.2,
    finalClose: 101.2345,
    lowest: 97.5,
    highest: 103,
    position: "INSIDE_INNER",
    missPercent: null,
    touched: false,
    recentVolatilityPercent: 9.8,
    ...overrides,
  };
}

function miss(date: string, position: "BELOW" | "ABOVE", missPercent: number): RangeDay {
  return day({ date, position, missPercent, touched: true });
}

function validation(overrides: Partial<RangeValidation> = {}): RangeValidation {
  return {
    simulationId: STOCK_ID,
    ticker: "SPY",
    pathIndex: 0,
    ...QUERY,
    evaluated: 1244,
    excluded: { insufficientHistory: 0, insufficientFuture: 14, estimationFailed: 0 },
    summary: summary(),
    byYear: [],
    byVolatility: [],
    days: [day()],
    ...overrides,
  };
}

describe("getForecastValidation", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  function stubFetch(status: number, body: unknown) {
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(new Response(JSON.stringify(body), { status })),
    );
    vi.stubGlobal("fetch", fetchMock);
    return fetchMock;
  }

  it("requests_the_period_model_horizon_and_intervals_of_the_path", async () => {
    const fetchMock = stubFetch(200, validation());

    await getForecastValidation(STOCK_ID, 3, {
      ...QUERY,
      model: "gbm",
      horizon: 20,
      inner: 60,
      outer: 80,
    });

    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls[0]?.[0]).toBe(
      `/api/v1/simulations/${STOCK_ID}/paths/3/forecast/validation` +
        "?from=2020-01-02&to=2024-12-31&model=gbm&horizon=20&inner=60&outer=80",
    );
  });

  it("encodes_the_stock_id_and_the_query_values", async () => {
    const fetchMock = stubFetch(200, validation());

    await getForecastValidation("a b/c", 0, { ...QUERY, from: "x&y" });

    expect(fetchMock.mock.calls[0]?.[0]).toBe(
      "/api/v1/simulations/a%20b%2Fc/paths/0/forecast/validation" +
        "?from=x%26y&to=2024-12-31&model=gjr-garch-t&horizon=14&inner=50&outer=90",
    );
  });

  it("returns_the_validation_of_the_response_body", async () => {
    const body = validation();
    stubFetch(200, body);

    await expect(getForecastValidation(STOCK_ID, 0, QUERY)).resolves.toEqual(body);
  });

  it("rejects_a_period_without_evaluable_days_with_the_server_explanation", async () => {
    const detail = "No hay ningún día del periodo que se pueda evaluar";
    stubFetch(400, { status: 400, detail, parameter: "from" });

    const error: unknown = await getForecastValidation(STOCK_ID, 0, QUERY).catch(
      (reason: unknown) => reason,
    );

    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({ status: 400, parameter: "from" });
    expect(forecastFailure(error)).toEqual({ kind: "error", message: detail });
  });
});

describe("coverageRows", () => {
  it("gives_count_percent_and_expected_percent_of_the_four_outcomes", () => {
    expect(coverageRows(summary(), INTERVALS)).toEqual([
      { label: "Dentro del 50 %", count: "640", percent: "51.45 %", expected: "50.00 %" },
      { label: "Solo dentro del 90 %", count: "490", percent: "39.39 %", expected: "40.00 %" },
      { label: "Fallo por abajo", count: "70", percent: "5.63 %", expected: "5.00 %" },
      { label: "Fallo por arriba", count: "44", percent: "3.54 %", expected: "5.00 %" },
    ]);
  });

  it("names_the_rows_after_the_requested_intervals", () => {
    const labels = coverageRows(summary(), { inner: 60, outer: 80 }).map((row) => row.label);

    expect(labels).toEqual([
      "Dentro del 60 %",
      "Solo dentro del 80 %",
      "Fallo por abajo",
      "Fallo por arriba",
    ]);
  });
});

describe("missRows", () => {
  it("gives_the_miss_sizes_of_each_side", () => {
    expect(missRows(summary())).toEqual([
      {
        label: "Por abajo",
        count: "70",
        median: "1.20 %",
        p90: "4.80 %",
        max: "11.30 %",
        over1: "40",
        over3: "15",
        over5: "6",
      },
      {
        label: "Por arriba",
        count: "44",
        median: "0.80 %",
        p90: "2.90 %",
        max: "5.10 %",
        over1: "18",
        over3: "4",
        over5: "1",
      },
    ]);
  });

  it("shows_dashes_and_zeros_for_a_side_without_misses", () => {
    const none = {
      count: 0,
      medianPercent: null,
      p90Percent: null,
      maxPercent: null,
      over1: 0,
      over3: 0,
      over5: 0,
    };

    expect(missRows(summary({ missesAbove: none }))[1]).toEqual({
      label: "Por arriba",
      count: "0",
      median: "—",
      p90: "—",
      max: "—",
      over1: "0",
      over3: "0",
      over5: "0",
    });
  });
});

describe("touchText", () => {
  it.each([
    [
      { count: 190, percent: 15.27, below: 110, above: 82 },
      "190 veces (15.27 %): 110 por abajo y 82 por arriba",
    ],
    [{ count: 1, percent: 0.08, below: 1, above: 0 }, "1 vez (0.08 %): 1 por abajo y 0 por arriba"],
    [{ count: 0, percent: 0, below: 0, above: 0 }, "0 veces (0.00 %): 0 por abajo y 0 por arriba"],
  ])("describes_the_touches_%o", (touches, text) => {
    expect(touchText(touches)).toBe(text);
  });
});

describe("widthRows", () => {
  it("gives_the_typical_width_down_and_up_of_both_bands", () => {
    expect(widthRows(summary(), { inner: 60, outer: 80 })).toEqual([
      { label: "Banda del 60 %", down: "1.60 %", up: "2.30 %" },
      { label: "Banda del 80 %", down: "5.10 %", up: "5.25 %" },
    ]);
  });
});

describe("groupRows", () => {
  const smaller = summary({
    cases: 250,
    independentWindows: 17,
    insideInner: { count: 120, percent: 48, expectedPercent: 50 },
    outerOnly: { count: 105, percent: 42, expectedPercent: 40 },
    below: { count: 15, percent: 6, expectedPercent: 5 },
    above: { count: 10, percent: 4, expectedPercent: 5 },
    touches: { count: 30, percent: 12, below: 20, above: 10 },
  });
  const smallerCells = {
    cases: "250",
    independentWindows: "17",
    insideInner: "48.00 %",
    outerOnly: "42.00 %",
    below: "6.00 %",
    above: "4.00 %",
    touched: "12.00 %",
  };
  const totalCells = {
    cases: "1244",
    independentWindows: "89",
    insideInner: "51.45 %",
    outerOnly: "39.39 %",
    below: "5.63 %",
    above: "3.54 %",
    touched: "15.27 %",
  };

  it("gives_one_row_per_year", () => {
    const report = validation({
      byYear: [
        { year: 2020, summary: smaller },
        { year: 2021, summary: summary() },
      ],
    });

    expect(groupRows(report).years).toEqual([
      { label: "2020", range: null, ...smallerCells },
      { label: "2021", range: null, ...totalCells },
    ]);
  });

  it("names_each_volatility_level_and_gives_its_volatility_range", () => {
    const report = validation({
      byVolatility: [
        { level: "CALM", lowestPercent: 5.1, highestPercent: 10.4, summary: smaller },
        { level: "NORMAL", lowestPercent: 10.41, highestPercent: 16, summary: summary() },
        { level: "AGITATED", lowestPercent: 16.2, highestPercent: 80.55, summary: smaller },
      ],
    });

    expect(groupRows(report).volatility).toEqual([
      { label: "Calma", range: "5.10 % – 10.40 %", ...smallerCells },
      { label: "Normal", range: "10.41 % – 16.00 %", ...totalCells },
      { label: "Agitado", range: "16.20 % – 80.55 %", ...smallerCells },
    ]);
  });

  it("does_not_add_the_levels_the_server_omits", () => {
    const report = validation({
      byVolatility: [
        { level: "AGITATED", lowestPercent: 16.2, highestPercent: 80.55, summary: smaller },
      ],
    });

    expect(groupRows(report).volatility.map((row) => row.label)).toEqual(["Agitado"]);
  });
});

describe("sortedMisses", () => {
  const inside = day({ date: "2020-01-02" });
  const outerOnly = day({ date: "2020-01-03", position: "OUTER_ONLY" });
  const small = miss("2020-01-06", "BELOW", 0.4);
  const tiedLater = miss("2020-01-09", "BELOW", 2.5);
  const tiedEarlier = miss("2020-01-07", "ABOVE", 2.5);
  const largest = miss("2020-01-08", "ABOVE", 11.3);
  const days = [inside, outerOnly, small, tiedLater, largest, tiedEarlier];

  it("keeps_only_the_misses_from_largest_to_smallest_with_ties_by_date", () => {
    expect(sortedMisses(days)).toEqual([largest, tiedEarlier, tiedLater, small]);
  });

  it("does_not_alter_the_received_days", () => {
    const received = [...days];

    sortedMisses(received);

    expect(received).toEqual(days);
  });

  it("is_empty_without_misses", () => {
    expect(sortedMisses([inside, outerOnly])).toEqual([]);
  });
});

describe("exclusionText", () => {
  it.each([
    [[3, 0, 0], "Excluidos: 3 días sin histórico suficiente."],
    [[0, 14, 0], "Excluidos: 14 días sin sesiones posteriores para comprobar."],
    [[0, 0, 1], "Excluidos: 1 día con una estimación que no converge."],
    [
      [1, 14, 0],
      "Excluidos: 1 día sin histórico suficiente y 14 días sin sesiones posteriores para comprobar.",
    ],
    [
      [2, 1, 5],
      "Excluidos: 2 días sin histórico suficiente, 1 día sin sesiones posteriores para comprobar " +
        "y 5 días con una estimación que no converge.",
    ],
  ] as const)("mentions_only_the_reasons_with_excluded_days_%j", (counts, text) => {
    const [insufficientHistory, insufficientFuture, estimationFailed] = counts;

    expect(exclusionText({ insufficientHistory, insufficientFuture, estimationFailed })).toBe(text);
  });

  it("returns_null_without_exclusions", () => {
    expect(
      exclusionText({ insufficientHistory: 0, insufficientFuture: 0, estimationFailed: 0 }),
    ).toBeNull();
  });
});

describe("toCsv", () => {
  it("writes_the_header_and_every_evaluated_day_with_a_final_newline", () => {
    const days = [
      day(),
      day({ date: "2020-01-03", position: "OUTER_ONLY", touched: true }),
      miss("2020-01-06", "BELOW", 0.9),
      miss("2020-01-07", "ABOVE", 12.5),
    ];
    const prices = "2020-01-23,100,98.4,102.3,94.9,105.2,101.2345,97.5,103";

    expect(toCsv(days)).toBe(
      [
        CSV_HEADER,
        `2020-01-02,${prices},dentro_interior,,no,9.8`,
        `2020-01-03,${prices},solo_exterior,,si,9.8`,
        `2020-01-06,${prices},fallo_abajo,0.9,si,9.8`,
        `2020-01-07,${prices},fallo_arriba,12.5,si,9.8`,
        "",
      ].join("\n"),
    );
  });

  it("orders_the_rows_by_date_without_altering_the_received_days", () => {
    const days = [
      day({ date: "2021-01-04" }),
      day({ date: "2020-01-02" }),
      day({ date: "2020-12-31" }),
    ];
    const received = [...days];

    const dates = toCsv(days)
      .trimEnd()
      .split("\n")
      .slice(1)
      .map((row) => row.split(",")[0]);

    expect(dates).toEqual(["2020-01-02", "2020-12-31", "2021-01-04"]);
    expect(days).toEqual(received);
  });
});

describe("csvFileName", () => {
  it.each([
    ["SPY", "validacion-SPY-2020-01-02-2024-12-31.csv"],
    ["BRK.B", "validacion-BRK.B-2020-01-02-2024-12-31.csv"],
    ["BRK/B", "validacion-BRK-B-2020-01-02-2024-12-31.csv"],
    ['A\\B:C*D?E"F<G>H|I', "validacion-A-B-C-D-E-F-G-H-I-2020-01-02-2024-12-31.csv"],
  ])("names_the_file_of_%s_after_the_ticker_and_period", (ticker, fileName) => {
    expect(csvFileName(validation({ ticker }))).toBe(fileName);
  });
});

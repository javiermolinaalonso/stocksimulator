import { describe, expect, it } from "vitest";
import type {
  DistributionDto,
  StrategySimulationResponse,
  StrategySimulationSummary,
} from "../api/client";
import { formatMoney } from "../format";
import {
  SUMMARY_COLUMNS,
  SUMMARY_TITLE,
  histogramBars,
  betterSide,
  kpis,
  pairSideChars,
  summaryRows,
  type Orientation,
  type Side,
  type ValuePair,
} from "./summary";

type HistogramBin = StrategySimulationResponse["histogram"][number];

function distribution(
  mean: number,
  median: number,
  p5: number,
  p95: number,
  worst: number,
  best: number,
): DistributionDto {
  return { mean, median, p5, p95, worst, best };
}

function constant(value: number): DistributionDto {
  return distribution(value, value, value, value, value, value);
}

// Resumen que produce el mapper de #27 con los cuatro escenarios de TestScenarioMetrics.
const SUMMARY: StrategySimulationSummary = {
  totalReturnPercent: distribution(6.25, 5, -4.25, 18.5, -5, 20),
  maxDrawdownPercent: distribution(6.25, 6.5, 0.75, 11.4, 12, 0),
  tradeCount: distribution(1.5, 1.5, 0.15, 2.85, 0, 3),
  winRatePercent: distribution(50, 50, 5, 95, 0, 100),
  profitablePercent: 50,
  contributedCapital: constant(10000),
  finalCapital: distribution(10625, 10500, 9575, 11850, 9500, 12000),
  profit: distribution(625, 500, -425, 1850, -500, 2000),
  dcaReturnPercent: distribution(6, 3.5, -2.25, 17.75, -3, 20),
  dcaDifference: distribution(25, 150, -595, 470, -700, 500),
  uninvestedCash: distribution(4875, 4750, 0, 9925, 0, 10000),
  beatDcaPercent: 50,
  dcaProfit: distribution(600, 350, -225, 1775, -300, 2000),
  dcaFinalCapital: distribution(10600, 10350, 9775, 11775, 9700, 12000),
  dcaMaxDrawdownPercent: distribution(8.75, 8, 4.3, 14.25, 15, 4),
  dcaTradeCount: constant(1),
  dcaWinRatePercent: distribution(75, 100, 15, 100, 0, 100),
};

function bin(
  lowerPercent: number,
  upperPercent: number,
  count: number,
  profitableCount: number,
): HistogramBin {
  return { lowerPercent, upperPercent, count, profitableCount };
}

function money(values: number[]): string[] {
  return values.map(formatMoney);
}

function repeat6<T>(value: T): T[] {
  return Array.from({ length: 6 }, () => value);
}

function pairs(strategy: string[], dca: string[], better: (Side | null)[]): ValuePair[] {
  return strategy.map((value, index) => ({
    strategy: value,
    dca: dca[index] ?? "",
    better: better[index] ?? null,
  }));
}

function rowOf(summary: StrategySimulationSummary, label: string): ValuePair[] {
  return summaryRows(summary).find((row) => row.label === label)?.values ?? [];
}

const HIGHER_WINS: (Side | null)[] = ["strategy", "strategy", "dca", "strategy", "dca", null];

describe("betterSide", () => {
  it.each<[number | null, number | null, Orientation, Side | null]>([
    [10, 5, "higher", "strategy"],
    [5, 10, "higher", "dca"],
    [5, 5, "higher", null],
    [3, 8, "lower", "strategy"],
    [8, 3, "lower", "dca"],
    [4, 4, "lower", null],
    [69, 117, "none", null],
    [null, 5, "higher", null],
    [5, null, "lower", null],
    [null, null, "higher", null],
    [0, -0, "higher", null],
  ])("compares (%s, %s) with orientation %s as %s", (strategy, dca, orientation, expected) => {
    expect(betterSide(strategy, dca, orientation)).toBe(expected);
  });
});

describe("pairSideChars", () => {
  it.each<[string, ValuePair[], number]>([
    [
      "the longest side of any pair",
      [
        { strategy: "$28.005", dca: "$152.168", better: null },
        { strategy: "69", dca: "117", better: null },
      ],
      8,
    ],
    ["no pairs", [], 0],
    ["a dash counting as one character", [{ strategy: "—", dca: "+1.00 %", better: null }], 7],
    ["the strategy side when it is longer", [{ strategy: "+12.50 %", dca: "1", better: null }], 8],
  ])("measures %s", (_name, values, expected) => {
    expect(pairSideChars(values)).toBe(expected);
  });
});

describe("SUMMARY_COLUMNS", () => {
  it("lists the six statistics in order", () => {
    expect(SUMMARY_COLUMNS).toEqual(["Media", "Mediana", "P5", "P95", "Peor", "Mejor"]);
  });
});

describe("SUMMARY_TITLE", () => {
  // CA-1
  it("exposes the summary title with the strategy / DCA legend", () => {
    expect(SUMMARY_TITLE).toBe("Resumen por métrica (Estrategia / DCA)");
  });
});

describe("summaryRows", () => {
  // CA-1
  it("lists the six paired metrics in order without suffix", () => {
    const labels = summaryRows(SUMMARY).map((row) => row.label);

    expect(labels).toEqual([
      "Rentabilidad",
      "Ganancia",
      "Capital final",
      "Máximo drawdown",
      "Nº de operaciones",
      "% ganadoras",
    ]);
    expect(labels.some((label) => label.includes("(") || label.includes("DCA"))).toBe(false);
  });

  it.each([
    [
      "Rentabilidad",
      pairs(
        ["+6.25 %", "+5.00 %", "-4.25 %", "+18.50 %", "-5.00 %", "+20.00 %"],
        ["+6.00 %", "+3.50 %", "-2.25 %", "+17.75 %", "-3.00 %", "+20.00 %"],
        HIGHER_WINS,
      ),
    ],
    [
      "Ganancia",
      pairs(
        money([625, 500, -425, 1850, -500, 2000]),
        money([600, 350, -225, 1775, -300, 2000]),
        HIGHER_WINS,
      ),
    ],
    [
      "Capital final",
      pairs(
        money([10625, 10500, 9575, 11850, 9500, 12000]),
        money([10600, 10350, 9775, 11775, 9700, 12000]),
        HIGHER_WINS,
      ),
    ],
    [
      "Máximo drawdown",
      pairs(
        ["6.25 %", "6.50 %", "0.75 %", "11.40 %", "12.00 %", "0.00 %"],
        ["8.75 %", "8.00 %", "4.30 %", "14.25 %", "15.00 %", "4.00 %"],
        repeat6("strategy"),
      ),
    ],
    ["Nº de operaciones", pairs(["2", "2", "0", "3", "0", "3"], repeat6("1"), repeat6(null))],
    [
      "% ganadoras",
      pairs(
        ["50.00 %", "50.00 %", "5.00 %", "95.00 %", "0.00 %", "100.00 %"],
        ["75.00 %", "100.00 %", "15.00 %", "100.00 %", "0.00 %", "100.00 %"],
        ["dca", "dca", "dca", "dca", null, null],
      ),
    ],
  ])("formats %s as strategy / DCA pairs in column order", (label, values) => {
    const row = summaryRows(SUMMARY).find((candidate) => candidate.label === label);

    expect(row?.values).toEqual(values);
  });

  it("puts the sign before the dollar sign on negative money amounts", () => {
    const profit = summaryRows(SUMMARY).find((row) => row.label === "Ganancia")?.values ?? [];

    expect(profit[0]).toEqual({
      strategy: formatMoney(625),
      dca: formatMoney(600),
      better: "strategy",
    });
    expect(profit[2]?.strategy.startsWith("-$")).toBe(true);
    expect(profit[2]?.dca.startsWith("-$")).toBe(true);
  });

  it.each([
    [2.5, "3"],
    [0.49, "0"],
    [0.5, "1"],
    [1.4999, "1"],
    [10, "10"],
    [12.6, "13"],
  ])("rounds trade count %s to the integer %s on both halves of the pair", (count, expected) => {
    const row = summaryRows({
      ...SUMMARY,
      tradeCount: constant(count),
      dcaTradeCount: constant(count),
    }).find((candidate) => candidate.label === "Nº de operaciones");

    expect(row?.values).toEqual(
      repeat6<ValuePair>({ strategy: expected, dca: expected, better: null }),
    );
  });

  it("win rate row shows a dash for the strategy and keeps the DCA without trades", () => {
    const rows = summaryRows({ ...SUMMARY, winRatePercent: null });

    expect(rows.find((row) => row.label === "% ganadoras")?.values).toEqual(
      pairs(
        repeat6("—"),
        ["75.00 %", "100.00 %", "15.00 %", "100.00 %", "0.00 %", "100.00 %"],
        repeat6(null),
      ),
    );
  });

  it("marks the lower drawdown as better even though the API gives it positive", () => {
    const row = rowOf(
      { ...SUMMARY, maxDrawdownPercent: constant(20), dcaMaxDrawdownPercent: constant(5) },
      "Máximo drawdown",
    );

    expect(row.map((pair) => pair.better)).toEqual(repeat6("dca"));
  });

  it("leaves the trade count without better even when the sides differ", () => {
    const row = rowOf(
      { ...SUMMARY, tradeCount: constant(69), dcaTradeCount: constant(117) },
      "Nº de operaciones",
    );

    expect(row.map((pair) => pair.better)).toEqual(repeat6(null));
  });

  // Regla de #184: se compara lo que se lee, no el número sin redondear.
  it.each([
    ["rounding to the same dollar", 100.2, 99.8, "$100"],
    ["straddling zero", -0.4, 0.4, "$0"],
  ])("gives no better side in money rows %s", (_name, strategy, dca, text) => {
    const summary = {
      ...SUMMARY,
      profit: constant(strategy),
      dcaProfit: constant(dca),
      finalCapital: constant(strategy),
      dcaFinalCapital: constant(dca),
    };

    for (const label of ["Ganancia", "Capital final"]) {
      expect(rowOf(summary, label).map((pair) => [pair.strategy, pair.dca, pair.better])).toEqual(
        repeat6([text, text, null]),
      );
    }
  });

  it("gives no better side for returns that read the same at two decimals", () => {
    const row = rowOf(
      { ...SUMMARY, totalReturnPercent: constant(1.004), dcaReturnPercent: constant(1.001) },
      "Rentabilidad",
    );

    expect(row.map((pair) => [pair.strategy, pair.dca, pair.better])).toEqual(
      repeat6(["+1.00 %", "+1.00 %", null]),
    );
  });

  it("gives no better side for drawdowns and win rates that read the same", () => {
    const summary: StrategySimulationSummary = {
      ...SUMMARY,
      maxDrawdownPercent: constant(5.001),
      dcaMaxDrawdownPercent: constant(5.004),
      winRatePercent: constant(50.004),
      dcaWinRatePercent: constant(50.001),
    };

    expect(rowOf(summary, "Máximo drawdown").map((pair) => pair.better)).toEqual(repeat6(null));
    expect(rowOf(summary, "% ganadoras").map((pair) => pair.better)).toEqual(repeat6(null));
  });

  it("still picks a side when the displayed money differs by one dollar", () => {
    const row = rowOf(
      { ...SUMMARY, profit: constant(100.4), dcaProfit: constant(101.4) },
      "Ganancia",
    );

    expect(row.map((pair) => pair.better)).toEqual(repeat6("dca"));
  });

  it("marks the win rate row without better when the strategy has no trades", () => {
    const row = rowOf({ ...SUMMARY, winRatePercent: null }, "% ganadoras");

    expect(row.map((pair) => pair.better)).toEqual(repeat6(null));
  });

  it("does not show dashes in other rows when win rate is null", () => {
    const rows = summaryRows({ ...SUMMARY, winRatePercent: null });
    const others = rows.filter((row) => row.label !== "% ganadoras");
    const dashes = others
      .flatMap((row) => row.values)
      .filter((value) => value.strategy === "—" || value.dca === "—");

    expect(others).toHaveLength(5);
    expect(dashes).toEqual([]);
  });

  it("keeps the separator out of the data", () => {
    const values = summaryRows(SUMMARY).flatMap((row) => row.values);

    expect(values.some((pair) => pair.strategy.includes("/") || pair.dca.includes("/"))).toBe(
      false,
    );
  });

  // CA-2
  it("does not show contributed, difference, uninvested cash nor separate DCA rows", () => {
    const labels = summaryRows(SUMMARY).map((row) => row.label);

    expect(labels).toHaveLength(6);
    expect(labels).not.toContain("Aportado");
    expect(labels).not.toContain("Diferencia vs DCA");
    expect(labels).not.toContain("Efectivo sin invertir");
    expect(labels).not.toContain("Rentabilidad DCA");
  });

  // CA-7: con un escenario la API devuelve todas las estadísticas iguales; la UI no las altera.
  it("repeats the single scenario value in every column", () => {
    const single: StrategySimulationSummary = {
      totalReturnPercent: constant(12.5),
      maxDrawdownPercent: constant(4.2),
      tradeCount: constant(2),
      winRatePercent: constant(100),
      profitablePercent: 100,
      contributedCapital: constant(10000),
      finalCapital: constant(11250),
      profit: constant(1250),
      dcaReturnPercent: constant(-3),
      dcaDifference: constant(1550),
      uninvestedCash: constant(0),
      beatDcaPercent: 100,
      dcaProfit: constant(-300),
      dcaFinalCapital: constant(9700),
      dcaMaxDrawdownPercent: constant(15),
      dcaTradeCount: constant(1),
      dcaWinRatePercent: constant(0),
    };

    const same = (strategy: string, dca: string, better: Side | null): ValuePair[] =>
      repeat6<ValuePair>({ strategy, dca, better });

    expect(summaryRows(single).map((row) => row.values)).toEqual([
      same("+12.50 %", "-3.00 %", "strategy"),
      same(formatMoney(1250), formatMoney(-300), "strategy"),
      same(formatMoney(11250), formatMoney(9700), "strategy"),
      same("4.20 %", "15.00 %", "strategy"),
      same("2", "1", null),
      same("100.00 %", "0.00 %", "strategy"),
    ]);
  });
});

describe("kpis", () => {
  it("shows mean return, profitable share, beat shares and mean drawdown", () => {
    expect(kpis(SUMMARY).map(({ label, value }) => ({ label, value }))).toEqual([
      { label: "Rentabilidad media", value: "+6.25 %" },
      { label: "Con beneficio", value: "50.00 %" },
      { label: "Drawdown medio", value: "6.25 %" },
      { label: "Baten al DCA", value: "50.00 %" },
    ]);
  });

  it.each([0, 37.5, 100])("shows %s as the share beating the DCA with a flat trend", (share) => {
    const kpi = kpis({ ...SUMMARY, beatDcaPercent: share }).find(
      (candidate) => candidate.label === "Baten al DCA",
    );

    expect(kpi).toEqual({ label: "Baten al DCA", value: `${share.toFixed(2)} %`, trend: "flat" });
  });

  it.each([
    [6.25, "up"],
    [-4.5, "down"],
    [0, "flat"],
  ] as const)("marks mean return %s with trend %s", (mean, trend) => {
    const summary = { ...SUMMARY, totalReturnPercent: { ...SUMMARY.totalReturnPercent, mean } };

    expect(kpis(summary)[0]?.trend).toBe(trend);
  });
});

describe("histogramBars", () => {
  const BINS = [bin(-5, 7.5, 2, 0), bin(7.5, 20, 2, 2)];

  it("formats each range with signed percent edges", () => {
    expect(histogramBars(BINS).map((bar) => bar.range)).toEqual([
      "-5.00 % a +7.50 %",
      "+7.50 % a +20.00 %",
    ]);
  });

  it("stacks loss and gain counts per bin", () => {
    expect(
      histogramBars(BINS).map(({ lossCount, gainCount }) => ({ lossCount, gainCount })),
    ).toEqual([
      { lossCount: 2, gainCount: 0 },
      { lossCount: 0, gainCount: 2 },
    ]);
  });

  it("splits a bin that crosses zero into loss and gain parts", () => {
    const [bar] = histogramBars([bin(-2, 3, 5, 3)]);

    expect(bar).toMatchObject({ lossCount: 2, gainCount: 3, heightPercent: 100 });
  });

  it.each([
    [
      [2, 2],
      [100, 100],
    ],
    [
      [1, 4],
      [25, 100],
    ],
    [
      [3, 0, 6],
      [50, 0, 100],
    ],
  ])("scales counts %j to heights %j relative to the tallest bin", (counts, heights) => {
    const bins = counts.map((count, index) => bin(index, index + 1, count, 0));

    expect(histogramBars(bins).map((bar) => bar.heightPercent)).toEqual(heights);
  });

  it.each([
    [1, "1 escenario entre -5.00 % y +7.50 %"],
    [2, "2 escenarios entre -5.00 % y +7.50 %"],
  ])("labels a bin with %i scenarios", (count, label) => {
    const [bar] = histogramBars([bin(-5, 7.5, count, 0)]);

    expect(bar?.label).toBe(label);
  });

  it("returns no bars without bins", () => {
    expect(histogramBars([])).toEqual([]);
  });
});

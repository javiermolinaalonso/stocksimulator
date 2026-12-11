import { describe, expect, it } from "vitest";
import type {
  DistributionDto,
  StrategySimulationResponse,
  StrategySimulationSummary,
} from "../api/client";
import { formatPrice } from "../format";
import { SUMMARY_COLUMNS, histogramBars, kpis, summaryRows } from "./summary";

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
  buyAndHoldReturnPercent: distribution(6, 3.5, -2.25, 17.75, -3, 20),
  excessReturnPoints: distribution(0.25, 1.5, -5.95, 4.7, -7, 5),
  maxDrawdownPercent: distribution(6.25, 6.5, 0.75, 11.4, 12, 0),
  tradeCount: distribution(1.5, 1.5, 0.15, 2.85, 0, 3),
  winRatePercent: distribution(50, 50, 5, 95, 0, 100),
  profitablePercent: 50,
  beatBuyAndHoldPercent: 50,
  contributedCapital: constant(10000),
  finalCapital: distribution(10625, 10500, 9575, 11850, 9500, 12000),
  profit: distribution(625, 500, -425, 1850, -500, 2000),
  dcaReturnPercent: distribution(6, 3.5, -2.25, 17.75, -3, 20),
  dcaDifference: distribution(25, 150, -595, 470, -700, 500),
  uninvestedCash: distribution(4875, 4750, 0, 9925, 0, 10000),
  beatDcaPercent: 50,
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
  return values.map(formatPrice);
}

function sameMoney(value: number): string[] {
  return money(Array<number>(6).fill(value));
}

const DASHES = ["—", "—", "—", "—", "—", "—"];

describe("SUMMARY_COLUMNS", () => {
  it("lists the six statistics in order", () => {
    expect(SUMMARY_COLUMNS).toEqual(["Media", "Mediana", "P5", "P95", "Peor", "Mejor"]);
  });
});

describe("summaryRows", () => {
  it("lists the twelve metrics in order", () => {
    expect(summaryRows(SUMMARY).map((row) => row.label)).toEqual([
      "Rentabilidad estrategia",
      "Buy & hold",
      "Diferencia (p. p.)",
      "Máximo drawdown",
      "Nº de operaciones",
      "% ganadoras",
      "Aportado",
      "Capital final",
      "Ganancia",
      "Rentabilidad DCA",
      "Diferencia vs DCA",
      "Efectivo sin invertir",
    ]);
  });

  it.each([
    [
      "Rentabilidad estrategia",
      ["+6.25 %", "+5.00 %", "-4.25 %", "+18.50 %", "-5.00 %", "+20.00 %"],
    ],
    ["Buy & hold", ["+6.00 %", "+3.50 %", "-2.25 %", "+17.75 %", "-3.00 %", "+20.00 %"]],
    [
      "Diferencia (p. p.)",
      ["+0.25 p. p.", "+1.50 p. p.", "-5.95 p. p.", "+4.70 p. p.", "-7.00 p. p.", "+5.00 p. p."],
    ],
    ["Máximo drawdown", ["6.25 %", "6.50 %", "0.75 %", "11.40 %", "12.00 %", "0.00 %"]],
    ["Nº de operaciones", ["1.50", "1.50", "0.15", "2.85", "0", "3"]],
    ["% ganadoras", ["50.00 %", "50.00 %", "5.00 %", "95.00 %", "0.00 %", "100.00 %"]],
    ["Aportado", sameMoney(10000)],
    ["Capital final", money([10625, 10500, 9575, 11850, 9500, 12000])],
    ["Ganancia", money([625, 500, -425, 1850, -500, 2000])],
    ["Rentabilidad DCA", ["+6.00 %", "+3.50 %", "-2.25 %", "+17.75 %", "-3.00 %", "+20.00 %"]],
    ["Diferencia vs DCA", money([25, 150, -595, 470, -700, 500])],
    ["Efectivo sin invertir", money([4875, 4750, 0, 9925, 0, 10000])],
  ])("formats %s in column order", (label, values) => {
    const row = summaryRows(SUMMARY).find((candidate) => candidate.label === label);

    expect(row?.values).toEqual(values);
  });

  it("win rate row shows dashes without trades", () => {
    const rows = summaryRows({ ...SUMMARY, winRatePercent: null });

    expect(rows.find((row) => row.label === "% ganadoras")?.values).toEqual(DASHES);
  });

  it("does not show dashes in other rows when win rate is null", () => {
    const rows = summaryRows({ ...SUMMARY, winRatePercent: null });

    expect(
      rows.filter((row) => row.label !== "% ganadoras").map((row) => row.values),
    ).not.toContainEqual(DASHES);
  });

  // CA-7: con un escenario la API devuelve todas las estadísticas iguales; la UI no las altera.
  it("repeats the single scenario value in every column", () => {
    const single: StrategySimulationSummary = {
      totalReturnPercent: constant(12.5),
      buyAndHoldReturnPercent: constant(-3),
      excessReturnPoints: constant(15.5),
      maxDrawdownPercent: constant(4.2),
      tradeCount: constant(2),
      winRatePercent: constant(100),
      profitablePercent: 100,
      beatBuyAndHoldPercent: 100,
      contributedCapital: constant(10000),
      finalCapital: constant(11250),
      profit: constant(1250),
      dcaReturnPercent: constant(-3),
      dcaDifference: constant(1550),
      uninvestedCash: constant(0),
      beatDcaPercent: 100,
    };

    expect(summaryRows(single).map((row) => row.values)).toEqual([
      Array(6).fill("+12.50 %"),
      Array(6).fill("-3.00 %"),
      Array(6).fill("+15.50 p. p."),
      Array(6).fill("4.20 %"),
      Array(6).fill("2"),
      Array(6).fill("100.00 %"),
      sameMoney(10000),
      sameMoney(11250),
      sameMoney(1250),
      Array(6).fill("-3.00 %"),
      sameMoney(1550),
      sameMoney(0),
    ]);
  });
});

describe("kpis", () => {
  it("shows mean return, profitable share, beat shares and mean drawdown", () => {
    expect(kpis(SUMMARY).map(({ label, value }) => ({ label, value }))).toEqual([
      { label: "Rentabilidad media", value: "+6.25 %" },
      { label: "Con beneficio", value: "50.00 %" },
      { label: "Baten al buy & hold", value: "50.00 %" },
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

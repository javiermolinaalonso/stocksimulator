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
  return values.map(formatPrice);
}

function pairs(strategy: string[], dca: string[]): string[] {
  return strategy.map((value, index) => `${value} / ${dca[index]}`);
}

const SUFFIX = "(estrategia / DCA)";

function labelOf(base: string): string {
  return `${base} ${SUFFIX}`;
}

describe("SUMMARY_COLUMNS", () => {
  it("lists the six statistics in order", () => {
    expect(SUMMARY_COLUMNS).toEqual(["Media", "Mediana", "P5", "P95", "Peor", "Mejor"]);
  });
});

describe("summaryRows", () => {
  it("lists the six paired metrics in order", () => {
    expect(summaryRows(SUMMARY).map((row) => row.label)).toEqual(
      [
        "Rentabilidad",
        "Ganancia",
        "Capital final",
        "Máximo drawdown",
        "Nº de operaciones",
        "% ganadoras",
      ].map(labelOf),
    );
  });

  it.each([
    [
      "Rentabilidad",
      [
        "+6.25 % / +6.00 %",
        "+5.00 % / +3.50 %",
        "-4.25 % / -2.25 %",
        "+18.50 % / +17.75 %",
        "-5.00 % / -3.00 %",
        "+20.00 % / +20.00 %",
      ],
    ],
    [
      "Ganancia",
      pairs(money([625, 500, -425, 1850, -500, 2000]), money([600, 350, -225, 1775, -300, 2000])),
    ],
    [
      "Capital final",
      pairs(
        money([10625, 10500, 9575, 11850, 9500, 12000]),
        money([10600, 10350, 9775, 11775, 9700, 12000]),
      ),
    ],
    [
      "Máximo drawdown",
      [
        "6.25 % / 8.75 %",
        "6.50 % / 8.00 %",
        "0.75 % / 4.30 %",
        "11.40 % / 14.25 %",
        "12.00 % / 15.00 %",
        "0.00 % / 4.00 %",
      ],
    ],
    ["Nº de operaciones", ["1.50 / 1", "1.50 / 1", "0.15 / 1", "2.85 / 1", "0 / 1", "3 / 1"]],
    [
      "% ganadoras",
      [
        "50.00 % / 75.00 %",
        "50.00 % / 100.00 %",
        "5.00 % / 15.00 %",
        "95.00 % / 100.00 %",
        "0.00 % / 0.00 %",
        "100.00 % / 100.00 %",
      ],
    ],
  ])("formats %s as strategy / DCA in column order", (base, values) => {
    const row = summaryRows(SUMMARY).find((candidate) => candidate.label === labelOf(base));

    expect(row?.values).toEqual(values);
  });

  it("win rate row shows a dash for the strategy and keeps the DCA without trades", () => {
    const rows = summaryRows({ ...SUMMARY, winRatePercent: null });

    expect(rows.find((row) => row.label === labelOf("% ganadoras"))?.values).toEqual([
      "— / 75.00 %",
      "— / 100.00 %",
      "— / 15.00 %",
      "— / 100.00 %",
      "— / 0.00 %",
      "— / 100.00 %",
    ]);
  });

  it("does not show dashes in other rows when win rate is null", () => {
    const rows = summaryRows({ ...SUMMARY, winRatePercent: null });
    const others = rows.filter((row) => row.label !== labelOf("% ganadoras"));

    expect(others).toHaveLength(5);
    expect(others.flatMap((row) => row.values).filter((value) => value.includes("—"))).toEqual([]);
  });

  // CA-2
  it("does not show contributed, difference, uninvested cash nor separate DCA rows", () => {
    const labels = summaryRows(SUMMARY).map((row) => row.label);

    expect(labels).toHaveLength(6);
    expect(labels).not.toContain("Aportado");
    expect(labels).not.toContain("Diferencia vs DCA");
    expect(labels).not.toContain("Efectivo sin invertir");
    expect(labels).not.toContain("Rentabilidad DCA");
    expect(labels.every((label) => label.endsWith(SUFFIX))).toBe(true);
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

    expect(summaryRows(single).map((row) => row.values)).toEqual([
      Array(6).fill("+12.50 % / -3.00 %"),
      Array(6).fill(`${formatPrice(1250)} / ${formatPrice(-300)}`),
      Array(6).fill(`${formatPrice(11250)} / ${formatPrice(9700)}`),
      Array(6).fill("4.20 % / 15.00 %"),
      Array(6).fill("2 / 1"),
      Array(6).fill("100.00 % / 0.00 %"),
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

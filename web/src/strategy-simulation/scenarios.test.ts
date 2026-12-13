import { describe, expect, it } from "vitest";
import type { StrategySimulationResponse } from "../api/client";
import {
  INITIAL_SORT,
  SCENARIO_COLUMNS,
  type ScenarioColumn,
  type SortState,
  nextSort,
  scenarioRow,
  sortScenarios,
} from "./scenarios";

type Scenario = StrategySimulationResponse["scenarios"][number];

interface ScenarioValues {
  finalPrice: number;
  totalReturn: number;
  dca: number;
  trades: number;
  winRate: number | null;
  maxDrawdown: number;
}

function scenario(index: number, values: ScenarioValues): Scenario {
  const { finalPrice, totalReturn, dca, trades, winRate, maxDrawdown } = values;
  return {
    index,
    seed: 42 + index,
    finalPrice,
    metrics: {
      initialCapital: 10000,
      finalCapital: 10000 * (1 + totalReturn / 100),
      totalReturnPercent: totalReturn,
      tradeCount: trades,
      winningTrades: winRate === null ? 0 : Math.round((trades * winRate) / 100),
      winRatePercent: winRate,
      maxDrawdownPercent: maxDrawdown,
      contributedCapital: 10000,
      profit: 10000 * (totalReturn / 100),
      uninvestedCash: 0,
      dcaFinalCapital: 10000 * (1 + dca / 100),
      dcaReturnPercent: dca,
      dcaDifference: 10000 * ((totalReturn - dca) / 100),
      dcaMaxDrawdownPercent: 0,
      dcaTradeCount: 1,
      dcaWinningTrades: dca > 0 ? 1 : 0,
      dcaWinRatePercent: dca > 0 ? 100 : 0,
    },
  };
}

// Cada columna ordena los cuatro escenarios de forma distinta, salvo nº y semilla, que van juntos.
const FIXTURE: readonly Scenario[] = [
  scenario(0, {
    finalPrice: 110,
    totalReturn: 10,
    dca: 8,
    trades: 2,
    winRate: 50,
    maxDrawdown: 7,
  }),
  scenario(1, {
    finalPrice: 95,
    totalReturn: -5,
    dca: 12,
    trades: 1,
    winRate: 0,
    maxDrawdown: 3,
  }),
  scenario(2, {
    finalPrice: 123.4568,
    totalReturn: 0,
    dca: -3,
    trades: 0,
    winRate: null,
    maxDrawdown: 0,
  }),
  scenario(3, {
    finalPrice: 90,
    totalReturn: 20,
    dca: 1,
    trades: 3,
    winRate: 100,
    maxDrawdown: 5,
  }),
];

function indices(scenarios: readonly Scenario[]): number[] {
  return scenarios.map((candidate) => candidate.index);
}

function sortedIndices(
  column: ScenarioColumn,
  direction: SortState["direction"],
  scenarios: readonly Scenario[] = FIXTURE,
): number[] {
  return indices(sortScenarios(scenarios, { column, direction }));
}

function valuesOf(source: Scenario | undefined): ScenarioValues {
  const { metrics, finalPrice } = source as Scenario;
  return {
    finalPrice,
    totalReturn: metrics.totalReturnPercent,
    dca: metrics.dcaReturnPercent,
    trades: metrics.tradeCount,
    winRate: metrics.winRatePercent,
    maxDrawdown: metrics.maxDrawdownPercent,
  };
}

function withReturn(source: Scenario, totalReturnPercent: number): Scenario {
  return { ...source, metrics: { ...source.metrics, totalReturnPercent } };
}

describe("SCENARIO_COLUMNS", () => {
  it("lists the seven columns in order", () => {
    expect(SCENARIO_COLUMNS.map((column) => column.id)).toEqual([
      "scenario",
      "seed",
      "finalPrice",
      "totalReturn",
      "trades",
      "winRate",
      "maxDrawdown",
    ]);
  });

  it("labels the return column with the strategy / DCA pair", () => {
    const labels = SCENARIO_COLUMNS.map((column) => column.label);

    expect(labels).toEqual([
      "Escenario",
      "Semilla",
      "Precio final",
      "Rentabilidad (estrategia / DCA)",
      "Operaciones",
      "% ganadoras",
      "Drawdown",
    ]);
  });

  it("gives every column a visible label", () => {
    for (const column of SCENARIO_COLUMNS) {
      expect(column.label.trim()).not.toBe("");
    }
  });
});

describe("INITIAL_SORT", () => {
  it("sorts by scenario ascending", () => {
    expect(INITIAL_SORT).toEqual({ column: "scenario", direction: "asc" });
  });

  it("keeps the fixture in scenario order", () => {
    expect(indices(sortScenarios(FIXTURE, INITIAL_SORT))).toEqual([0, 1, 2, 3]);
  });

  it("restores scenario order from a shuffled input", () => {
    const shuffled = [FIXTURE[2], FIXTURE[0], FIXTURE[3], FIXTURE[1]] as Scenario[];

    expect(indices(sortScenarios(shuffled, INITIAL_SORT))).toEqual([0, 1, 2, 3]);
  });
});

describe("nextSort", () => {
  it.each<[SortState, ScenarioColumn, SortState]>([
    [
      { column: "scenario", direction: "asc" },
      "scenario",
      { column: "scenario", direction: "desc" },
    ],
    [
      { column: "scenario", direction: "desc" },
      "scenario",
      { column: "scenario", direction: "asc" },
    ],
    [
      { column: "scenario", direction: "desc" },
      "totalReturn",
      { column: "totalReturn", direction: "asc" },
    ],
    [
      { column: "totalReturn", direction: "asc" },
      "totalReturn",
      { column: "totalReturn", direction: "desc" },
    ],
    [
      { column: "winRate", direction: "asc" },
      "maxDrawdown",
      { column: "maxDrawdown", direction: "asc" },
    ],
  ])("from %j clicking %s gives %j", (current, column, expected) => {
    expect(nextSort(current, column)).toEqual(expected);
  });

  it("does not mutate the current state", () => {
    const current: SortState = { column: "seed", direction: "asc" };

    nextSort(current, "seed");

    expect(current).toEqual({ column: "seed", direction: "asc" });
  });
});

describe("sortScenarios", () => {
  it("sorts by strategy return", () => {
    expect(sortedIndices("totalReturn", "asc")).toEqual([1, 2, 0, 3]);
    expect(sortedIndices("totalReturn", "desc")).toEqual([3, 0, 2, 1]);
  });

  it("sorts by strategy return when the DCA order is the opposite", () => {
    const first = scenario(0, { ...valuesOf(FIXTURE[0]), totalReturn: 1, dca: 50 });
    const second = scenario(1, { ...valuesOf(FIXTURE[1]), totalReturn: 2, dca: -50 });

    expect(sortedIndices("totalReturn", "asc", [second, first])).toEqual([0, 1]);
    expect(sortedIndices("totalReturn", "desc", [first, second])).toEqual([1, 0]);
  });

  it.each<[ScenarioColumn, number[]]>([
    ["scenario", [0, 1, 2, 3]],
    ["seed", [0, 1, 2, 3]],
    ["finalPrice", [3, 1, 0, 2]],
    ["totalReturn", [1, 2, 0, 3]],
    ["trades", [2, 1, 0, 3]],
    ["maxDrawdown", [2, 1, 3, 0]],
  ])("sorts by %s ascending and then descending", (column, ascending) => {
    expect(sortedIndices(column, "asc")).toEqual(ascending);
    expect(sortedIndices(column, "desc")).toEqual([...ascending].reverse());
  });

  it("keeps scenarios without trades last", () => {
    expect(sortedIndices("winRate", "asc")).toEqual([1, 0, 3, 2]);
    expect(sortedIndices("winRate", "desc")).toEqual([3, 0, 1, 2]);
  });

  it("keeps several scenarios without trades last in index order", () => {
    const scenarios = [
      FIXTURE[0],
      scenario(1, { ...valuesOf(FIXTURE[1]), trades: 0, winRate: null }),
      FIXTURE[2],
      FIXTURE[3],
    ] as Scenario[];

    expect(sortedIndices("winRate", "asc", scenarios)).toEqual([0, 3, 1, 2]);
    expect(sortedIndices("winRate", "desc", scenarios)).toEqual([3, 0, 1, 2]);
  });

  it("breaks ties by scenario index", () => {
    const scenarios = [
      FIXTURE[0],
      FIXTURE[1],
      FIXTURE[2],
      withReturn(FIXTURE[3] as Scenario, 10),
    ] as Scenario[];

    expect(sortedIndices("totalReturn", "asc", scenarios)).toEqual([1, 2, 0, 3]);
    expect(sortedIndices("totalReturn", "desc", scenarios)).toEqual([0, 3, 2, 1]);
  });

  it("breaks ties by scenario index regardless of input order", () => {
    const tied = [
      withReturn(FIXTURE[3] as Scenario, 10),
      FIXTURE[2],
      FIXTURE[0],
      FIXTURE[1],
    ] as Scenario[];

    expect(sortedIndices("totalReturn", "asc", tied)).toEqual([1, 2, 0, 3]);
    expect(sortedIndices("totalReturn", "desc", tied)).toEqual([0, 3, 2, 1]);
  });

  it("does not mutate the input", () => {
    const input = Object.freeze([...FIXTURE].reverse());
    const snapshot = structuredClone(input);

    const sorted = sortScenarios(input, { column: "totalReturn", direction: "desc" });

    expect(input).toEqual(snapshot);
    expect(sorted).not.toBe(input);
  });

  it("returns an empty list without scenarios", () => {
    expect(sortScenarios([], INITIAL_SORT)).toEqual([]);
  });
});

describe("scenarioRow", () => {
  it("formats a scenario without trades", () => {
    expect(scenarioRow(FIXTURE[2] as Scenario)).toEqual({
      scenario: "3",
      seed: "44",
      finalPrice: "123,46",
      totalReturn: { strategy: "0.00 %", dca: "-3.00 %", better: "strategy" },
      trades: "0",
      winRate: "—",
      maxDrawdown: "0.00 %",
      trend: "flat",
    });
  });

  it("formats a scenario with trades", () => {
    expect(scenarioRow(FIXTURE[3] as Scenario)).toEqual({
      scenario: "4",
      seed: "45",
      finalPrice: "90,00",
      totalReturn: { strategy: "+20.00 %", dca: "+1.00 %", better: "strategy" },
      trades: "3",
      winRate: "100.00 %",
      maxDrawdown: "5.00 %",
      trend: "up",
    });
  });

  it("shows the strategy return on the left and the DCA return on the right", () => {
    expect(scenarioRow(FIXTURE[1] as Scenario).totalReturn).toEqual({
      strategy: "-5.00 %",
      dca: "+12.00 %",
      better: "dca",
    });
  });

  it.each([
    [0, "strategy"],
    [1, "dca"],
    [2, "strategy"],
    [3, "strategy"],
  ] as const)("marks the better side of the return in scenario %i as %s", (index, better) => {
    expect(scenarioRow(FIXTURE[index] as Scenario).totalReturn.better).toBe(better);
  });

  it("gives no better side when both returns are equal", () => {
    const tied = withReturn(FIXTURE[0] as Scenario, 8);

    expect(scenarioRow(tied).totalReturn.better).toBeNull();
  });

  it("gives no better side when both returns read the same at two decimals", () => {
    const tied = withReturn(FIXTURE[0] as Scenario, 8.004);

    expect(scenarioRow(tied).totalReturn).toEqual({
      strategy: "+8.00 %",
      dca: "+8.00 %",
      better: null,
    });
  });

  it("shows a zero win rate as a percentage, not as a dash", () => {
    expect(scenarioRow(FIXTURE[1] as Scenario).winRate).toBe("0.00 %");
  });

  it.each([
    [0, "up"],
    [1, "down"],
    [2, "flat"],
  ] as const)("marks scenario %i with trend %s from the strategy return", (index, trend) => {
    expect(scenarioRow(FIXTURE[index] as Scenario).trend).toBe(trend);
  });
});

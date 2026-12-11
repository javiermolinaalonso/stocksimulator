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
  buyAndHold: number;
  trades: number;
  winRate: number | null;
  maxDrawdown: number;
}

function scenario(index: number, values: ScenarioValues): Scenario {
  const { finalPrice, totalReturn, buyAndHold, trades, winRate, maxDrawdown } = values;
  return {
    index,
    seed: 42 + index,
    finalPrice,
    metrics: {
      initialCapital: 10000,
      finalCapital: 10000 * (1 + totalReturn / 100),
      totalReturnPercent: totalReturn,
      buyAndHoldReturnPercent: buyAndHold,
      excessReturnPoints: totalReturn - buyAndHold,
      tradeCount: trades,
      winningTrades: winRate === null ? 0 : Math.round((trades * winRate) / 100),
      winRatePercent: winRate,
      maxDrawdownPercent: maxDrawdown,
      contributedCapital: 10000,
      profit: 10000 * (totalReturn / 100),
      uninvestedCash: 0,
      dcaFinalCapital: 10000 * (1 + buyAndHold / 100),
      dcaReturnPercent: buyAndHold,
      dcaDifference: 10000 * ((totalReturn - buyAndHold) / 100),
    },
  };
}

// Cada columna ordena los cuatro escenarios de forma distinta, salvo nº y semilla, que van juntos.
const FIXTURE: readonly Scenario[] = [
  scenario(0, {
    finalPrice: 110,
    totalReturn: 10,
    buyAndHold: 8,
    trades: 2,
    winRate: 50,
    maxDrawdown: 7,
  }),
  scenario(1, {
    finalPrice: 95,
    totalReturn: -5,
    buyAndHold: 12,
    trades: 1,
    winRate: 0,
    maxDrawdown: 3,
  }),
  scenario(2, {
    finalPrice: 123.4568,
    totalReturn: 0,
    buyAndHold: -3,
    trades: 0,
    winRate: null,
    maxDrawdown: 0,
  }),
  scenario(3, {
    finalPrice: 90,
    totalReturn: 20,
    buyAndHold: 1,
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
    buyAndHold: metrics.buyAndHoldReturnPercent,
    trades: metrics.tradeCount,
    winRate: metrics.winRatePercent,
    maxDrawdown: metrics.maxDrawdownPercent,
  };
}

function withReturn(source: Scenario, totalReturnPercent: number): Scenario {
  return { ...source, metrics: { ...source.metrics, totalReturnPercent } };
}

describe("SCENARIO_COLUMNS", () => {
  it("lists the nine columns in order", () => {
    expect(SCENARIO_COLUMNS.map((column) => column.id)).toEqual([
      "scenario",
      "seed",
      "finalPrice",
      "totalReturn",
      "buyAndHold",
      "excess",
      "trades",
      "winRate",
      "maxDrawdown",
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

  it.each<[ScenarioColumn, number[]]>([
    ["scenario", [0, 1, 2, 3]],
    ["seed", [0, 1, 2, 3]],
    ["finalPrice", [3, 1, 0, 2]],
    ["totalReturn", [1, 2, 0, 3]],
    ["buyAndHold", [2, 3, 0, 1]],
    ["excess", [1, 0, 2, 3]],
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
      totalReturn: "0.00 %",
      buyAndHold: "-3.00 %",
      excess: "+3.00 p. p.",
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
      totalReturn: "+20.00 %",
      buyAndHold: "+1.00 %",
      excess: "+19.00 p. p.",
      trades: "3",
      winRate: "100.00 %",
      maxDrawdown: "5.00 %",
      trend: "up",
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

import { describe, expect, it } from "vitest";
import type { BacktestRequest } from "../api/client";
import {
  type BacktestRun,
  changeAsset,
  changeScenario,
  emptySession,
  resultFailed,
  resultShown,
} from "./session";

const request: BacktestRequest = {
  strategyId: "ma-crossover",
  parameters: { maType: "EMA", shortWindow: "5", longWindow: "30" },
  initialCapital: 25000,
  commissionPercent: 0.1,
};

const firstRun: BacktestRun = {
  simulationId: "00000000-0000-0000-0000-000000000001",
  pathIndex: 0,
  request,
};

describe("backtest session", () => {
  it("starts without result nor run", () => {
    expect(emptySession()).toEqual({ lastRun: null, hasResult: false });
  });

  it("remembers the run of a visible result", () => {
    expect(resultShown(firstRun)).toEqual({ lastRun: firstRun, hasResult: true });
  });

  it("reruns with the same parameters on the new scenario when a result is visible", () => {
    const { rerun } = changeScenario(resultShown(firstRun), 1);

    expect(rerun).toEqual({
      simulationId: firstRun.simulationId,
      pathIndex: 1,
      request: {
        strategyId: "ma-crossover",
        parameters: { maType: "EMA", shortWindow: "5", longWindow: "30" },
        initialCapital: 25000,
        commissionPercent: 0.1,
      },
    });
  });

  it("tracks the new scenario so returning to the first one reruns again", () => {
    const toSecond = changeScenario(resultShown(firstRun), 1);
    const backToFirst = changeScenario(toSecond.session, 0);

    expect(toSecond.session.lastRun?.pathIndex).toBe(1);
    expect(backToFirst.rerun).toEqual(firstRun);
  });

  it("does not rerun when no result is visible", () => {
    const session = emptySession();

    expect(changeScenario(session, 1)).toEqual({ session, rerun: null });
  });

  it("does not rerun when the same scenario is selected again", () => {
    const session = resultShown(firstRun);

    expect(changeScenario(session, 0)).toEqual({ session, rerun: null });
  });

  it("clears result and run when the asset changes", () => {
    expect(changeAsset(resultShown(firstRun))).toEqual(emptySession());
  });

  it("drops the visible result after a failed run so scenario changes do not rerun", () => {
    const failed = resultFailed(resultShown(firstRun));

    expect(failed.hasResult).toBe(false);
    expect(changeScenario(failed, 1).rerun).toBeNull();
  });
});

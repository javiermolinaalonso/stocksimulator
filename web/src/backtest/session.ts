import type { BacktestRequest } from "../api/client";

export interface BacktestRun {
  simulationId: string;
  pathIndex: number;
  request: BacktestRequest;
}

export interface BacktestSession {
  lastRun: BacktestRun | null;
  hasResult: boolean;
}

export function emptySession(): BacktestSession {
  return { lastRun: null, hasResult: false };
}

export function resultShown(run: BacktestRun): BacktestSession {
  return { lastRun: run, hasResult: true };
}

export function resultFailed(session: BacktestSession): BacktestSession {
  return { ...session, hasResult: false };
}

export function changeScenario(
  session: BacktestSession,
  pathIndex: number,
): { session: BacktestSession; rerun: BacktestRun | null } {
  const { lastRun } = session;
  if (!session.hasResult || lastRun === null || lastRun.pathIndex === pathIndex) {
    return { session, rerun: null };
  }
  const rerun = { ...lastRun, pathIndex };
  return { session: resultShown(rerun), rerun };
}

// El parámetro no se usa: la firma la fijan los tests y deja explícito qué estado se descarta.
// eslint-disable-next-line @typescript-eslint/no-unused-vars
export function changeAsset(_session: BacktestSession): BacktestSession {
  return emptySession();
}

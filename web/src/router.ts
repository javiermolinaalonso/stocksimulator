export type ViewId = "acciones" | "estrategias" | "reales";

export const DEFAULT_VIEW: ViewId = "acciones";

const PREFIX = "#/";

export function hashFor(view: ViewId): string {
  return `${PREFIX}${view}`;
}

export function viewFromHash(hash: string): ViewId {
  if (!hash.startsWith(PREFIX)) {
    return DEFAULT_VIEW;
  }
  const path = hash.slice(PREFIX.length).replace(/\/$/, "");
  if (path === "estrategias" || path === "reales") {
    return path;
  }
  return DEFAULT_VIEW;
}

export interface StatisticsRoute {
  id: string;
  pathIndex: number | null;
}

const STATISTICS_PREFIX = `${PREFIX}estadisticas/`;
const MEAN_SEGMENT = "media";
const PATH_INDEX = /^(0|[1-9]\d*)$/;

export function statisticsRouteFromHash(hash: string): StatisticsRoute | null {
  if (!hash.startsWith(STATISTICS_PREFIX)) {
    return null;
  }
  const [encodedId, selection] = hash.slice(STATISTICS_PREFIX.length).replace(/\/$/, "").split("/");
  if (encodedId === undefined || encodedId === "") {
    return null;
  }
  let id: string;
  try {
    id = decodeURIComponent(encodedId);
  } catch {
    return null;
  }
  if (selection === MEAN_SEGMENT) {
    return { id, pathIndex: null };
  }
  return { id, pathIndex: selection !== undefined && PATH_INDEX.test(selection) ? +selection : 0 };
}

export function statisticsHash(id: string, pathIndex: number | null): string {
  const base = `${STATISTICS_PREFIX}${encodeURIComponent(id)}`;
  if (pathIndex === null) {
    return `${base}/${MEAN_SEGMENT}`;
  }
  return pathIndex === 0 ? base : `${base}/${pathIndex}`;
}

export function reloadsOnHashChange(onStatisticsPage: boolean, hash: string): boolean {
  return onStatisticsPage || statisticsRouteFromHash(hash) !== null;
}

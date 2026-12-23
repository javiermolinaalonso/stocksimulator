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

function decodedId(segment: string | undefined): string | null {
  if (segment === undefined || segment === "") {
    return null;
  }
  try {
    return decodeURIComponent(segment);
  } catch {
    return null;
  }
}

export interface StatisticsRoute {
  id: string;
  pathIndex: number | null;
}

const STATISTICS_PREFIX = `${PREFIX}estadisticas/`;
const MEAN_SEGMENT = "media";
const PATH_INDEX = /^(0|[1-9]\d*)$/;

function pathIndexOrFirst(segment: string | undefined): number {
  return segment !== undefined && PATH_INDEX.test(segment) ? +segment : 0;
}

export function statisticsRouteFromHash(hash: string): StatisticsRoute | null {
  if (!hash.startsWith(STATISTICS_PREFIX)) {
    return null;
  }
  const [encodedId, selection] = hash.slice(STATISTICS_PREFIX.length).replace(/\/$/, "").split("/");
  const id = decodedId(encodedId);
  if (id === null) {
    return null;
  }
  if (selection === MEAN_SEGMENT) {
    return { id, pathIndex: null };
  }
  return { id, pathIndex: pathIndexOrFirst(selection) };
}

export function statisticsHash(id: string, pathIndex: number | null): string {
  const base = `${STATISTICS_PREFIX}${encodeURIComponent(id)}`;
  if (pathIndex === null) {
    return `${base}/${MEAN_SEGMENT}`;
  }
  return pathIndex === 0 ? base : `${base}/${pathIndex}`;
}

export interface OptionsRoute {
  id: string;
  session: string | null;
  expiry: string | null;
}

const OPTIONS_PREFIX = `${PREFIX}opciones/`;
const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;

function isoDateOrNull(segment: string | undefined): string | null {
  return segment !== undefined && ISO_DATE.test(segment) ? segment : null;
}

export function optionsRouteFromHash(hash: string): OptionsRoute | null {
  if (!hash.startsWith(OPTIONS_PREFIX)) {
    return null;
  }
  const [encodedId, sessionSegment, expirySegment] = hash
    .slice(OPTIONS_PREFIX.length)
    .replace(/\/$/, "")
    .split("/");
  const id = decodedId(encodedId);
  if (id === null) {
    return null;
  }
  const session = isoDateOrNull(sessionSegment);
  return { id, session, expiry: session === null ? null : isoDateOrNull(expirySegment) };
}

export function optionsHash(id: string, session: string | null, expiry: string | null): string {
  const base = `${OPTIONS_PREFIX}${encodeURIComponent(id)}`;
  if (session === null) {
    return base;
  }
  return expiry === null ? `${base}/${session}` : `${base}/${session}/${expiry}`;
}

export interface ForecastingRoute {
  id: string | null;
  pathIndex: number;
  session: string | null;
}

const FORECASTING_PAGE = `${PREFIX}forecasting`;

export function forecastingRouteFromHash(hash: string): ForecastingRoute | null {
  const path = hash.replace(/\/$/, "");
  if (path === FORECASTING_PAGE) {
    return { id: null, pathIndex: 0, session: null };
  }
  if (!path.startsWith(`${FORECASTING_PAGE}/`)) {
    return null;
  }
  const [encodedId, indexSegment, sessionSegment] = path
    .slice(FORECASTING_PAGE.length + 1)
    .split("/");
  const id = decodedId(encodedId);
  if (id === null) {
    return null;
  }
  return {
    id,
    pathIndex: pathIndexOrFirst(indexSegment),
    session: isoDateOrNull(sessionSegment),
  };
}

export function forecastingHash(
  id: string | null,
  pathIndex: number,
  session: string | null,
): string {
  if (id === null) {
    return FORECASTING_PAGE;
  }
  const base = `${FORECASTING_PAGE}/${encodeURIComponent(id)}`;
  if (session === null) {
    return pathIndex === 0 ? base : `${base}/${pathIndex}`;
  }
  return `${base}/${pathIndex}/${session}`;
}

export function reloadsOnHashChange(onStandalonePage: boolean, hash: string): boolean {
  return (
    onStandalonePage ||
    statisticsRouteFromHash(hash) !== null ||
    optionsRouteFromHash(hash) !== null ||
    forecastingRouteFromHash(hash) !== null
  );
}

import { ApiError } from "../api/client";
import type { StatisticsReport, StatisticsSection } from "../api/client";
import { isReal } from "../asset/source";
import type { Fact } from "../asset/source";
import { formatDate, formatVolatility } from "../format";

export const SHORT_SAMPLE_MESSAGE =
  "Muestra corta: con menos de 5 años de sesiones, la curtosis, las colas y el efecto apalancamiento no son fiables";
export const MISSING_MESSAGE = "Esta acción ya no está en la watchlist.";
export const LOADING_MESSAGE = "Calculando estadísticas…";

const NO_VALUE = "—";
const MEAN_VALUE = "media";
const GENERIC_ERROR = "No se pudieron calcular las estadísticas. Inténtalo de nuevo.";
const NETWORK_ERROR = "No se pudo conectar con el servidor. Inténtalo de nuevo.";
const PATH_VALUE = /^(0|[1-9]\d*)$/;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

// Diccionarios abiertos: el backend puede añadir ids y la pantalla los muestra con el propio id.
const SECTION_TITLES: Record<string, string> = {
  distribution: "Distribución",
  memory: "Memoria",
  leverage: "Apalancamiento",
  "gaps-volume": "Gaps y volumen",
};

const METRIC_LABELS: Record<string, string> = {
  "annualized-mean": "Rendimiento medio anualizado",
  "annualized-volatility": "Volatilidad anualizada",
  skewness: "Asimetría",
  kurtosis: "Curtosis",
  "tail-share": "Rendimientos en las colas (más de 3 σ)",
  "worst-day": "Peor día",
  "best-day": "Mejor día",
  "gap-mean": "Gap nocturno medio",
  "gap-standard-deviation": "Desviación típica del gap",
  "gap-kurtosis": "Curtosis del gap",
  "volume-absolute-return-correlation": "Correlación del volumen con |r|",
};

const HISTOGRAM_TITLES: Record<string, string> = {
  returns: "Rendimientos diarios",
  gaps: "Gap nocturno",
};

const CORRELOGRAM_TITLES: Record<string, string> = {
  returns: "Autocorrelación de r",
  "absolute-returns": "Autocorrelación de |r|",
  leverage: "Correlación de r_t con |r_t+k|",
};

export interface MetricRow {
  id: string;
  label: string;
  value: string;
  reference: string | null;
}

export interface SelectionOption {
  value: string;
  label: string;
}

export function sectionTitle(id: string): string {
  return SECTION_TITLES[id] ?? id;
}

export function histogramTitle(id: string): string {
  return HISTOGRAM_TITLES[id] ?? id;
}

export function correlogramTitle(id: string): string {
  return CORRELOGRAM_TITLES[id] ?? id;
}

function formatMetric(unit: string, value: number | null): string {
  if (value === null) {
    return NO_VALUE;
  }
  return unit === "FRACTION" ? formatVolatility(value) : value.toFixed(3);
}

export function metricRows(section: StatisticsSection): MetricRow[] {
  return section.metrics.map((metric) => ({
    id: metric.id,
    label: METRIC_LABELS[metric.id] ?? metric.id,
    value: formatMetric(metric.unit, metric.value),
    reference: metric.reference === null ? null : formatMetric(metric.unit, metric.reference),
  }));
}

export function headerFacts(report: StatisticsReport): Fact[] {
  return [
    { label: "Ticker", value: report.ticker },
    { label: "Origen", value: isReal(report) ? "Real · Twelve Data" : "Simulada" },
    {
      label: "Periodo",
      value: `${formatDate(report.firstDate)} → ${formatDate(report.lastDate)}`,
    },
    { label: "Sesiones", value: String(report.sessions) },
    { label: "Rendimientos", value: String(report.returns) },
    {
      label: "Base",
      value:
        report.pathIndex === null
          ? `Media de ${report.pathCount} caminos`
          : `Camino ${report.pathIndex + 1} / ${report.pathCount}`,
    },
  ];
}

export function selectionOptions(pathCount: number): SelectionOption[] {
  if (pathCount <= 1) {
    return [];
  }
  const paths = Array.from({ length: pathCount }, (_, index) => ({
    value: String(index),
    label: `Camino ${index + 1}`,
  }));
  return [...paths, { value: MEAN_VALUE, label: `Media de los ${pathCount} caminos` }];
}

export function selectionValue(pathIndex: number | null): string {
  return pathIndex === null ? MEAN_VALUE : String(pathIndex);
}

export function pathIndexOf(value: string): number | null {
  if (value === MEAN_VALUE) {
    return null;
  }
  return PATH_VALUE.test(value) ? Number(value) : 0;
}

export function notFoundOutcome(pathIndex: number | null): "retry-first-path" | "missing" {
  return pathIndex !== null && pathIndex > 0 ? "retry-first-path" : "missing";
}

export function isStockId(id: string): boolean {
  return UUID.test(id);
}

// Nunca se muestra el detail del backend: puede traer texto técnico interno.
export function statisticsErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    return GENERIC_ERROR;
  }
  return error instanceof TypeError ? NETWORK_ERROR : GENERIC_ERROR;
}

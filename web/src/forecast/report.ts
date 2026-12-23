import { ApiError } from "../api/client";
import type { Forecast } from "../api/client";
import type { Fact } from "../asset/source";
import { formatDate, formatPrice, formatVolatility } from "../format";
import { MISSING_MESSAGE } from "../statistics/report";
import { FORECAST_MODELS } from "./cut";

const GENERIC_ERROR = "No se pudo calcular la predicción. Inténtalo de nuevo.";
const NETWORK_ERROR = "No se pudo conectar con el servidor. Inténtalo de nuevo.";

// Diccionario abierto: el backend puede añadir ids y la pantalla los muestra con el propio id.
const PARAMETER_LABELS: Record<string, string> = {
  annualDrift: "Deriva anual",
  longRunVolatility: "Volatilidad a largo plazo",
  alpha: "α (reacción)",
  beta: "β (persistencia)",
  gamma: "γ (asimetría)",
  degreesOfFreedom: "ν (grados de libertad)",
};

export interface ParameterRow {
  id: string;
  label: string;
  value: string;
}

export interface ForecastFailure {
  kind: "empty" | "error";
  message: string;
}

export function parameterRows(forecast: Forecast): ParameterRow[] {
  return forecast.parameters.map(({ id, unit, value }) => ({
    id,
    label: PARAMETER_LABELS[id] ?? id,
    value: unit === "FRACTION" ? formatVolatility(value) : value.toFixed(3),
  }));
}

export function forecastFacts(forecast: Forecast): Fact[] {
  const model = FORECAST_MODELS.find((candidate) => candidate.id === forecast.model);
  const facts: Fact[] = [
    { label: "Corte", value: formatDate(forecast.session) },
    { label: "Último cierre", value: formatPrice(forecast.lastClose) },
    { label: "Modelo", value: model?.label ?? forecast.model },
    {
      label: "Horizonte",
      value: `${forecast.horizon} ${forecast.horizon === 1 ? "sesión" : "sesiones"}`,
    },
  ];
  const last = forecast.steps.at(-1);
  if (last !== undefined) {
    const { p5, p50, p95 } = last.price;
    facts.push(
      { label: "Mediana final", value: formatPrice(p50) },
      { label: "Rango 5–95 % final", value: `${formatPrice(p5)} – ${formatPrice(p95)}` },
    );
  }
  return facts;
}

function isRejection(error: unknown): error is ApiError {
  return error instanceof ApiError && (error.status === 400 || error.status === 422);
}

// Solo se muestra el texto del servidor en los rechazos que redacta para el usuario; el resto puede
// traer detalles técnicos internos.
export function forecastFailure(error: unknown): ForecastFailure {
  if (error instanceof ApiError && error.status === 404) {
    return { kind: "empty", message: MISSING_MESSAGE };
  }
  if (isRejection(error) && (error.status === 422 || error.parameter !== undefined)) {
    return { kind: "error", message: error.message };
  }
  return { kind: "error", message: error instanceof TypeError ? NETWORK_ERROR : GENERIC_ERROR };
}

export function isRetryable(error: unknown): boolean {
  return !isRejection(error);
}

import {
  ApiError,
  type PriceModel,
  type PriceModelRequest,
  type StrategySimulationRequest,
} from "../api/client";
import { ASSET_DEFAULTS, type AssetDefaults, type AssetParameters } from "../asset/params";
import type { BacktestFormValues } from "../backtest/form";
import { formatPrice } from "../format";
import { formatParameterValue } from "../parameters";

const DEFAULT_SCENARIOS = 50;
const GENERIC_ERROR = "No se pudo completar la simulación. Inténtalo de nuevo.";

export const STRATEGY_SIMULATION_DEFAULTS: Readonly<AssetDefaults> = {
  ...ASSET_DEFAULTS,
  paths: DEFAULT_SCENARIOS,
};

export function toSimulationRequest(
  asset: AssetParameters,
  model: PriceModelRequest,
  strategyId: string,
  values: BacktestFormValues,
): StrategySimulationRequest {
  // parseAssetParameters siempre rellena todos los campos; solo el tipo generado los marca opcionales.
  return {
    ...(asset as Required<AssetParameters>),
    model,
    strategy: {
      strategyId,
      parameters: { ...values.parameters },
      initialCapital: values.initialCapital,
      commissionPercent: values.commissionPercent,
    },
  };
}

export function configSummary(
  request: StrategySimulationRequest,
  strategyName: string,
  model: PriceModel,
): { label: string; value: string }[] {
  const { strategy } = request;
  return [
    { label: "Escenarios", value: String(request.paths) },
    { label: "Sesiones", value: String(request.days) },
    { label: "Semilla", value: String(request.seed) },
    { label: "Modelo", value: model.name },
    ...model.parameters.map((parameter) => ({
      label: parameter.label,
      value: formatParameterValue(parameter, request.model.parameters?.[parameter.name] ?? ""),
    })),
    { label: "Estrategia", value: strategyName },
    { label: "Parámetros", value: Object.values(strategy.parameters ?? {}).join(" · ") },
    { label: "Capital", value: formatPrice(strategy.initialCapital) },
    { label: "Comisión", value: `${strategy.commissionPercent} %` },
  ];
}

export function loadingMessage(paths: number): string {
  return paths === 1 ? "Simulando 1 escenario…" : `Simulando ${paths} escenarios…`;
}

// Solo el 400 con `parameter` trae un texto pensado para el usuario; el resto de detalles
// del servidor (p. ej. límites) llegan en inglés y el cliente ya valida esos rangos.
export function simulationErrorMessage(error: unknown): string {
  if (error instanceof ApiError && error.status === 400 && error.parameter !== undefined) {
    return error.message;
  }
  return GENERIC_ERROR;
}

import {
  ApiError,
  type PriceModel,
  type PriceModelRequest,
  type StrategyDescriptor,
  type StrategySimulationRequest,
} from "../api/client";
import { ASSET_DEFAULTS, type AssetDefaults, type AssetParameters } from "../asset/params";
import { type BacktestFormValues, toBacktestRequest } from "../backtest/form";
import { formatMoney } from "../format";
import { formatParameterValue, toDisplayValue } from "../parameters";

const DEFAULT_SCENARIOS = 50;
const GENERIC_ERROR = "No se pudo completar la simulación. Inténtalo de nuevo.";

export const STRATEGY_SIMULATION_DEFAULTS: Readonly<AssetDefaults> = {
  ...ASSET_DEFAULTS,
  paths: DEFAULT_SCENARIOS,
};

export type SimulationConfig = Omit<StrategySimulationRequest, "seed">;

export function toSimulationConfig(
  asset: AssetParameters,
  model: PriceModelRequest,
  strategy: StrategyDescriptor,
  values: BacktestFormValues,
): SimulationConfig {
  // parseAssetParameters siempre rellena todos los campos; solo el tipo generado los marca opcionales.
  return {
    ...(asset as Required<AssetParameters>),
    model,
    strategy: toBacktestRequest(strategy, values),
  };
}

export function configSummary(
  request: SimulationConfig,
  strategy: StrategyDescriptor,
  model: PriceModel,
  seed: number | null,
): { label: string; value: string }[] {
  const requested = request.strategy;
  const displayed = Object.entries(requested.parameters ?? {}).map(([name, value]) => {
    const declared = strategy.parameters.find((parameter) => parameter.name === name);
    return declared === undefined ? value : toDisplayValue(declared, value);
  });
  return [
    { label: "Escenarios", value: String(request.paths) },
    { label: "Sesiones", value: String(request.days) },
    ...(seed === null ? [] : [{ label: "Semilla", value: String(seed) }]),
    { label: "Modelo", value: model.name },
    ...model.parameters.map((parameter) => ({
      label: parameter.label,
      value: formatParameterValue(parameter, request.model.parameters?.[parameter.name] ?? ""),
    })),
    { label: "Estrategia", value: strategy.name },
    { label: "Parámetros", value: displayed.join(" · ") },
    { label: "Capital", value: formatMoney(requested.initialCapital) },
    { label: "Aportación mensual", value: formatMoney(requested.monthlyContribution ?? 0) },
    { label: "Comisión", value: `${requested.commissionPercent} %` },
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

import type { BacktestRequest, StrategyDescriptor, StrategyParameter } from "../api/client";

export interface BacktestFormValues {
  parameters: Record<string, string>;
  initialCapital: number;
  commissionPercent: number;
}

export type FormErrors = Record<string, string>;

const DEFAULT_CAPITAL = 10000;
const DEFAULT_COMMISSION = 0;
const MAX_COMMISSION = 5;

export function defaultFormValues(strategy: StrategyDescriptor): BacktestFormValues {
  const parameters: Record<string, string> = {};
  for (const parameter of strategy.parameters) {
    parameters[parameter.name] = parameter.defaultValue;
  }
  return {
    parameters,
    initialCapital: DEFAULT_CAPITAL,
    commissionPercent: DEFAULT_COMMISSION,
  };
}

export function validateForm(strategy: StrategyDescriptor, values: BacktestFormValues): FormErrors {
  const errors: FormErrors = {};
  for (const parameter of strategy.parameters) {
    const message = validateParameter(parameter, values.parameters[parameter.name] ?? "");
    if (message !== null) {
      errors[parameter.name] = message;
    }
  }
  if (!Number.isFinite(values.initialCapital) || values.initialCapital <= 0) {
    errors["initialCapital"] = "El capital inicial debe ser mayor que 0";
  }
  const commission = values.commissionPercent;
  if (!Number.isFinite(commission) || commission < 0 || commission > MAX_COMMISSION) {
    errors["commissionPercent"] = `La comisión debe estar entre 0 y ${MAX_COMMISSION} %`;
  }
  return errors;
}

export function toBacktestRequest(strategyId: string, values: BacktestFormValues): BacktestRequest {
  return {
    strategyId,
    parameters: { ...values.parameters },
    initialCapital: values.initialCapital,
    commissionPercent: values.commissionPercent,
  };
}

export function fieldErrorsFromProblem(
  strategy: StrategyDescriptor,
  problem: { status: number; message: string; parameter?: string },
): FormErrors {
  const { parameter } = problem;
  if (
    problem.status !== 400 ||
    parameter === undefined ||
    !strategy.parameters.some((candidate) => candidate.name === parameter)
  ) {
    return {};
  }
  return { [parameter]: problem.message };
}

function validateParameter(parameter: StrategyParameter, raw: string): string | null {
  if (parameter.type === "CHOICE") {
    return parameter.options.includes(raw) ? null : "Elige una opción de la lista";
  }
  if (!/^-?\d+$/.test(raw.trim())) {
    return "Introduce un número entero";
  }
  const value = Number(raw);
  const { min, max } = parameter;
  if ((min !== null && value < min) || (max !== null && value > max)) {
    return rangeMessage(min, max);
  }
  return null;
}

function rangeMessage(min: number | null, max: number | null): string {
  if (min !== null && max !== null) {
    return `Debe estar entre ${min} y ${max}`;
  }
  return min !== null ? `Debe ser como mínimo ${min}` : `Debe ser como máximo ${String(max)}`;
}

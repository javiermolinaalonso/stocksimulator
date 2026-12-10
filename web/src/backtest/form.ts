import type { BacktestRequest, StrategyDescriptor } from "../api/client";
import {
  defaultDisplayValues,
  fieldErrorsFromProblem as parameterErrorsFromProblem,
  validateParameter,
} from "../parameters";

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
  return {
    parameters: defaultDisplayValues(strategy.parameters),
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
  return parameterErrorsFromProblem(strategy.parameters, problem);
}

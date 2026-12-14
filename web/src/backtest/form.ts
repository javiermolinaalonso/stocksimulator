import type { BacktestRequest, StrategyDescriptor } from "../api/client";
import {
  defaultDisplayValues,
  fieldErrorsFromProblem as parameterErrorsFromProblem,
  toContractValue,
  validateParameter,
} from "../parameters";

export interface BacktestFormValues {
  parameters: Record<string, string>;
  initialCapital: number;
  monthlyContribution: number;
  commissionPercent: number;
}

export type FormErrors = Record<string, string>;

const DEFAULT_CAPITAL = 10000;
const DEFAULT_CONTRIBUTION = 500;
const DEFAULT_COMMISSION = 0;
const MAX_COMMISSION = 5;

export function defaultFormValues(strategy: StrategyDescriptor): BacktestFormValues {
  return {
    parameters: defaultDisplayValues(strategy.parameters),
    initialCapital: DEFAULT_CAPITAL,
    monthlyContribution: DEFAULT_CONTRIBUTION,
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
  const capitalValid = Number.isFinite(values.initialCapital) && values.initialCapital >= 0;
  const contributionValid =
    Number.isFinite(values.monthlyContribution) && values.monthlyContribution >= 0;
  if (!capitalValid) {
    errors["initialCapital"] = "El capital inicial debe ser 0 o mayor";
  }
  if (!contributionValid) {
    errors["monthlyContribution"] = "La aportación mensual debe ser 0 o mayor";
  }
  if (
    capitalValid &&
    contributionValid &&
    values.initialCapital === 0 &&
    values.monthlyContribution === 0
  ) {
    errors["initialCapital"] = "El capital inicial y la aportación mensual no pueden ser ambos 0";
  }
  const commission = values.commissionPercent;
  if (!Number.isFinite(commission) || commission < 0 || commission > MAX_COMMISSION) {
    errors["commissionPercent"] = `La comisión debe estar entre 0 y ${MAX_COMMISSION} %`;
  }
  return errors;
}

export function toBacktestRequest(
  strategy: StrategyDescriptor,
  values: BacktestFormValues,
): BacktestRequest & { parameters: Record<string, string> } {
  const parameters: Record<string, string> = {};
  for (const [name, raw] of Object.entries(values.parameters)) {
    const declared = strategy.parameters.find((parameter) => parameter.name === name);
    parameters[name] = declared === undefined ? raw : toContractValue(declared, raw);
  }
  return {
    strategyId: strategy.id,
    parameters,
    initialCapital: values.initialCapital,
    monthlyContribution: values.monthlyContribution,
    commissionPercent: values.commissionPercent,
  };
}

export function fieldErrorsFromProblem(
  strategy: StrategyDescriptor,
  problem: { status: number; message: string; parameter?: string },
): FormErrors {
  return parameterErrorsFromProblem(strategy.parameters, problem);
}

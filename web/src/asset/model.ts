import type { PriceModel, PriceModelRequest } from "../api/client";
import { defaultDisplayValues, toContractValue, validateParameter } from "../parameters";

export function modelDefaults(model: PriceModel): Record<string, string> {
  return defaultDisplayValues(model.parameters);
}

export function toModelRequest(
  model: PriceModel,
  values: Record<string, string>,
): PriceModelRequest {
  const parameters: Record<string, string> = {};
  for (const parameter of model.parameters) {
    parameters[parameter.name] = toContractValue(parameter, values[parameter.name] ?? "");
  }
  return { modelId: model.id, parameters };
}

export function validateModelValues(
  model: PriceModel,
  values: Record<string, string>,
): Record<string, string> {
  const errors: Record<string, string> = {};
  for (const parameter of model.parameters) {
    const message = validateParameter(parameter, values[parameter.name] ?? "");
    if (message !== null) {
      errors[parameter.name] = message;
    }
  }
  return errors;
}

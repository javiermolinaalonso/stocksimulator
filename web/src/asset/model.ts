import type { PriceModel, PriceModelRequest } from "../api/client";
import { defaultDisplayValues, toContractValue, validateParameter } from "../parameters";

// El catálogo de la API conserva su orden (decide el modelo por defecto sin `model`, el browniano);
// la preferencia del formulario vive aquí para no cambiar el contrato.
export const FORM_DEFAULT_MODEL_ID = "gjr-garch-t";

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

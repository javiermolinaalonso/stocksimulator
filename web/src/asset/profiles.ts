import type { PriceModel } from "../api/client";
import { defaultDisplayValue, toDisplayValue } from "../parameters";
import { modelDefaults } from "./model";

export const CUSTOM_PROFILE_ID = "custom";
const CUSTOM_PROFILE_NAME = "Personalizado";

export interface ProfileSelection {
  current: string;
  // Último perfil con nombre: al cambiar de modelo manda este, no las ediciones.
  named: string;
}

export interface ProfileOption {
  id: string;
  name: string;
}

export function initialSelection(model: PriceModel): ProfileSelection {
  return { current: model.defaultProfileId, named: model.defaultProfileId };
}

export function profileDisplayValues(model: PriceModel, profileId: string): Record<string, string> {
  const profile = model.profiles.find((candidate) => candidate.id === profileId);
  if (profile === undefined) {
    return modelDefaults(model);
  }
  const values: Record<string, string> = {};
  for (const parameter of model.parameters) {
    const contract = profile.values.find((value) => value.name === parameter.name);
    values[parameter.name] =
      contract === undefined
        ? defaultDisplayValue(parameter)
        : toDisplayValue(parameter, contract.value);
  }
  return values;
}

export function profileOptions(model: PriceModel, selection: ProfileSelection): ProfileOption[] {
  const options = model.profiles.map(({ id, name }) => ({ id, name }));
  if (selection.current === CUSTOM_PROFILE_ID) {
    options.push({ id: CUSTOM_PROFILE_ID, name: CUSTOM_PROFILE_NAME });
  }
  return options;
}

function sameNumber(typed: string | undefined, expected: string | undefined): boolean {
  if (typed === undefined || expected === undefined || typed.trim() === "") {
    return false;
  }
  const value = Number(typed);
  return Number.isFinite(value) && value === Number(expected);
}

export function selectionAfterEdit(
  model: PriceModel,
  selection: ProfileSelection,
  values: Record<string, string>,
): ProfileSelection {
  const match = model.profiles.find((profile) => {
    const expected = profileDisplayValues(model, profile.id);
    return model.parameters.every(({ name }) => sameNumber(values[name], expected[name]));
  });
  return match === undefined
    ? { current: CUSTOM_PROFILE_ID, named: selection.named }
    : { current: match.id, named: match.id };
}

export function selectionAfterPick(
  selection: ProfileSelection,
  pickedId: string,
): ProfileSelection {
  return pickedId === CUSTOM_PROFILE_ID ? selection : { current: pickedId, named: pickedId };
}

export function selectionForModelChange(selection: ProfileSelection): ProfileSelection {
  return { current: selection.named, named: selection.named };
}

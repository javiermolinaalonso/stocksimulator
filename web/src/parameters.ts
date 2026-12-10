import type { StrategyParameter } from "./api/client";
import { escapeHtml } from "./dom";
import { formatVolatility } from "./format";

const PERCENT = "PERCENT";
const DECIMAL = "DECIMAL";
const PERCENT_SCALE = 100;
const NUMBER_PATTERN = /^[-+]?(\d+\.?\d*|\.\d+)$/;
const INTEGER_PATTERN = /^-?\d+$/;

// toPrecision descarta el ruido binario (0.07 * 100 = 7.000000000000001) sin tocar valores legítimos.
function cleanNumber(value: number): number {
  return Number(value.toPrecision(12));
}

function toPercentUnits(fraction: number): number {
  return cleanNumber(fraction * PERCENT_SCALE);
}

function isFractional(parameter: StrategyParameter): boolean {
  return parameter.type === PERCENT || parameter.type === DECIMAL;
}

export function toDisplayValue(parameter: StrategyParameter, contractValue: string): string {
  if (parameter.type === PERCENT) {
    return String(toPercentUnits(Number(contractValue)));
  }
  return parameter.type === DECIMAL ? String(cleanNumber(Number(contractValue))) : contractValue;
}

export function defaultDisplayValue(parameter: StrategyParameter): string {
  return toDisplayValue(parameter, parameter.defaultValue);
}

export function defaultDisplayValues(parameters: StrategyParameter[]): Record<string, string> {
  const values: Record<string, string> = {};
  for (const parameter of parameters) {
    values[parameter.name] = defaultDisplayValue(parameter);
  }
  return values;
}

export function validateParameter(parameter: StrategyParameter, raw: string): string | null {
  if (parameter.type === "CHOICE") {
    return parameter.options.includes(raw) ? null : "Elige una opción de la lista";
  }
  const percent = parameter.type === PERCENT;
  const fractional = isFractional(parameter);
  if (!(fractional ? NUMBER_PATTERN : INTEGER_PATTERN).test(raw.trim())) {
    return fractional ? "Introduce un número" : "Introduce un número entero";
  }
  const value = Number(raw);
  const min = percent && parameter.min !== null ? toPercentUnits(parameter.min) : parameter.min;
  const max = percent && parameter.max !== null ? toPercentUnits(parameter.max) : parameter.max;
  if ((min !== null && value < min) || (max !== null && value > max)) {
    return rangeMessage(min, max, percent ? " %" : "");
  }
  return null;
}

export function toContractValue(parameter: StrategyParameter, raw: string): string {
  const trimmed = raw.trim();
  return parameter.type === PERCENT ? String(Number(trimmed) / PERCENT_SCALE) : trimmed;
}

export function formatParameterValue(parameter: StrategyParameter, value: string): string {
  if (parameter.type === PERCENT) {
    return formatVolatility(Number(value));
  }
  return parameter.type === DECIMAL ? String(cleanNumber(Number(value))) : value;
}

export function fieldErrorsFromProblem(
  parameters: StrategyParameter[],
  problem: { status: number; message: string; parameter?: string },
): Record<string, string> {
  const { parameter } = problem;
  if (
    problem.status !== 400 ||
    parameter === undefined ||
    !parameters.some((candidate) => candidate.name === parameter)
  ) {
    return {};
  }
  return { [parameter]: problem.message };
}

export function parameterFieldHtml(
  parameter: StrategyParameter,
  displayValue: string,
  idPrefix: string,
): string {
  const name = escapeHtml(parameter.name);
  const percent = parameter.type === PERCENT;
  const fractional = isFractional(parameter);
  const label = escapeHtml(parameter.label) + (percent ? " (%)" : "");
  const controlId = `${idPrefix}field-${name}`;
  const describedBy = `${idPrefix}error-${name}`;
  const control =
    parameter.type === "CHOICE"
      ? `<select id="${controlId}" name="${name}" aria-describedby="${describedBy}">
          ${parameter.options
            .map(
              (option) =>
                `<option value="${escapeHtml(option)}"${option === displayValue ? " selected" : ""}>${escapeHtml(option)}</option>`,
            )
            .join("")}
        </select>`
      : `<input id="${controlId}" name="${name}" type="number" step="${percent ? "0.1" : fractional ? "0.01" : "1"}" inputmode="${fractional ? "decimal" : "numeric"}"
               value="${escapeHtml(displayValue)}"${bound("min", parameter.min, percent)}${bound("max", parameter.max, percent)}
               aria-describedby="${describedBy}" />`;
  return fieldMarkup(idPrefix, name, label, control);
}

export function fieldMarkup(
  idPrefix: string,
  name: string,
  label: string,
  control: string,
): string {
  return `
    <div class="field">
      <label for="${idPrefix}field-${name}">${label}</label>
      ${control}
      <p class="field-error" id="${idPrefix}error-${name}" data-field-error="${name}" hidden></p>
    </div>
  `;
}

function bound(attribute: "min" | "max", value: number | null, percent: boolean): string {
  if (value === null) {
    return "";
  }
  return ` ${attribute}="${percent ? toPercentUnits(value) : value}"`;
}

function rangeMessage(min: number | null, max: number | null, unit: string): string {
  if (min !== null && max !== null) {
    return `Debe estar entre ${min}${unit} y ${max}${unit}`;
  }
  return min !== null
    ? `Debe ser como mínimo ${min}${unit}`
    : `Debe ser como máximo ${String(max)}${unit}`;
}

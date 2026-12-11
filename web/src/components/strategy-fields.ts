import type { StrategyDescriptor } from "../api/client";
import { type BacktestFormValues, defaultFormValues, type FormErrors } from "../backtest/form";
import { fieldMarkup } from "../parameters";
import { type CatalogFieldsState, createCatalogFields, type ExtraFields } from "./catalog-fields";

export type CatalogState =
  | { kind: "loading" }
  | { kind: "error"; message: string }
  | { kind: "ready"; strategies: StrategyDescriptor[] };

export interface StrategyFieldsOptions {
  idPrefix: string;
  onRetry(): void;
}

export interface StrategyFields {
  element: HTMLElement;
  setCatalog(state: CatalogState): void;
  selected(): StrategyDescriptor | null;
  // También recuerda los valores leídos para la estrategia elegida.
  read(): BacktestFormValues | null;
  showErrors(errors: FormErrors): void;
  focusField(name: string): void;
  setDisabled(disabled: boolean): void;
}

type CommonValues = Pick<
  BacktestFormValues,
  "initialCapital" | "monthlyContribution" | "commissionPercent"
>;

const COMMON_FIELDS = {
  initialCapital: "Capital inicial",
  monthlyContribution: "Aportación mensual",
  commissionPercent: "Comisión (%)",
} as const;

const commonFields: ExtraFields<StrategyDescriptor, CommonValues> = {
  defaults(strategy) {
    const { initialCapital, monthlyContribution, commissionPercent } = defaultFormValues(strategy);
    return { initialCapital, monthlyContribution, commissionPercent };
  },
  html(values, idPrefix) {
    return [
      commonField(idPrefix, "initialCapital", values.initialCapital, "0.01", "0"),
      commonField(idPrefix, "monthlyContribution", values.monthlyContribution, "0.01", "0"),
      commonField(idPrefix, "commissionPercent", values.commissionPercent, "0.01", "0", "5"),
    ].join("");
  },
  read(control) {
    return {
      initialCapital: toNumber(control("initialCapital").value),
      monthlyContribution: toNumber(control("monthlyContribution").value),
      commissionPercent: toNumber(control("commissionPercent").value),
    };
  },
};

export function createStrategyFields(options: StrategyFieldsOptions): StrategyFields {
  const catalog = createCatalogFields<StrategyDescriptor, CommonValues>({
    idPrefix: options.idPrefix,
    role: "strategy",
    label: "Estrategia",
    loadingText: "Cargando estrategias…",
    emptyText: "No hay estrategias disponibles.",
    errorText: "No se pudo cargar el catálogo",
    onRetry: () => options.onRetry(),
    extra: commonFields,
  });

  return {
    element: catalog.element,
    setCatalog(state: CatalogState): void {
      catalog.setCatalog(toCatalogState(state));
    },
    selected: () => catalog.selected(),
    read(): BacktestFormValues | null {
      const values = catalog.read();
      return values === null ? null : { parameters: values.parameters, ...values.extra };
    },
    showErrors: (errors) => catalog.showErrors(errors),
    focusField: (name) => catalog.focusField(name),
    setDisabled: (disabled) => catalog.setDisabled(disabled),
  };
}

function toCatalogState(state: CatalogState): CatalogFieldsState<StrategyDescriptor> {
  return state.kind === "ready" ? { kind: "ready", items: state.strategies } : state;
}

function commonField(
  idPrefix: string,
  name: keyof typeof COMMON_FIELDS,
  value: number,
  step: string,
  min = "0.01",
  max?: string,
): string {
  const control = `<input id="${idPrefix}field-${name}" name="${name}" type="number" step="${step}"
        inputmode="decimal" value="${value}" min="${min}"${max === undefined ? "" : ` max="${max}"`}
        aria-describedby="${idPrefix}error-${name}" />`;
  return fieldMarkup(idPrefix, name, COMMON_FIELDS[name], control);
}

function toNumber(raw: string): number {
  return raw.trim() === "" ? Number.NaN : Number(raw);
}

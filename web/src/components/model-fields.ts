import { listPriceModels, type PriceModel } from "../api/client";
import { type CatalogFields, createCatalogFields, type ExtraFields } from "./catalog-fields";

export interface ModelFields {
  element: HTMLElement;
  selected(): PriceModel | null;
  // También recuerda los valores leídos para el modelo elegido.
  read(): Record<string, string> | null;
  showErrors(errors: Record<string, string>): void;
  focusField(name: string): void;
  setDisabled(disabled: boolean): void;
}

const noExtraFields: ExtraFields<PriceModel, null> = {
  defaults: () => null,
  html: () => "",
  read: () => null,
};

export function createModelFields(idPrefix: string): ModelFields {
  const catalog: CatalogFields<PriceModel, null> = createCatalogFields({
    idPrefix,
    role: "model",
    label: "Modelo",
    loadingText: "Cargando modelos…",
    emptyText: "No hay modelos disponibles.",
    errorText: "No se pudo cargar el catálogo de modelos",
    onRetry: () => void load(),
    extra: noExtraFields,
  });

  async function load(): Promise<void> {
    catalog.setCatalog({ kind: "loading" });
    try {
      catalog.setCatalog({ kind: "ready", items: await listPriceModels() });
    } catch (failure) {
      const message = failure instanceof Error ? failure.message : "error desconocido";
      catalog.setCatalog({ kind: "error", message });
    }
  }

  void load();

  return {
    element: catalog.element,
    selected: () => catalog.selected(),
    read: () => catalog.read()?.parameters ?? null,
    showErrors: (errors) => catalog.showErrors(errors),
    focusField: (name) => catalog.focusField(name),
    setDisabled: (disabled) => catalog.setDisabled(disabled),
  };
}

import { listPriceModels, type PriceModel } from "../api/client";
import {
  CUSTOM_PROFILE_ID,
  initialSelection,
  profileDisplayValues,
  profileOptions,
  type ProfileSelection,
  selectionAfterEdit,
  selectionAfterPick,
  selectionForModelChange,
} from "../asset/profiles";
import { FORM_DEFAULT_MODEL_ID } from "../asset/model";
import { escapeHtml } from "../dom";
import {
  type CatalogFields,
  createCatalogFields,
  type ExtraFields,
  type FieldsBlock,
} from "./catalog-fields";

export interface ModelFields {
  element: HTMLElement;
  // Va fuera del panel avanzado, junto a «Sesiones»; lo coloca el formulario.
  profileElement: HTMLElement;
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

function createProfileBlock(
  idPrefix: string,
  profileElement: HTMLElement,
): FieldsBlock<PriceModel> {
  const selectId = `${idPrefix}profile-select`;
  let selection: ProfileSelection | null = null;
  let select: HTMLSelectElement | null = null;

  function optionsHtml(model: PriceModel, current: ProfileSelection): string {
    return profileOptions(model, current)
      .map(
        ({ id, name }) =>
          `<option value="${escapeHtml(id)}"${id === current.current ? " selected" : ""}>${escapeHtml(name)}</option>`,
      )
      .join("");
  }

  return {
    render(model) {
      // Al cambiar de modelo manda el perfil con nombre, no las ediciones del anterior.
      selection = selection === null ? initialSelection(model) : selectionForModelChange(selection);
      const values = profileDisplayValues(model, selection.current);
      if (model.profiles.length === 0) {
        profileElement.innerHTML = "";
        profileElement.hidden = true;
      } else {
        profileElement.innerHTML = `
          <label class="field" for="${selectId}">
            <span>Perfil</span>
            <select id="${selectId}" data-role="profile">${optionsHtml(model, selection)}</select>
          </label>
        `;
        profileElement.hidden = false;
      }
      return { html: "", values };
    },
    attach(body, model, controls) {
      select = profileElement.querySelector<HTMLSelectElement>("[data-role='profile']");
      if (select === null || selection === null) {
        return;
      }
      const picker = select;
      picker.disabled = controls.isDisabled();
      picker.addEventListener("change", () => {
        if (controls.isDisabled() || selection === null) {
          return;
        }
        selection = selectionAfterPick(selection, picker.value);
        if (picker.value !== CUSTOM_PROFILE_ID) {
          controls.fillValues(profileDisplayValues(model, picker.value));
        }
        picker.innerHTML = optionsHtml(model, selection);
      });
      // El cuerpo persiste entre pintados; la rejilla se recrea y no acumula oyentes.
      body.querySelector(".field-grid")?.addEventListener("input", () => {
        if (selection === null) {
          return;
        }
        selection = selectionAfterEdit(model, selection, controls.readValues());
        picker.innerHTML = optionsHtml(model, selection);
      });
    },
    setDisabled(disabled) {
      if (select !== null) {
        select.disabled = disabled;
      }
    },
  };
}

export function createModelFields(idPrefix: string): ModelFields {
  const profileElement = document.createElement("div");
  profileElement.hidden = true;
  const catalog: CatalogFields<PriceModel, null> = createCatalogFields({
    idPrefix,
    role: "model",
    label: "Modelo",
    loadingText: "Cargando modelos…",
    emptyText: "No hay modelos disponibles.",
    errorText: "No se pudo cargar el catálogo de modelos",
    onRetry: () => void load(),
    extra: noExtraFields,
    block: createProfileBlock(idPrefix, profileElement),
    initialId: FORM_DEFAULT_MODEL_ID,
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
    profileElement,
    selected: () => catalog.selected(),
    read: () => catalog.read()?.parameters ?? null,
    showErrors: (errors) => catalog.showErrors(errors),
    focusField: (name) => catalog.focusField(name),
    setDisabled: (disabled) => catalog.setDisabled(disabled),
  };
}

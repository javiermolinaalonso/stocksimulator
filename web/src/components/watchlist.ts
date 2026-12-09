import type { SimulationSummary } from "../api/client";
import { REAL_TAG, isReal } from "../asset/source";
import { escapeHtml } from "../dom";
import { formatPercent, formatPrice, formatShortDate, trendClass } from "../format";

export interface Watchlist {
  element: HTMLElement;
  render(items: SimulationSummary[], selectedId: string | null): void;
}

export function createWatchlist(onSelect: (id: string) => void): Watchlist {
  const element = document.createElement("div");
  element.className = "watchlist";

  element.addEventListener("click", (event) => {
    const target = event.target;
    if (!(target instanceof Element)) {
      return;
    }
    const row = target.closest<HTMLElement>("[data-id]");
    const id = row?.dataset.id;
    if (id !== undefined) {
      onSelect(id);
    }
  });

  function render(items: SimulationSummary[], selectedId: string | null): void {
    if (items.length === 0) {
      element.innerHTML = `
        <p class="empty-state">
          Todavía no hay acciones. Genera o importa la primera con el formulario.
        </p>
      `;
      return;
    }

    element.innerHTML = items
      .map((item) => {
        const selected = item.id === selectedId;
        const tone = trendClass(item.changePercent);
        return `
          <button type="button" class="stock-row${selected ? " selected" : ""}"
                  data-id="${escapeHtml(item.id)}" aria-pressed="${String(selected)}">
            <span class="stock-top">
              <span class="stock-name">
                <span class="stock-ticker">${escapeHtml(item.ticker)}</span>${
                  isReal(item) ? `<span class="source-tag">${REAL_TAG}</span>` : ""
                }
              </span>
              <span class="trend ${tone}">${formatPercent(item.changePercent)}</span>
            </span>
            <span class="stock-bottom">
              <span class="stock-range">
                ${formatShortDate(item.firstDate)} → ${formatShortDate(item.lastDate)}
              </span>
              <span class="stock-price">${formatPrice(item.lastClose)}</span>
            </span>
          </button>
        `;
      })
      .join("");
  }

  return { element, render };
}

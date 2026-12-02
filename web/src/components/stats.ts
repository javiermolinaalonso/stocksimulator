import type { SimulationResponse } from "../api/client";
import { escapeHtml } from "../dom";
import { formatPercent, formatPrice, formatVolume, trendClass } from "../format";
import { candlesAt, seriesStats } from "../series";

export interface StatsPanel {
  element: HTMLElement;
  render(detail: SimulationResponse | null, pathIndex: number): void;
}

export function createStatsPanel(): StatsPanel {
  const element = document.createElement("section");
  element.className = "stats-panel";

  function render(detail: SimulationResponse | null, pathIndex: number): void {
    if (detail === null) {
      element.innerHTML = `<p class="empty-state">La ficha aparecerá al seleccionar una acción.</p>`;
      return;
    }

    const candles = candlesAt(detail.paths, pathIndex);
    const stats = seriesStats(candles);
    if (stats === null) {
      element.innerHTML = `<p class="empty-state">Esta simulación no tiene velas.</p>`;
      return;
    }

    element.innerHTML = `
      <header class="stats-head">
        <h2>Ficha</h2>
        <span class="pill">${escapeHtml(detail.ticker)}</span>
      </header>
      <dl class="stats-grid">
        ${stat("Cierre", formatPrice(stats.lastClose))}
        ${stat(
          "Cambio",
          `<span class="trend ${trendClass(stats.changePercent)}">${formatPercent(stats.changePercent)}</span>`,
        )}
        ${stat("Máximo", formatPrice(stats.high))}
        ${stat("Mínimo", formatPrice(stats.low))}
        ${stat("Vol. medio", formatVolume(stats.averageVolume))}
        ${stat("Sesiones", String(candles.length))}
        ${stat("Escenario", `${pathIndex + 1} / ${detail.paths.length}`)}
        ${stat("Semilla", String(detail.seed))}
        ${stat("Deriva", formatPercent(detail.annualDrift * 100))}
        ${stat("Volatilidad", formatPercent(detail.annualVolatility * 100))}
      </dl>
    `;
  }

  render(null, 0);

  return { element, render };
}

function stat(label: string, value: string): string {
  return `<div class="stat"><dt>${label}</dt><dd>${value}</dd></div>`;
}

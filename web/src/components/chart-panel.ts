import type { Candle, SimulationResponse } from "../api/client";
import { type ChartOverlay, OVERLAY_PALETTE_SIZE, sliceOverlay } from "../backtest/chart-overlay";
import { createCandlestickChart } from "../chart/candlestick";
import { query } from "../dom";
import { formatDate, formatPercent } from "../format";
import { candlesAt, seriesStats } from "../series";
import { realizedVolatilitySeries } from "../volatility";

export type RangeId = "1M" | "3M" | "6M" | "1A";

const RANGES: readonly RangeId[] = ["1M", "3M", "6M", "1A"];

const RANGE_DAYS: Record<RangeId, number> = {
  "1M": 21,
  "3M": 63,
  "6M": 126,
  "1A": 252,
};

export interface ChartPanel {
  element: HTMLElement;
  render(detail: SimulationResponse | null, pathIndex: number): void;
  setOverlay(overlay: ChartOverlay): void;
  redraw(): void;
}

const NO_OVERLAY: ChartOverlay = { lines: [], markers: [] };

export function createChartPanel(onPathChange: (index: number) => void): ChartPanel {
  const element = document.createElement("section");
  element.className = "panel chart-panel";
  element.innerHTML = `
    <header class="chart-head">
      <div class="chart-title">
        <h2 data-role="ticker">—</h2>
        <p data-role="meta">Selecciona una acción</p>
      </div>
      <div class="chart-controls">
        <label class="path-switch" data-role="path-wrap" hidden>
          <span>Escenario</span>
          <select data-role="path"></select>
        </label>
        <div class="range-switch" role="group" aria-label="Rango temporal">
          ${RANGES.map(
            (range) =>
              `<button type="button" data-range="${range}" aria-pressed="${String(range === "1A")}">${range}</button>`,
          ).join("")}
        </div>
      </div>
    </header>
    <div class="chart-frame">
      <div class="chart-host" data-role="host"></div>
      <div class="chart-tooltip" data-role="tooltip" hidden></div>
      <div class="chart-empty" data-role="empty">
        Genera una acción para ver su gráfico de velas.
      </div>
    </div>
    <footer class="chart-legend">
      <span class="legend-item"><i class="dot up"></i>Alcista</span>
      <span class="legend-item"><i class="dot down"></i>Bajista</span>
      <span class="legend-item"><i class="line volatility"></i>Vol. anualizada 21s</span>
      <span class="legend-item"><i class="line reference"></i>Vol. del modelo</span>
      <span data-role="overlay-legend" class="legend-overlay" hidden></span>
      <span class="legend-note">Calendario de lunes a viernes · datos sintéticos</span>
    </footer>
  `;

  const ticker = query<HTMLElement>(element, "[data-role='ticker']");
  const meta = query<HTMLElement>(element, "[data-role='meta']");
  const host = query<HTMLElement>(element, "[data-role='host']");
  const tooltip = query<HTMLElement>(element, "[data-role='tooltip']");
  const empty = query<HTMLElement>(element, "[data-role='empty']");
  const pathWrap = query<HTMLElement>(element, "[data-role='path-wrap']");
  const pathSelect = query<HTMLSelectElement>(element, "[data-role='path']");
  const overlayLegend = query<HTMLElement>(element, "[data-role='overlay-legend']");
  const chart = createCandlestickChart(host, tooltip);

  let overlay: ChartOverlay = NO_OVERLAY;
  let candles: Candle[] = [];
  let volatilities: (number | null)[] = [];
  let referenceVolatility = 0;
  let range: RangeId = "1A";

  pathSelect.addEventListener("change", () => {
    const index = Number(pathSelect.value);
    if (Number.isInteger(index)) {
      onPathChange(index);
    }
  });

  for (const button of element.querySelectorAll<HTMLButtonElement>("[data-range]")) {
    button.addEventListener("click", () => {
      const value = button.dataset.range;
      if (isRangeId(value)) {
        range = value;
        updateRangeButtons();
        applyRange();
      }
    });
  }

  function updateRangeButtons(): void {
    for (const button of element.querySelectorAll<HTMLButtonElement>("[data-range]")) {
      button.setAttribute("aria-pressed", String(button.dataset.range === range));
    }
  }

  function applyRange(): void {
    const start = Math.max(0, candles.length - RANGE_DAYS[range]);
    chart.setData(
      candles.slice(start),
      volatilities.slice(start),
      referenceVolatility,
      sliceOverlay(overlay, start),
    );
  }

  function setOverlay(next: ChartOverlay): void {
    overlay = next;
    renderOverlayLegend();
    if (candles.length > 0) {
      applyRange();
    }
  }

  function renderOverlayLegend(): void {
    overlayLegend.replaceChildren();
    overlayLegend.hidden = overlay.lines.length === 0 && overlay.markers.length === 0;
    for (const [index, line] of overlay.lines.entries()) {
      const item = document.createElement("span");
      item.className = "legend-item";
      const swatch = document.createElement("i");
      swatch.className = "line";
      swatch.style.background = `var(--chart-overlay-${(index % OVERLAY_PALETTE_SIZE) + 1})`;
      item.append(swatch, line.label);
      overlayLegend.append(item);
    }
    for (const [kind, glyph, label] of [
      ["buy", "▲", "Compra"],
      ["sell", "▼", "Venta"],
    ] as const) {
      if (overlay.markers.some((marker) => marker.kind === kind)) {
        const item = document.createElement("span");
        item.className = "legend-item";
        const mark = document.createElement("span");
        mark.className = `legend-marker ${kind}`;
        mark.setAttribute("aria-hidden", "true");
        mark.textContent = glyph;
        item.append(mark, label);
        overlayLegend.append(item);
      }
    }
  }

  function render(detail: SimulationResponse | null, pathIndex: number): void {
    const paths = detail?.paths ?? [];
    candles = candlesAt(paths, pathIndex);
    volatilities = realizedVolatilitySeries(candles);
    referenceVolatility = detail?.annualVolatility ?? 0;
    syncPathSelector(paths.length, pathIndex);
    const first = candles.at(0);
    const last = candles.at(-1);

    if (detail === null || first === undefined || last === undefined) {
      ticker.textContent = "—";
      meta.textContent = "Selecciona una acción";
      empty.hidden = false;
      chart.setData([], [], 0);
      return;
    }

    const stats = seriesStats(candles);
    const scenario = paths.length > 1 ? ` · Escenario ${pathIndex + 1}/${paths.length}` : "";
    ticker.textContent = detail.ticker;
    meta.textContent = `${formatDate(first.date)} → ${formatDate(last.date)} · ${
      stats === null ? "" : formatPercent(stats.changePercent)
    }${scenario}`;
    empty.hidden = true;
    applyRange();
  }

  function syncPathSelector(count: number, selected: number): void {
    pathWrap.hidden = count <= 1;
    if (count <= 1) {
      pathSelect.innerHTML = "";
      return;
    }
    pathSelect.innerHTML = Array.from(
      { length: count },
      (_, index) => `<option value="${index}">${index + 1} / ${count}</option>`,
    ).join("");
    pathSelect.value = String(selected);
  }

  render(null, 0);

  return { element, render, setOverlay, redraw: () => chart.redraw() };
}

function isRangeId(value: string | undefined): value is RangeId {
  return RANGES.some((range) => range === value);
}

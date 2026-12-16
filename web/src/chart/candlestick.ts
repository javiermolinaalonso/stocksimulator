import type { Candle } from "../api/client";
import {
  formatDate,
  formatMoney,
  formatPercent,
  formatPrice,
  formatShortDate,
  formatVolatility,
  formatVolume,
  trendClass,
} from "../format";
import {
  lineSegments,
  OVERLAY_PALETTE_SIZE,
  overlayColor,
  type ChartOverlay,
} from "../backtest/chart-overlay";
import { equityAt, equityDomain, hasEquity } from "../backtest/equity";
import { eventTooltip, type EventMarker } from "../events/calendar";
import { indexToX, priceDomain, priceTicks, priceToY, yToPrice } from "./scale";

const AXIS_WIDTH = 72;
const DATE_AXIS_HEIGHT = 24;
const TOP_PADDING = 16;
const VOLUME_RATIO = 0.12;
const VOLATILITY_RATIO = 0.16;
const EQUITY_RATIO = 0.2;
// Trazos distintos para que las tres curvas se distingan también sin color.
const EQUITY_DASHES: readonly (readonly number[])[] = [[], [7, 4], [2, 3]];
const PANEL_GAP = 6;
const GRID_LINES = 5;
const DATE_LABELS = 6;
const MIN_BODY_WIDTH = 1;
const MAX_BODY_WIDTH = 14;

interface Palette {
  background: string;
  grid: string;
  text: string;
  up: string;
  down: string;
  crosshair: string;
  volumeUp: string;
  volumeDown: string;
  volatility: string;
  reference: string;
  overlay: string[];
  buy: string;
  sell: string;
  contribution: string;
  event: string;
  equity: string[];
}

interface Layout {
  left: number;
  top: number;
  width: number;
  priceHeight: number;
  volumeTop: number;
  volumeHeight: number;
  volatilityTop: number;
  volatilityHeight: number;
  equityTop: number;
  equityHeight: number;
  bottom: number;
  candleWidth: number;
}

export interface CandlestickChart {
  setData(
    candles: Candle[],
    volatilities?: readonly (number | null)[],
    referenceVolatility?: number,
    overlay?: ChartOverlay,
    events?: readonly EventMarker[],
  ): void;
  redraw(): void;
  destroy(): void;
}

function requireContext(canvas: HTMLCanvasElement): CanvasRenderingContext2D {
  const context = canvas.getContext("2d");
  if (context === null) {
    throw new Error("Canvas 2D no disponible");
  }
  return context;
}

export function createCandlestickChart(host: HTMLElement, tooltip: HTMLElement): CandlestickChart {
  const canvas = document.createElement("canvas");
  canvas.className = "chart-canvas";
  host.append(canvas);

  const context = requireContext(canvas);

  let candles: Candle[] = [];
  let volatilities: readonly (number | null)[] = [];
  let referenceVolatility = 0;
  let overlay: ChartOverlay = { lines: [], markers: [] };
  let events: readonly EventMarker[] = [];
  let hoverIndex: number | null = null;
  let hoverY: number | null = null;

  const observer = new ResizeObserver(() => draw());
  observer.observe(host);

  canvas.addEventListener("pointermove", onPointerMove);
  canvas.addEventListener("pointerleave", onPointerLeave);

  function onPointerMove(event: PointerEvent): void {
    const rect = canvas.getBoundingClientRect();
    const x = event.clientX - rect.left;
    const y = event.clientY - rect.top;
    const layout = plotLayout();

    if (candles.length === 0 || x < layout.left || x > layout.left + layout.width) {
      clearHover();
      return;
    }

    const index = Math.floor((x - layout.left) / layout.candleWidth);
    hoverIndex = Math.min(candles.length - 1, Math.max(0, index));
    hoverY = y;
    draw();
  }

  function onPointerLeave(): void {
    clearHover();
  }

  function clearHover(): void {
    hoverIndex = null;
    hoverY = null;
    tooltip.hidden = true;
    draw();
  }

  function plotLayout(): Layout {
    const width = Math.max(1, host.clientWidth);
    const height = Math.max(1, host.clientHeight);
    const left = 8;
    const plotWidth = Math.max(1, width - left - AXIS_WIDTH);
    const usableHeight = Math.max(1, height - TOP_PADDING - DATE_AXIS_HEIGHT);
    const volumeHeight = usableHeight * VOLUME_RATIO;
    const volatilityHeight = usableHeight * VOLATILITY_RATIO;
    const equityHeight = showsEquity() ? usableHeight * EQUITY_RATIO : 0;
    const equityGap = equityHeight > 0 ? PANEL_GAP : 0;
    const priceHeight = Math.max(
      1,
      usableHeight - volumeHeight - volatilityHeight - equityHeight - PANEL_GAP * 2 - equityGap,
    );
    const volumeTop = TOP_PADDING + priceHeight + PANEL_GAP;
    const volatilityTop = volumeTop + volumeHeight + PANEL_GAP;
    const equityTop = volatilityTop + volatilityHeight + equityGap;

    return {
      left,
      top: TOP_PADDING,
      width: plotWidth,
      priceHeight,
      volumeTop,
      volumeHeight,
      volatilityTop,
      volatilityHeight,
      equityTop,
      equityHeight,
      bottom: equityTop + equityHeight,
      candleWidth: plotWidth / Math.max(candles.length, 1),
    };
  }

  function showsEquity(): boolean {
    return hasEquity(overlay.equity);
  }

  function draw(): void {
    const width = Math.max(1, host.clientWidth);
    const height = Math.max(1, host.clientHeight);
    const ratio = window.devicePixelRatio || 1;

    if (
      canvas.width !== Math.round(width * ratio) ||
      canvas.height !== Math.round(height * ratio)
    ) {
      canvas.width = Math.round(width * ratio);
      canvas.height = Math.round(height * ratio);
    }

    context.setTransform(ratio, 0, 0, ratio, 0, 0);
    const palette = readPalette();
    context.fillStyle = palette.background;
    context.fillRect(0, 0, width, height);

    if (candles.length === 0) {
      return;
    }

    const layout = plotLayout();
    const domain = priceDomain(candles);
    drawGrid(layout, domain, palette);
    drawEvents(layout, palette);
    drawCandles(layout, domain, palette);
    drawOverlayLines(layout, domain, palette);
    drawMarkers(layout, domain, palette);
    drawVolume(layout, palette);
    drawVolatility(layout, palette);
    drawEquity(layout, palette);
    drawLastPrice(layout, domain, palette);
    drawDateAxis(layout, palette);

    if (hoverIndex !== null && hoverY !== null) {
      drawCrosshair(layout, domain, palette);
    }
  }

  function drawGrid(layout: Layout, domain: { min: number; max: number }, palette: Palette): void {
    context.strokeStyle = palette.grid;
    context.lineWidth = 1;
    context.font = "11px ui-monospace, SFMono-Regular, Menlo, monospace";
    context.textBaseline = "middle";
    context.textAlign = "left";

    for (const price of priceTicks(domain, GRID_LINES)) {
      const y = Math.round(priceToY(price, domain, layout.top, layout.priceHeight)) + 0.5;
      context.beginPath();
      context.moveTo(layout.left, y);
      context.lineTo(layout.left + layout.width, y);
      context.stroke();
      context.fillStyle = palette.text;
      context.fillText(formatPrice(price), layout.left + layout.width + 8, y);
    }
  }

  function drawCandles(
    layout: Layout,
    domain: { min: number; max: number },
    palette: Palette,
  ): void {
    const bodyWidth = Math.max(MIN_BODY_WIDTH, Math.min(MAX_BODY_WIDTH, layout.candleWidth * 0.62));

    for (const [index, candle] of candles.entries()) {
      const x = indexToX(index, candles.length, layout.left, layout.width);
      const color = candle.close >= candle.open ? palette.up : palette.down;
      const high = priceToY(candle.high, domain, layout.top, layout.priceHeight);
      const low = priceToY(candle.low, domain, layout.top, layout.priceHeight);
      const open = priceToY(candle.open, domain, layout.top, layout.priceHeight);
      const close = priceToY(candle.close, domain, layout.top, layout.priceHeight);

      context.strokeStyle = color;
      context.lineWidth = 1;
      context.beginPath();
      context.moveTo(x, high);
      context.lineTo(x, low);
      context.stroke();

      context.fillStyle = color;
      const bodyTop = Math.min(open, close);
      const bodyHeight = Math.max(1, Math.abs(close - open));
      context.fillRect(x - bodyWidth / 2, bodyTop, bodyWidth, bodyHeight);
    }
  }

  function drawEvents(layout: Layout, palette: Palette): void {
    const visible = events.filter((marker) => marker.index < candles.length);
    if (visible.length === 0) {
      return;
    }
    context.save();
    context.strokeStyle = palette.event;
    context.globalAlpha = 0.45;
    context.lineWidth = 1;
    context.setLineDash([2, 3]);
    for (const marker of visible) {
      const x = Math.round(indexToX(marker.index, candles.length, layout.left, layout.width)) + 0.5;
      context.beginPath();
      context.moveTo(x, layout.top);
      context.lineTo(x, layout.top + layout.priceHeight);
      context.stroke();
    }
    context.restore();

    context.save();
    context.fillStyle = palette.event;
    context.font = "bold 11px ui-sans-serif, system-ui, sans-serif";
    context.textAlign = "center";
    context.textBaseline = "top";
    for (const marker of visible) {
      const x = indexToX(marker.index, candles.length, layout.left, layout.width);
      // Pegada al borde para que una etiqueta ancha («R·M») no se salga del área del gráfico.
      const half = context.measureText(marker.label).width / 2;
      const clamped = Math.min(Math.max(x, layout.left + half), layout.left + layout.width - half);
      context.fillText(marker.label, clamped, layout.top + 2);
    }
    context.restore();
  }

  function drawOverlayLines(
    layout: Layout,
    domain: { min: number; max: number },
    palette: Palette,
  ): void {
    if (overlay.lines.length === 0) {
      return;
    }
    context.save();
    // Una línea fuera del dominio de precios no debe invadir los paneles de volumen y volatilidad.
    context.beginPath();
    context.rect(layout.left, layout.top, layout.width, layout.priceHeight);
    context.clip();
    context.lineWidth = 1.5;
    for (const [lineIndex, line] of overlay.lines.entries()) {
      context.strokeStyle = overlayColor(lineIndex, palette.overlay);
      for (const segment of lineSegments(line.values)) {
        context.beginPath();
        for (const [position, point] of segment.entries()) {
          const x = indexToX(point.index, candles.length, layout.left, layout.width);
          const y = priceToY(point.value, domain, layout.top, layout.priceHeight);
          if (position === 0) {
            context.moveTo(x, y);
          } else {
            context.lineTo(x, y);
          }
        }
        context.stroke();
      }
    }
    context.restore();
  }

  function drawMarkers(
    layout: Layout,
    domain: { min: number; max: number },
    palette: Palette,
  ): void {
    if (overlay.markers.length === 0) {
      return;
    }
    context.font = "13px ui-sans-serif, system-ui, sans-serif";
    context.textAlign = "center";
    for (const marker of overlay.markers) {
      const candle = candles[marker.index];
      if (candle === undefined) {
        continue;
      }
      const x = indexToX(marker.index, candles.length, layout.left, layout.width);
      if (marker.kind === "contribution") {
        context.fillStyle = palette.contribution;
        context.textBaseline = "bottom";
        context.fillText("◆", x, layout.top + layout.priceHeight - 2);
      } else if (marker.kind === "buy") {
        context.fillStyle = palette.buy;
        context.textBaseline = "top";
        const low = priceToY(candle.low, domain, layout.top, layout.priceHeight);
        context.fillText("▲", x, low + 3);
      } else {
        context.fillStyle = palette.sell;
        context.textBaseline = "bottom";
        const high = priceToY(candle.high, domain, layout.top, layout.priceHeight);
        context.fillText("▼", x, high - 3);
      }
    }
  }

  function drawVolume(layout: Layout, palette: Palette): void {
    const maxVolume = candles.reduce((max, candle) => Math.max(max, candle.volume), 1);
    const bodyWidth = Math.max(MIN_BODY_WIDTH, Math.min(MAX_BODY_WIDTH, layout.candleWidth * 0.62));

    for (const [index, candle] of candles.entries()) {
      const x = indexToX(index, candles.length, layout.left, layout.width);
      const height = (candle.volume / maxVolume) * layout.volumeHeight;
      context.fillStyle = candle.close >= candle.open ? palette.volumeUp : palette.volumeDown;
      context.fillRect(
        x - bodyWidth / 2,
        layout.volumeTop + layout.volumeHeight - height,
        bodyWidth,
        height,
      );
    }
  }

  function drawPanelFrame(
    layout: Layout,
    palette: Palette,
    top: number,
    height: number,
    maxLabel: string,
    minLabel: string,
  ): void {
    context.strokeStyle = palette.grid;
    context.lineWidth = 1;
    context.beginPath();
    context.moveTo(layout.left, Math.round(top) + 0.5);
    context.lineTo(layout.left + layout.width, Math.round(top) + 0.5);
    context.stroke();

    context.fillStyle = palette.text;
    context.font = "10px ui-monospace, SFMono-Regular, Menlo, monospace";
    context.textAlign = "left";
    context.textBaseline = "middle";
    // "$100.000,00" a 10px roza los 64px útiles del eje: maxWidth comprime en vez de cortar.
    const labelWidth = AXIS_WIDTH - 10;
    context.fillText(maxLabel, layout.left + layout.width + 8, top + 2, labelWidth);
    context.fillText(minLabel, layout.left + layout.width + 8, top + height, labelWidth);
  }

  function drawVolatility(layout: Layout, palette: Palette): void {
    const highest = volatilities.reduce<number>(
      (max, value) => (value === null ? max : Math.max(max, value)),
      Math.max(referenceVolatility, 0.01),
    );
    const domain = { min: 0, max: highest * 1.15 };
    const top = layout.volatilityTop;
    const height = layout.volatilityHeight;

    drawPanelFrame(layout, palette, top, height, formatVolatility(domain.max), formatVolatility(0));

    if (referenceVolatility > 0) {
      const y = priceToY(referenceVolatility, domain, top, height);
      context.strokeStyle = palette.reference;
      context.setLineDash([4, 4]);
      context.beginPath();
      context.moveTo(layout.left, y);
      context.lineTo(layout.left + layout.width, y);
      context.stroke();
      context.setLineDash([]);
    }

    context.strokeStyle = palette.volatility;
    context.lineWidth = 1.5;
    context.beginPath();
    let drawing = false;
    for (let index = 0; index < volatilities.length; index++) {
      const value = volatilities[index];
      if (value === null || value === undefined) {
        drawing = false;
        continue;
      }
      const x = indexToX(index, candles.length, layout.left, layout.width);
      const y = priceToY(value, domain, top, height);
      if (drawing) {
        context.lineTo(x, y);
      } else {
        context.moveTo(x, y);
        drawing = true;
      }
    }
    context.stroke();
  }

  function drawEquity(layout: Layout, palette: Palette): void {
    const equity = overlay.equity;
    if (!hasEquity(equity)) {
      return;
    }
    const domain = equityDomain(equity);
    const top = layout.equityTop;
    const height = layout.equityHeight;

    drawPanelFrame(layout, palette, top, height, formatMoney(domain.max), formatMoney(domain.min));

    context.save();
    context.beginPath();
    context.rect(layout.left, top, layout.width, height);
    context.clip();
    context.lineWidth = 1.5;
    for (const [seriesIndex, series] of [
      equity.strategy,
      equity.dca,
      equity.contributed,
    ].entries()) {
      context.strokeStyle = palette.equity[seriesIndex] ?? palette.text;
      context.setLineDash([...(EQUITY_DASHES[seriesIndex] ?? [])]);
      context.beginPath();
      for (const [index, value] of series.entries()) {
        const x = indexToX(index, candles.length, layout.left, layout.width);
        const y = priceToY(value, domain, top, height);
        if (index === 0) {
          context.moveTo(x, y);
        } else {
          context.lineTo(x, y);
        }
      }
      context.stroke();
    }
    context.restore();
  }

  function drawLastPrice(
    layout: Layout,
    domain: { min: number; max: number },
    palette: Palette,
  ): void {
    const last = candles.at(-1);
    if (last === undefined) {
      return;
    }

    const y = Math.round(priceToY(last.close, domain, layout.top, layout.priceHeight)) + 0.5;
    context.strokeStyle = palette.crosshair;
    context.setLineDash([4, 4]);
    context.beginPath();
    context.moveTo(layout.left, y);
    context.lineTo(layout.left + layout.width, y);
    context.stroke();
    context.setLineDash([]);

    drawPriceBadge(y, last.close, layout, palette);
  }

  function drawPriceBadge(y: number, price: number, layout: Layout, palette: Palette): void {
    const left = layout.left + layout.width + 2;
    context.fillStyle = palette.text;
    context.fillRect(left, y - 9, AXIS_WIDTH - 6, 18);
    context.fillStyle = palette.background;
    context.font = "11px ui-monospace, SFMono-Regular, Menlo, monospace";
    context.textAlign = "left";
    context.textBaseline = "middle";
    context.fillText(formatPrice(price), left + 6, y);
  }

  function drawDateAxis(layout: Layout, palette: Palette): void {
    const count = candles.length;
    const step = Math.max(1, Math.floor((count - 1) / (DATE_LABELS - 1)));
    context.fillStyle = palette.text;
    context.font = "11px ui-monospace, SFMono-Regular, Menlo, monospace";
    context.textAlign = "center";
    context.textBaseline = "bottom";

    for (let index = 0; index < count; index += step) {
      const candle = candles[index];
      if (candle === undefined) {
        continue;
      }
      const x = indexToX(index, count, layout.left, layout.width);
      context.fillText(formatShortDate(candle.date), x, layout.bottom + DATE_AXIS_HEIGHT - 4);
    }
  }

  function drawCrosshair(
    layout: Layout,
    domain: { min: number; max: number },
    palette: Palette,
  ): void {
    if (hoverIndex === null || hoverY === null) {
      return;
    }
    const candle = candles[hoverIndex];
    if (candle === undefined) {
      return;
    }

    const x = indexToX(hoverIndex, candles.length, layout.left, layout.width);
    context.strokeStyle = palette.crosshair;
    context.setLineDash([3, 3]);
    context.lineWidth = 1;

    context.beginPath();
    context.moveTo(x, layout.top);
    context.lineTo(x, layout.bottom);
    context.stroke();
    context.setLineDash([]);

    if (hoverY >= layout.top && hoverY <= layout.top + layout.priceHeight) {
      context.setLineDash([3, 3]);
      context.beginPath();
      context.moveTo(layout.left, hoverY);
      context.lineTo(layout.left + layout.width, hoverY);
      context.stroke();
      context.setLineDash([]);
      drawPriceBadge(
        hoverY,
        yToPrice(hoverY, domain, layout.top, layout.priceHeight),
        layout,
        palette,
      );
    }
    updateTooltip(candle, hoverIndex, x, layout);
  }

  function updateTooltip(candle: Candle, index: number, x: number, layout: Layout): void {
    const previous = candles[Math.max(0, index - 1)];
    const change = previous === undefined ? 0 : (candle.close / previous.close - 1) * 100;
    const tone = trendClass(change);

    const volatility = volatilities[index];
    const equityRows = overlay.equity === undefined ? null : equityAt(overlay.equity, index);
    const equityHtml =
      equityRows === null
        ? ""
        : `<dl class="chart-tooltip-grid chart-tooltip-equity" aria-label="Patrimonio">${equityRows
            .map((row) => `<div><dt>${row.label}</dt><dd>${row.value}</dd></div>`)
            .join("")}</dl>`;
    const eventLabel = eventTooltip(events, index);
    const eventHtml =
      eventLabel === null
        ? ""
        : `<div class="chart-tooltip-event"><span>Eventos</span><span>${eventLabel}</span></div>`;
    tooltip.innerHTML = `
      <div class="chart-tooltip-date">${formatDate(candle.date)}</div>
      <dl class="chart-tooltip-grid">
        <div><dt>A</dt><dd>${formatPrice(candle.open)}</dd></div>
        <div><dt>Máx</dt><dd>${formatPrice(candle.high)}</dd></div>
        <div><dt>Mín</dt><dd>${formatPrice(candle.low)}</dd></div>
        <div><dt>C</dt><dd>${formatPrice(candle.close)}</dd></div>
        <div class="chart-tooltip-wide"><dt>Vol. anual</dt><dd>${
          volatility === null || volatility === undefined ? "—" : formatVolatility(volatility)
        }</dd></div>
      </dl>
      ${equityHtml}
      ${eventHtml}
      <div class="chart-tooltip-footer">
        <span class="trend ${tone}">${formatPercent(change)}</span>
        <span>Volumen ${formatVolume(candle.volume)}</span>
      </div>
    `;

    tooltip.hidden = false;
    const tooltipWidth = 196;
    const left = Math.min(x + 18, layout.left + layout.width - tooltipWidth);
    tooltip.style.left = `${Math.max(layout.left, left)}px`;
    tooltip.style.top = `${layout.top + 8}px`;
  }

  function readPalette(): Palette {
    const style = getComputedStyle(host);
    const read = (name: string, fallback: string): string =>
      style.getPropertyValue(name).trim() || fallback;

    return {
      background: read("--chart-bg", "#0b0f14"),
      grid: read("--chart-grid", "#1e2833"),
      text: read("--chart-text", "#94a3b8"),
      up: read("--chart-up", "#26a69a"),
      down: read("--chart-down", "#ef5350"),
      crosshair: read("--chart-crosshair", "#94a3b8"),
      volumeUp: read("--chart-volume-up", "rgba(38, 166, 154, 0.35)"),
      volumeDown: read("--chart-volume-down", "rgba(239, 83, 80, 0.35)"),
      volatility: read("--chart-volatility", "#60a5fa"),
      reference: read("--chart-reference", "#f59e0b"),
      overlay: [read("--chart-overlay-1", "#c084fc"), read("--chart-overlay-2", "#f472b6")].slice(
        0,
        OVERLAY_PALETTE_SIZE,
      ),
      buy: read("--chart-buy", "#34d399"),
      sell: read("--chart-sell", "#ff7a76"),
      contribution: read("--chart-contribution", "#38bdf8"),
      event: read("--chart-event", "#fbbf24"),
      equity: [
        read("--chart-equity-strategy", "#34d399"),
        read("--chart-equity-dca", "#fbbf24"),
        read("--chart-equity-contributed", "#94a3b8"),
      ],
    };
  }

  function setData(
    next: Candle[],
    nextVolatilities: readonly (number | null)[] = [],
    nextReferenceVolatility = 0,
    nextOverlay: ChartOverlay = { lines: [], markers: [] },
    nextEvents: readonly EventMarker[] = [],
  ): void {
    overlay = nextOverlay;
    events = nextEvents;
    candles = next;
    volatilities = nextVolatilities;
    referenceVolatility = nextReferenceVolatility;
    hoverIndex = null;
    hoverY = null;
    tooltip.hidden = true;
    draw();
  }

  function redraw(): void {
    draw();
  }

  function destroy(): void {
    observer.disconnect();
    canvas.removeEventListener("pointermove", onPointerMove);
    canvas.removeEventListener("pointerleave", onPointerLeave);
    canvas.remove();
  }

  draw();

  return { setData, redraw, destroy };
}

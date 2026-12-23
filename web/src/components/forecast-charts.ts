import type { Candle } from "../api/client";
import { indexToX, priceTicks, priceToY, type PriceDomain } from "../chart/scale";
import {
  priceFanGeometry,
  visibleHistory,
  volatilityFanGeometry,
  type Band,
  type FanPoint,
  type FanStep,
} from "../forecast/fan";
import { formatDate, formatPrice, formatVolatility } from "../format";
import { DEFAULT_VOLATILITY_WINDOW, realizedVolatilitySeries } from "../volatility";
import { figure, label, legend, legendItem, line, svgElement } from "./statistics-charts";

const WIDTH = 960;
const PRICE_HEIGHT = 360;
const VOLATILITY_HEIGHT = 260;
// El margen izquierdo admite las etiquetas con la fuente ampliada de pantallas estrechas.
const MARGIN = { left: 76, right: 12, top: 14, bottom: 34 };
const PLOT_WIDTH = WIDTH - MARGIN.left - MARGIN.right;
const Y_TICKS = 5;
const MAX_BODY_WIDTH = 14;
// Por debajo de esta distancia al borde, la fecha del corte y la final se pisarían.
const MIN_LABEL_GAP = 210;

interface Fan {
  median: FanPoint[];
  outerBand: FanPoint[];
  innerBand: FanPoint[];
}

interface ChartSpec {
  title: string;
  height: number;
  domain: PriceDomain;
  dates: string[];
  steps: readonly FanStep[];
  pick: (step: FanStep) => Band;
  format: (value: number) => string;
}

interface Chart {
  svg: SVGSVGElement;
  plot: SVGGElement;
  plotHeight: number;
}

function points(list: readonly FanPoint[]): string {
  return list.map((point) => `${point.x},${point.y}`).join(" ");
}

// Un solo punto no traza ninguna polilínea, así que se marca con un círculo.
function series(list: readonly FanPoint[], className: string): SVGElement {
  const [first] = list;
  if (list.length === 1 && first !== undefined) {
    return svgElement("circle", {
      cx: first.x,
      cy: first.y,
      r: 3,
      class: `${className} forecast-dot`,
    });
  }
  return svgElement("polyline", { points: points(list), class: className });
}

function description({ dates, steps, pick, format }: ChartSpec): string {
  const cut = dates.at(-1);
  const from = cut === undefined ? "" : `Corte ${formatDate(cut)}`;
  const last = steps.at(-1);
  if (last === undefined) {
    return `${from}, sin predicción.`;
  }
  const band = pick(last);
  return `${from}, horizonte de ${steps.length} sesiones. Rango 5–95 % el ${formatDate(last.date)}: de ${format(band.p5)} a ${format(band.p95)}.`;
}

function createChart(spec: ChartSpec): Chart {
  const plotHeight = spec.height - MARGIN.top - MARGIN.bottom;
  const svg = svgElement("svg", {
    viewBox: `0 0 ${WIDTH} ${spec.height}`,
    class: "stat-chart forecast-chart",
    role: "img",
    "aria-label": `${spec.title}. ${description(spec)}`,
    preserveAspectRatio: "xMidYMid meet",
  });
  const plot = svgElement("g", { transform: `translate(${MARGIN.left} ${MARGIN.top})` });
  svg.append(plot);

  for (const value of priceTicks(spec.domain, Y_TICKS)) {
    const y = priceToY(value, spec.domain, 0, plotHeight);
    plot.append(line(0, y, PLOT_WIDTH, y, "stat-chart-grid"));
    plot.append(label(-8, y + 4, "end", spec.format(value)));
  }
  plot.append(line(0, plotHeight, PLOT_WIDTH, plotHeight, "stat-chart-axis"));
  return { svg, plot, plotHeight };
}

function cutX(spec: ChartSpec): number {
  return indexToX(spec.dates.length - 1, spec.dates.length + spec.steps.length, 0, PLOT_WIDTH);
}

function drawDates({ plot, plotHeight }: Chart, spec: ChartSpec): void {
  const y = plotHeight + 24;
  const x = cutX(spec);
  const first = spec.dates[0];
  const cut = spec.dates.at(-1);
  const end = spec.steps.at(-1);
  const crowded = PLOT_WIDTH - x < MIN_LABEL_GAP;
  if (first !== undefined && spec.dates.length > 1) {
    plot.append(label(0, y, "start", formatDate(first)));
  }
  if (cut !== undefined) {
    plot.append(label(x, y, crowded ? "end" : "middle", formatDate(cut)));
  }
  if (end !== undefined && !crowded) {
    plot.append(label(PLOT_WIDTH, y, "end", formatDate(end.date)));
  }
}

function drawFan({ plot }: Chart, fan: Fan): void {
  if (fan.median.length === 0) {
    return;
  }
  plot.append(
    svgElement("polygon", { points: points(fan.outerBand), class: "forecast-band-outer" }),
    svgElement("polygon", { points: points(fan.innerBand), class: "forecast-band-inner" }),
    series(fan.median, "forecast-median"),
  );
}

// Va encima de todo: la columna de cada sesión es la zona que muestra sus percentiles.
function drawOverlay({ plot, plotHeight }: Chart, spec: ChartSpec): void {
  const x = cutX(spec);
  plot.append(line(x, 0, x, plotHeight, "forecast-cut"));
  const slots = spec.dates.length + spec.steps.length;
  const width = PLOT_WIDTH / slots;
  spec.steps.forEach((step, index) => {
    const band = spec.pick(step);
    const column = svgElement("rect", {
      x: (spec.dates.length + index) * width,
      y: 0,
      width,
      height: plotHeight,
      class: "forecast-session",
    });
    const values = [
      `5 %: ${spec.format(band.p5)}`,
      `25 %: ${spec.format(band.p25)}`,
      `Mediana: ${spec.format(band.p50)}`,
      `75 %: ${spec.format(band.p75)}`,
      `95 %: ${spec.format(band.p95)}`,
    ].join(" · ");
    column.append(svgElement("title", {}, `${formatDate(step.date)} · ${values}`));
    plot.append(column);
  });
}

function fanLegend(steps: readonly FanStep[]): HTMLElement[] {
  const cut = legendItem("swatch-cut", "Corte");
  if (steps.length === 0) {
    return [cut];
  }
  return [
    legendItem("swatch-median", "Mediana"),
    legendItem("swatch-inner", "25–75 %"),
    legendItem("swatch-outer", "5–95 %"),
    cut,
  ];
}

export function createPriceFanChart(
  candles: Candle[],
  steps: readonly FanStep[],
): HTMLElement | null {
  const visible = visibleHistory(candles);
  const plotHeight = PRICE_HEIGHT - MARGIN.top - MARGIN.bottom;
  const geometry = priceFanGeometry(visible, steps, PLOT_WIDTH, plotHeight);
  if (geometry === null) {
    return null;
  }
  const spec: ChartSpec = {
    title: "Precio",
    height: PRICE_HEIGHT,
    domain: geometry.domain,
    dates: visible.map((candle) => candle.date),
    steps,
    pick: (step) => step.price,
    format: formatPrice,
  };
  const chart = createChart(spec);
  const slot = PLOT_WIDTH / (visible.length + steps.length);
  const bodyWidth = Math.min(Math.max(slot * 0.7, 1), MAX_BODY_WIDTH);

  geometry.candles.forEach((candle) => {
    const direction = candle.closeY <= candle.openY ? "forecast-up" : "forecast-down";
    chart.plot.append(
      line(candle.x, candle.highY, candle.x, candle.lowY, `forecast-wick ${direction}`),
      svgElement("rect", {
        x: candle.x - bodyWidth / 2,
        y: Math.min(candle.openY, candle.closeY),
        width: bodyWidth,
        height: Math.max(Math.abs(candle.closeY - candle.openY), 1),
        class: direction,
      }),
    );
  });
  drawFan(chart, geometry);
  drawDates(chart, spec);
  drawOverlay(chart, spec);
  return figure(spec.title, chart.svg, legend(...fanLegend(steps)));
}

export function createVolatilityFanChart(
  candles: Candle[],
  steps: readonly FanStep[],
): HTMLElement | null {
  const visible = visibleHistory(candles);
  // Se calcula sobre toda la historia antes de recortar para no perder el inicio de la ventana.
  const history = realizedVolatilitySeries(candles).slice(candles.length - visible.length);
  const plotHeight = VOLATILITY_HEIGHT - MARGIN.top - MARGIN.bottom;
  const geometry = volatilityFanGeometry(history, steps, PLOT_WIDTH, plotHeight);
  if (geometry === null || (geometry.history.length === 0 && steps.length === 0)) {
    return null;
  }
  const spec: ChartSpec = {
    title: "Volatilidad anualizada",
    height: VOLATILITY_HEIGHT,
    domain: geometry.domain,
    dates: visible.map((candle) => candle.date),
    steps,
    pick: (step) => step.volatility,
    format: formatVolatility,
  };
  const chart = createChart(spec);

  drawFan(chart, geometry);
  for (const segment of geometry.history) {
    chart.plot.append(series(segment, "forecast-realized"));
  }
  drawDates(chart, spec);
  drawOverlay(chart, spec);
  const realized = legendItem(
    "swatch-realized",
    `Volatilidad realizada (${DEFAULT_VOLATILITY_WINDOW} sesiones)`,
  );
  return figure(spec.title, chart.svg, legend(realized, ...fanLegend(steps)));
}

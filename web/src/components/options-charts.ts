import type { OptionChain, OptionExpiry } from "../api/client";
import { formatDate, formatPrice, formatVolatility } from "../format";
import { atmStrike, tenorLabel } from "../options/chain";
import {
  atmTermStructure,
  lineChartGeometry,
  smilePoints,
  type LineChartGeometry,
} from "../options/charts";
import {
  HEIGHT,
  PLOT_HEIGHT,
  PLOT_WIDTH,
  WIDTH,
  figure,
  frame,
  label,
  legend,
  legendItem,
  line,
  svgElement,
} from "./statistics-charts";

const POINT_RADIUS = 3;
const HIGHLIGHT_RADIUS = 5;

interface LineChartOptions {
  title: string;
  description: string;
  axisTitle: string;
  formatX: (value: number) => string;
  pointTitles: string[];
  highlighted: boolean[];
  items: HTMLElement[];
}

function drawLineChart(geometry: LineChartGeometry, options: LineChartOptions): HTMLElement {
  const { svg, plot } = frame(options.title, options.description);

  for (const tick of geometry.yTicks) {
    plot.append(line(0, tick.y, PLOT_WIDTH, tick.y, "stat-chart-grid"));
    plot.append(label(-6, tick.y + 4, "end", formatVolatility(tick.value)));
  }
  plot.append(line(0, PLOT_HEIGHT, PLOT_WIDTH, PLOT_HEIGHT, "stat-chart-axis"));
  geometry.xTicks.forEach((tick, index) => {
    const anchor = index === geometry.xTicks.length - 1 ? "end" : "middle";
    plot.append(line(tick.x, PLOT_HEIGHT, tick.x, PLOT_HEIGHT + 5, "stat-chart-axis"));
    plot.append(label(tick.x, PLOT_HEIGHT + 20, anchor, options.formatX(tick.value)));
  });
  if (geometry.markerX !== null) {
    plot.append(line(geometry.markerX, 0, geometry.markerX, PLOT_HEIGHT, "opt-chart-spot"));
  }
  const polyline = geometry.points.map((p) => `${p.x},${p.y}`).join(" ");
  plot.append(svgElement("polyline", { points: polyline, class: "opt-chart-line" }));
  geometry.points.forEach((point, index) => {
    const highlighted = options.highlighted[index] === true;
    const circle = svgElement("circle", {
      cx: point.x,
      cy: point.y,
      r: highlighted ? HIGHLIGHT_RADIUS : POINT_RADIUS,
      class: highlighted ? "opt-chart-point opt-chart-point-highlight" : "opt-chart-point",
    });
    circle.append(svgElement("title", {}, options.pointTitles[index] ?? ""));
    plot.append(circle);
  });
  svg.append(label(WIDTH / 2, HEIGHT - 2, "middle", options.axisTitle));
  return figure(options.title, svg, legend(...options.items));
}

export function createSmileChart(expiry: OptionExpiry, spot: number): HTMLElement | null {
  const points = smilePoints(expiry, spot);
  const geometry = lineChartGeometry(points, PLOT_WIDTH, PLOT_HEIGHT, spot);
  if (geometry === null) {
    return null;
  }
  const atm = atmStrike(expiry.strikes, spot);
  return drawLineChart(geometry, {
    title: `Sonrisa de volatilidad · ${formatDate(expiry.expiry)}`,
    description: `IV frente a strike de ${points.length} strikes; spot ${formatPrice(spot)}.`,
    axisTitle: "Strike",
    formatX: formatPrice,
    pointTitles: points.map((p) => `Strike ${formatPrice(p.x)}: IV ${formatVolatility(p.iv)}`),
    highlighted: points.map((p) => p.x === atm),
    items: [
      legendItem("swatch-line", "IV del contrato OTM"),
      legendItem("swatch-point", "Strike ATM"),
      legendItem("swatch-spot", `Spot ${formatPrice(spot)}`),
    ],
  });
}

export function createTermStructureChart(
  chain: OptionChain,
  selectedExpiry: string,
): HTMLElement | null {
  const points = atmTermStructure(chain);
  const geometry = lineChartGeometry(points, PLOT_WIDTH, PLOT_HEIGHT, null);
  if (geometry === null) {
    return null;
  }
  return drawLineChart(geometry, {
    title: "IV ATM por plazo",
    description: `IV ATM de ${points.length} vencimientos.`,
    axisTitle: "Días hasta el vencimiento",
    formatX: (value) => `${Math.round(value)} d`,
    pointTitles: points.map(
      (p) =>
        `${formatDate(p.expiry)} · ${tenorLabel(p.tenor)} · ${Math.round(p.x)} d: IV ${formatVolatility(p.iv)}`,
    ),
    highlighted: points.map((p) => p.expiry === selectedExpiry),
    items: [legendItem("swatch-line", "IV ATM"), legendItem("swatch-point", "Vencimiento elegido")],
  });
}

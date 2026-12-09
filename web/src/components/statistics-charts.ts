import type { Correlogram, StatisticsBin } from "../api/client";
import { correlogramGeometry, histogramGeometry } from "../statistics/charts";
import { correlogramTitle, histogramTitle } from "../statistics/report";
import { formatVolatility } from "../format";

const SVG_NS = "http://www.w3.org/2000/svg";
const WIDTH = 560;
const HEIGHT = 262;
const MARGIN = { left: 56, right: 12, top: 14, bottom: 46 };
const PLOT_WIDTH = WIDTH - MARGIN.left - MARGIN.right;
const PLOT_HEIGHT = HEIGHT - MARGIN.top - MARGIN.bottom;
const NO_VALUE = "—";
const MINUS = "−";
const NORMAL_LEGEND = "Normal de referencia";
const MAX_LAG_LABELS = 10;
const LAG_LABEL_STEP = 5;

type Attributes = Record<string, string | number>;

function svgElement<K extends keyof SVGElementTagNameMap>(
  name: K,
  attributes: Attributes = {},
  text?: string,
): SVGElementTagNameMap[K] {
  const element = document.createElementNS(SVG_NS, name);
  for (const [key, value] of Object.entries(attributes)) {
    element.setAttribute(key, String(value));
  }
  if (text !== undefined) {
    element.textContent = text;
  }
  return element;
}

function line(x1: number, y1: number, x2: number, y2: number, className: string): SVGLineElement {
  return svgElement("line", { x1, y1, x2, y2, class: className });
}

function label(
  x: number,
  y: number,
  anchor: "start" | "middle" | "end",
  text: string,
): SVGTextElement {
  return svgElement("text", { x, y, "text-anchor": anchor, class: "stat-chart-text" }, text);
}

function signed(value: number): string {
  return `${value < 0 ? MINUS : ""}${formatVolatility(Math.abs(value))}`;
}

function frame(title: string, description: string): { svg: SVGSVGElement; plot: SVGGElement } {
  const svg = svgElement("svg", {
    viewBox: `0 0 ${WIDTH} ${HEIGHT}`,
    class: "stat-chart",
    role: "img",
    "aria-label": `${title}. ${description}`,
    preserveAspectRatio: "xMidYMid meet",
  });
  const plot = svgElement("g", { transform: `translate(${MARGIN.left} ${MARGIN.top})` });
  svg.append(plot);
  return { svg, plot };
}

function figure(title: string, svg: SVGSVGElement, legend: HTMLElement | null): HTMLElement {
  const element = document.createElement("figure");
  element.className = "stat-figure";
  const caption = document.createElement("figcaption");
  caption.textContent = title;
  element.append(caption, svg);
  if (legend !== null) {
    element.append(legend);
  }
  return element;
}

function legendItem(className: string, text: string): HTMLElement {
  const item = document.createElement("span");
  const swatch = document.createElement("i");
  swatch.className = className;
  swatch.setAttribute("aria-hidden", "true");
  item.append(swatch, text);
  return item;
}

function legend(...items: HTMLElement[]): HTMLElement {
  const element = document.createElement("p");
  element.className = "stat-legend";
  element.append(...items);
  return element;
}

export function createHistogramChart(id: string, bins: StatisticsBin[]): HTMLElement | null {
  const geometry = histogramGeometry(bins, PLOT_WIDTH, PLOT_HEIGHT);
  const title = histogramTitle(id);
  if (geometry === null) {
    return null;
  }
  const yMax = Math.max(...bins.map((bin) => Math.max(bin.share, bin.normalShare ?? 0)));
  const { svg, plot } = frame(title, `Histograma de ${bins.length} tramos.`);

  plot.append(line(0, PLOT_HEIGHT, PLOT_WIDTH, PLOT_HEIGHT, "stat-chart-axis"));
  plot.append(line(0, 0, PLOT_WIDTH, 0, "stat-chart-grid"));
  plot.append(label(-6, 10, "end", formatVolatility(yMax)), label(-6, PLOT_HEIGHT, "end", "0 %"));
  bins.forEach((bin, index) => {
    const rect = geometry.bars[index];
    if (rect === undefined) {
      return;
    }
    const bar = svgElement("rect", { ...rect, class: "stat-chart-bar" });
    bar.append(
      svgElement(
        "title",
        {},
        `${signed(bin.lower)} a ${signed(bin.upper)}: ${formatVolatility(bin.share)}`,
      ),
    );
    plot.append(bar);
  });
  if (geometry.normal !== null) {
    const points = geometry.normal.map((point) => `${point.x},${point.y}`).join(" ");
    plot.append(svgElement("polyline", { points, class: "stat-chart-normal" }));
  }
  for (const tick of geometry.ticks) {
    plot.append(line(tick.x, PLOT_HEIGHT, tick.x, PLOT_HEIGHT + 5, "stat-chart-axis"));
    plot.append(label(tick.x, PLOT_HEIGHT + 20, "middle", signed(tick.value)));
  }

  const items = [legendItem("swatch-bar", "Fracción de valores por tramo")];
  if (geometry.normal !== null) {
    items.push(legendItem("swatch-normal", NORMAL_LEGEND));
  }
  return figure(title, svg, legend(...items));
}

function lagTable(correlogram: Correlogram): HTMLElement {
  const details = document.createElement("details");
  details.className = "stat-values";
  const summary = document.createElement("summary");
  summary.textContent = "Ver valores";
  const table = document.createElement("table");
  table.innerHTML = "<thead><tr><th>Retardo</th><th>Valor</th></tr></thead>";
  const body = document.createElement("tbody");
  for (const point of correlogram.points) {
    const row = body.insertRow();
    row.insertCell().textContent = String(point.lag);
    const cell = row.insertCell();
    cell.textContent =
      point.value === null
        ? NO_VALUE
        : `${point.value < 0 ? MINUS : ""}${Math.abs(point.value).toFixed(3)}`;
  }
  table.append(body);
  details.append(summary, table);
  return details;
}

export function createCorrelogramChart(correlogram: Correlogram): HTMLElement {
  const title = correlogramTitle(correlogram.id);
  const geometry = correlogramGeometry(correlogram, PLOT_WIDTH, PLOT_HEIGHT);
  const count = correlogram.points.length;
  const { svg, plot } = frame(title, `Correlograma de ${count} retardos.`);
  const slot = PLOT_WIDTH / Math.max(count, 1);

  plot.append(line(0, 0, PLOT_WIDTH, 0, "stat-chart-grid"));
  plot.append(line(0, PLOT_HEIGHT, PLOT_WIDTH, PLOT_HEIGHT, "stat-chart-grid"));
  plot.append(
    label(-6, 10, "end", `+${geometry.domain.toFixed(2)}`),
    label(-6, geometry.zeroY + 4, "end", "0"),
    label(-6, PLOT_HEIGHT, "end", `${MINUS}${geometry.domain.toFixed(2)}`),
  );
  for (const y of geometry.bands) {
    plot.append(line(0, y, PLOT_WIDTH, y, "stat-chart-band"));
  }
  geometry.bars.forEach((bar, index) => {
    const centre = index * slot + slot / 2;
    const group = svgElement("g");
    group.append(svgElement("title", {}, bar.label));
    if (bar.rect === null) {
      group.append(label(centre, geometry.zeroY - 6, "middle", NO_VALUE));
    } else {
      group.append(svgElement("rect", { ...bar.rect, class: "stat-chart-bar" }));
    }
    plot.append(group);
    const labelled = count <= MAX_LAG_LABELS || bar.lag === 1 || bar.lag % LAG_LABEL_STEP === 0;
    if (labelled) {
      plot.append(label(centre, PLOT_HEIGHT + 20, "middle", String(bar.lag)));
    }
  });
  plot.append(line(0, geometry.zeroY, PLOT_WIDTH, geometry.zeroY, "stat-chart-axis"));
  svg.append(label(WIDTH / 2, HEIGHT - 2, "middle", "Retardo (sesiones)"));

  const items = [legendItem("swatch-bar", "Correlación")];
  if (correlogram.band !== null) {
    items.push(legendItem("swatch-band", `Banda ±1,96/√n (±${correlogram.band.toFixed(3)})`));
  }
  const element = figure(title, svg, legend(...items));
  element.append(lagTable(correlogram));
  return element;
}

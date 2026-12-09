import type { Correlogram, StatisticsBin } from "../api/client";

const BAR_FILL = 0.6;
export const NO_VALUE = "—";
export const MINUS = "−";

export interface Rect {
  x: number;
  y: number;
  width: number;
  height: number;
}

export interface Point {
  x: number;
  y: number;
}

export interface HistogramGeometry {
  bars: Rect[];
  normal: Point[] | null;
  ticks: { x: number; value: number }[];
  yMax: number;
}

export interface CorrelogramBar {
  lag: number;
  missing: boolean;
  label: string;
  rect: Rect | null;
}

export interface CorrelogramGeometry {
  domain: number;
  zeroY: number;
  bars: CorrelogramBar[];
  bands: number[];
}

export function histogramGeometry(
  bins: StatisticsBin[],
  width: number,
  height: number,
): HistogramGeometry | null {
  const first = bins.at(0);
  const last = bins.at(-1);
  if (first === undefined || last === undefined) {
    return null;
  }
  const start = first.lower;
  const span = last.upper - start || 1;
  const normals = bins.map((bin) => bin.normalShare);
  const yMax =
    Math.max(...bins.map((bin) => bin.share), ...normals.map((share) => share ?? 0)) || 1;
  const xAt = (value: number) => ((value - start) / span) * width;
  const yAt = (share: number) => height - (share / yMax) * height;

  const bars = bins.map((bin) => ({
    x: xAt(bin.lower),
    y: yAt(bin.share),
    width: ((bin.upper - bin.lower) / span) * width,
    height: (bin.share / yMax) * height,
  }));
  const normal = normals.every((share) => share !== null)
    ? bins.map((bin) => ({
        x: xAt((bin.lower + bin.upper) / 2),
        y: yAt(bin.normalShare ?? 0),
      }))
    : null;
  const values = [first.lower, ...(start < 0 && last.upper > 0 ? [0] : []), last.upper];
  return { bars, normal, ticks: values.map((value) => ({ x: xAt(value), value })), yMax };
}

export function formatCorrelation(value: number | null): string {
  if (value === null) {
    return NO_VALUE;
  }
  return `${value < 0 ? MINUS : ""}${Math.abs(value).toFixed(3)}`;
}

function lagLabel(lag: number, value: number | null): string {
  return `Retardo ${lag}: ${formatCorrelation(value)}`;
}

export function correlogramGeometry(
  correlogram: Correlogram,
  width: number,
  height: number,
): CorrelogramGeometry {
  const { band, points } = correlogram;
  const largest = Math.max(band ?? 0, ...points.map((point) => Math.abs(point.value ?? 0)));
  const domain = largest || 1;
  const zeroY = height / 2;
  const scale = zeroY / domain;
  const slot = width / points.length;

  const bars = points.map((point, index) => {
    const value = point.value;
    const rect =
      value === null
        ? null
        : {
            x: index * slot + (slot * (1 - BAR_FILL)) / 2,
            y: value >= 0 ? zeroY - value * scale : zeroY,
            width: slot * BAR_FILL,
            height: Math.abs(value) * scale,
          };
    return { lag: point.lag, missing: value === null, label: lagLabel(point.lag, value), rect };
  });
  const bands = band === null ? [] : [zeroY - band * scale, zeroY + band * scale];
  return { domain, zeroY, bars, bands };
}

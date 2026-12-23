import type { Candle } from "../api/client";
import { lineSegments } from "../backtest/chart-overlay";
import { indexToX, priceToY, valueDomain, type PriceDomain } from "../chart/scale";
import { sliceLast } from "../series";

export interface Band {
  p5: number;
  p25: number;
  p50: number;
  p75: number;
  p95: number;
}

export interface FanStep {
  date: string;
  price: Band;
  volatility: Band;
}

export interface FanPoint {
  x: number;
  y: number;
}

interface CandlePoint {
  x: number;
  openY: number;
  highY: number;
  lowY: number;
  closeY: number;
}

interface FanShapes {
  median: FanPoint[];
  outerBand: FanPoint[];
  innerBand: FanPoint[];
}

interface PriceFanGeometry extends FanShapes {
  domain: PriceDomain;
  candles: CandlePoint[];
}

interface VolatilityFanGeometry extends FanShapes {
  domain: PriceDomain;
  history: FanPoint[][];
}

type ToPoint = (slot: number, value: number) => FanPoint;

const VISIBLE_SESSIONS = 120;

export function visibleHistory(candles: Candle[]): Candle[] {
  return sliceLast(candles, VISIBLE_SESSIONS);
}

export function priceFanGeometry(
  candles: readonly Candle[],
  steps: readonly FanStep[],
  width: number,
  height: number,
): PriceFanGeometry | null {
  const last = candles.at(-1);
  if (last === undefined) {
    return null;
  }

  const bands = steps.map((step) => step.price);
  const domain = valueDomain([
    ...candles.flatMap((candle) => [candle.low, candle.high]),
    ...bands.flatMap((band) => [band.p5, band.p95]),
  ]);
  const toY = (value: number) => priceToY(value, domain, 0, height);
  const toPoint = pointMapper(candles.length + steps.length, domain, width, height);
  const lastSlot = candles.length - 1;
  const anchor = bands.length > 0 ? toPoint(lastSlot, last.close) : null;

  return {
    domain,
    candles: candles.map((candle, index) => ({
      x: toPoint(index, candle.close).x,
      openY: toY(candle.open),
      highY: toY(candle.high),
      lowY: toY(candle.low),
      closeY: toY(candle.close),
    })),
    ...fanShapes(bands, candles.length, toPoint, anchor),
  };
}

export function volatilityFanGeometry(
  history: readonly (number | null)[],
  steps: readonly FanStep[],
  width: number,
  height: number,
): VolatilityFanGeometry | null {
  if (history.length === 0) {
    return null;
  }

  const bands = steps.map((step) => step.volatility);
  const domain = valueDomain([
    ...history.filter((value) => value !== null),
    ...bands.flatMap((band) => [band.p5, band.p95]),
  ]);
  const toPoint = pointMapper(history.length + steps.length, domain, width, height);

  return {
    domain,
    history: lineSegments(history).map((segment) =>
      segment.map((point) => toPoint(point.index, point.value)),
    ),
    ...fanShapes(bands, history.length, toPoint, null),
  };
}

function pointMapper(slots: number, domain: PriceDomain, width: number, height: number): ToPoint {
  return (slot, value) => ({
    x: indexToX(slot, slots, 0, width),
    y: priceToY(value, domain, 0, height),
  });
}

function fanShapes(
  bands: readonly Band[],
  firstSlot: number,
  toPoint: ToPoint,
  anchor: FanPoint | null,
): FanShapes {
  const start = anchor === null ? [] : [anchor];
  const line = (percentile: keyof Band) =>
    bands.map((band, index) => toPoint(firstSlot + index, band[percentile]));
  const polygon = (upper: keyof Band, lower: keyof Band) => [
    ...start,
    ...line(upper),
    ...line(lower).reverse(),
  ];

  return {
    median: [...start, ...line("p50")],
    outerBand: polygon("p95", "p5"),
    innerBand: polygon("p75", "p25"),
  };
}

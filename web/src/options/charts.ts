import type { OptionChain, OptionExpiry, OptionStrike, OptionTenor } from "../api/client";
import { priceTicks, priceToY, valueDomain, type PriceDomain } from "../chart/scale";
import { atmStrike } from "./chain";

const MARKER_EPSILON = 1e-9;
const X_TICKS = 5;
const Y_TICKS = 3;

export interface SmilePoint {
  x: number;
  iv: number;
}

export interface TermPoint extends SmilePoint {
  expiry: string;
  tenor: OptionTenor;
}

export interface PixelPoint {
  x: number;
  y: number;
}

export interface XTick {
  value: number;
  x: number;
}

export interface YTick {
  value: number;
  y: number;
}

export interface LineChartGeometry {
  xDomain: PriceDomain;
  yDomain: PriceDomain;
  points: PixelPoint[];
  xTicks: XTick[];
  yTicks: YTick[];
  markerX: number | null;
}

function otmIv(strike: OptionStrike, spot: number): number {
  return (strike.strike >= spot ? strike.call : strike.put).impliedVolatility;
}

export function smilePoints(expiry: OptionExpiry, spot: number): SmilePoint[] {
  return expiry.strikes.map((s) => ({ x: s.strike, iv: otmIv(s, spot) }));
}

export function atmTermStructure(chain: OptionChain): TermPoint[] {
  const points: TermPoint[] = [];
  for (const expiry of chain.expiries) {
    const atm = atmStrike(expiry.strikes, chain.spot);
    const strike = expiry.strikes.find((s) => s.strike === atm);
    if (strike !== undefined) {
      points.push({
        x: expiry.daysToExpiry,
        iv: otmIv(strike, chain.spot),
        expiry: expiry.expiry,
        tenor: expiry.tenor,
      });
    }
  }
  return points;
}

function nonNegativeDomain(values: readonly number[]): { min: number; max: number } {
  const raw = valueDomain(values);
  return { min: Math.max(raw.min, 0), max: raw.max };
}

export function lineChartGeometry(
  points: readonly SmilePoint[],
  width: number,
  height: number,
  marker: number | null,
): LineChartGeometry | null {
  if (points.length === 0) {
    return null;
  }
  const xDomain = nonNegativeDomain(points.map((p) => p.x));
  const yDomain = nonNegativeDomain(points.map((p) => p.iv));
  const toX = (value: number) => ((value - xDomain.min) / (xDomain.max - xDomain.min)) * width;
  const toY = (value: number) => priceToY(value, yDomain, 0, height);
  const markerInside =
    marker !== null &&
    marker >= xDomain.min - MARKER_EPSILON &&
    marker <= xDomain.max + MARKER_EPSILON;
  return {
    xDomain,
    yDomain,
    points: points.map((p) => ({ x: toX(p.x), y: toY(p.iv) })),
    xTicks: priceTicks(xDomain, X_TICKS).map((value) => ({ value, x: toX(value) })),
    yTicks: priceTicks(yDomain, Y_TICKS).map((value) => ({ value, y: toY(value) })),
    markerX: markerInside ? toX(marker) : null,
  };
}

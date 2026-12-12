import type { Candle } from "../api/client";

export interface PriceDomain {
  min: number;
  max: number;
}

export function priceDomain(candles: Candle[]): PriceDomain {
  return valueDomain(candles.flatMap((candle) => [candle.low, candle.high]));
}

export function valueDomain(values: readonly number[]): PriceDomain {
  let min = Number.POSITIVE_INFINITY;
  let max = Number.NEGATIVE_INFINITY;

  for (const value of values) {
    min = Math.min(min, value);
    max = Math.max(max, value);
  }

  if (!Number.isFinite(min) || !Number.isFinite(max)) {
    return { min: 0, max: 1 };
  }

  const span = max - min;
  const padding = span > 0 ? span * 0.06 : Math.max(max * 0.02, 1);
  return { min: min - padding, max: max + padding };
}

export function priceToY(price: number, domain: PriceDomain, top: number, height: number): number {
  const span = domain.max - domain.min;
  const ratio = span === 0 ? 0.5 : (price - domain.min) / span;
  return top + (1 - ratio) * height;
}

export function yToPrice(y: number, domain: PriceDomain, top: number, height: number): number {
  if (height === 0) {
    return domain.min;
  }
  const ratio = 1 - (y - top) / height;
  return domain.min + ratio * (domain.max - domain.min);
}

export function indexToX(index: number, count: number, left: number, width: number): number {
  if (count <= 0) {
    return left;
  }
  return left + ((index + 0.5) * width) / count;
}

export function priceTicks(domain: PriceDomain, count: number): number[] {
  if (count < 2) {
    return [domain.min];
  }
  return Array.from(
    { length: count },
    (_, index) => domain.min + ((domain.max - domain.min) * index) / (count - 1),
  );
}

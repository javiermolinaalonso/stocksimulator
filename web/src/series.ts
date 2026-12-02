import type { Candle } from "./api/client";

export interface SeriesStats {
  firstClose: number;
  lastClose: number;
  high: number;
  low: number;
  averageVolume: number;
  changePercent: number;
}

export function changePercent(first: number, last: number): number {
  if (first === 0) {
    return 0;
  }
  return (last / first - 1) * 100;
}

export function candlesAt(paths: readonly { candles: Candle[] }[], index: number): Candle[] {
  return paths[index]?.candles ?? paths[0]?.candles ?? [];
}

export function sliceLast(candles: Candle[], count: number): Candle[] {
  if (count <= 0 || candles.length === 0) {
    return [];
  }
  return candles.slice(Math.max(0, candles.length - count));
}

export function seriesStats(candles: Candle[]): SeriesStats | null {
  const first = candles.at(0);
  const last = candles.at(-1);
  if (first === undefined || last === undefined) {
    return null;
  }

  let high = first.high;
  let low = first.low;
  let volumeSum = 0;

  for (const candle of candles) {
    high = Math.max(high, candle.high);
    low = Math.min(low, candle.low);
    volumeSum += candle.volume;
  }

  return {
    firstClose: first.close,
    lastClose: last.close,
    high,
    low,
    averageVolume: volumeSum / candles.length,
    changePercent: changePercent(first.close, last.close),
  };
}

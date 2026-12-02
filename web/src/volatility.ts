import type { Candle } from "./api/client";

export const TRADING_DAYS_PER_YEAR = 252;
export const DEFAULT_VOLATILITY_WINDOW = 21;

export function realizedVolatilitySeries(
  candles: Candle[],
  window = DEFAULT_VOLATILITY_WINDOW,
): (number | null)[] {
  const result: (number | null)[] = candles.map(() => null);
  if (!Number.isInteger(window) || window < 2) {
    return result;
  }

  for (let index = window; index < candles.length; index++) {
    const returns: number[] = [];
    let valid = true;
    for (let i = index - window + 1; i <= index; i++) {
      const previous = candles[i - 1];
      const current = candles[i];
      if (
        previous === undefined ||
        current === undefined ||
        previous.close <= 0 ||
        current.close <= 0
      ) {
        valid = false;
        break;
      }
      returns.push(Math.log(current.close / previous.close));
    }
    if (valid) {
      result[index] = annualizeSampleStandardDeviation(returns);
    }
  }
  return result;
}

function annualizeSampleStandardDeviation(returns: number[]): number {
  const mean = returns.reduce((sum, value) => sum + value, 0) / returns.length;
  const variance =
    returns.reduce((sum, value) => sum + (value - mean) ** 2, 0) / (returns.length - 1);
  return Math.sqrt(variance * TRADING_DAYS_PER_YEAR);
}

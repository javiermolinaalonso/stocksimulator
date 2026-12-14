import type { BacktestResponse, Candle } from "../api/client";
import { sliceEquity, type EquityCurve } from "./equity";

type Trade = BacktestResponse["trades"][number];
type Contribution = BacktestResponse["contributions"][number];

export type MarkerKind = "buy" | "sell" | "contribution";

export interface TradeMarker {
  index: number;
  kind: MarkerKind;
}

export interface OverlayLine {
  label: string;
  values: readonly (number | null)[];
}

export interface ChartOverlay {
  lines: OverlayLine[];
  markers: TradeMarker[];
  equity?: EquityCurve;
}

export interface LinePoint {
  index: number;
  value: number;
}

export const OVERLAY_PALETTE_SIZE = 2;

export function tradeMarkers(candles: readonly Candle[], trades: readonly Trade[]): TradeMarker[] {
  const indexByDate = new Map(candles.map((candle, index) => [candle.date, index]));
  const markers: TradeMarker[] = [];
  const soldSessions = new Set<number>();
  for (const trade of trades) {
    const entry = indexByDate.get(trade.entryDate);
    const exit = indexByDate.get(trade.exitDate);
    if (entry !== undefined && exit !== undefined) {
      markers.push({ index: entry, kind: "buy" });
      if (!soldSessions.has(exit)) {
        soldSessions.add(exit);
        markers.push({ index: exit, kind: "sell" });
      }
    }
  }
  return markers;
}

export function contributionMarkers(
  candles: readonly Candle[],
  contributions: readonly Contribution[],
): TradeMarker[] {
  const indexByDate = new Map(candles.map((candle, index) => [candle.date, index]));
  const markers: TradeMarker[] = [];
  for (const contribution of contributions) {
    const index = indexByDate.get(contribution.date);
    if (index !== undefined) {
      markers.push({ index, kind: "contribution" });
    }
  }
  return markers;
}

export function buildOverlay(
  candles: readonly Candle[],
  backtest:
    | {
        trades: readonly Trade[];
        indicators: readonly OverlayLine[];
        contributions?: readonly Contribution[];
        equity?: EquityCurve;
      }
    | null
    | undefined,
): ChartOverlay {
  if (backtest === null || backtest === undefined) {
    return { lines: [], markers: [] };
  }
  const overlay: ChartOverlay = {
    lines: backtest.indicators.map((line) => ({ label: line.label, values: line.values })),
    markers: [
      ...contributionMarkers(candles, backtest.contributions ?? []),
      ...tradeMarkers(candles, backtest.trades),
    ],
  };
  if (backtest.equity !== undefined) {
    overlay.equity = backtest.equity;
  }
  return overlay;
}

export function sliceOverlay(overlay: ChartOverlay, start: number): ChartOverlay {
  const sliced: ChartOverlay = {
    lines: overlay.lines.map((line) => ({ label: line.label, values: line.values.slice(start) })),
    markers: overlay.markers
      .filter((marker) => marker.index >= start)
      .map((marker) => ({ index: marker.index - start, kind: marker.kind })),
  };
  if (overlay.equity !== undefined) {
    sliced.equity = sliceEquity(overlay.equity, start);
  }
  return sliced;
}

export function lineSegments(values: readonly (number | null)[]): LinePoint[][] {
  const segments: LinePoint[][] = [];
  let current: LinePoint[] | null = null;
  for (const [index, value] of values.entries()) {
    if (value === null) {
      current = null;
      continue;
    }
    if (current === null) {
      current = [];
      segments.push(current);
    }
    current.push({ index, value });
  }
  return segments;
}

export function overlayColor(lineIndex: number, palette: readonly string[]): string {
  return palette[lineIndex % palette.length] ?? "";
}

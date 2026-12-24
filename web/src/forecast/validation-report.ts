import type { RangeDay, RangeSummary, RangeValidation } from "../api/client";

const NONE = "—";

const LEVEL_LABELS: Record<RangeValidation["byVolatility"][number]["level"], string> = {
  CALM: "Calma",
  NORMAL: "Normal",
  AGITATED: "Agitado",
};

const POSITION_CODES: Record<RangeDay["position"], string> = {
  INSIDE_INNER: "dentro_interior",
  OUTER_ONLY: "solo_exterior",
  BELOW: "fallo_abajo",
  ABOVE: "fallo_arriba",
};

const CSV_COLUMNS: readonly (readonly [string, (day: RangeDay) => string | number])[] = [
  ["fecha_corte", (day) => day.date],
  ["fecha_vencimiento", (day) => day.expiry],
  ["cierre_corte", (day) => day.close],
  ["interior_inferior", (day) => day.innerLower],
  ["interior_superior", (day) => day.innerUpper],
  ["exterior_inferior", (day) => day.outerLower],
  ["exterior_superior", (day) => day.outerUpper],
  ["cierre_final", (day) => day.finalClose],
  ["minimo", (day) => day.lowest],
  ["maximo", (day) => day.highest],
  ["resultado", (day) => POSITION_CODES[day.position]],
  ["fallo_pct", (day) => day.missPercent ?? ""],
  ["toco_fuera", (day) => (day.touched ? "si" : "no")],
  ["volatilidad_20_sesiones_pct", (day) => day.recentVolatilityPercent],
];

export interface Intervals {
  inner: number;
  outer: number;
}

export interface CoverageRow {
  label: string;
  count: string;
  percent: string;
  expected: string;
}

export interface MissRow {
  label: string;
  count: string;
  median: string;
  p90: string;
  max: string;
  over1: string;
  over3: string;
  over5: string;
}

export interface WidthRow {
  label: string;
  down: string;
  up: string;
}

export interface GroupRow {
  label: string;
  range: string | null;
  cases: string;
  independentWindows: string;
  insideInner: string;
  outerOnly: string;
  below: string;
  above: string;
  touched: string;
}

// La API ya envía estos valores en tanto por ciento, a diferencia de formatVolatility.
function percentText(value: number | null): string {
  return value === null ? NONE : `${value.toFixed(2)} %`;
}

export function coverageRows(summary: RangeSummary, { inner, outer }: Intervals): CoverageRow[] {
  const outcomes = [
    { label: `Dentro del ${inner} %`, share: summary.insideInner },
    { label: `Solo dentro del ${outer} %`, share: summary.outerOnly },
    { label: "Fallo por abajo", share: summary.below },
    { label: "Fallo por arriba", share: summary.above },
  ];
  return outcomes.map(({ label, share }) => ({
    label,
    count: String(share.count),
    percent: percentText(share.percent),
    expected: percentText(share.expectedPercent),
  }));
}

export function missRows(summary: RangeSummary): MissRow[] {
  const sides = [
    { label: "Por abajo", misses: summary.missesBelow },
    { label: "Por arriba", misses: summary.missesAbove },
  ];
  return sides.map(({ label, misses }) => ({
    label,
    count: String(misses.count),
    median: percentText(misses.medianPercent),
    p90: percentText(misses.p90Percent),
    max: percentText(misses.maxPercent),
    over1: String(misses.over1),
    over3: String(misses.over3),
    over5: String(misses.over5),
  }));
}

export function touchText({ count, percent, below, above }: RangeSummary["touches"]): string {
  const times = count === 1 ? "vez" : "veces";
  return `${count} ${times} (${percentText(percent)}): ${below} por abajo y ${above} por arriba`;
}

export function widthRows(summary: RangeSummary, { inner, outer }: Intervals): WidthRow[] {
  const bands = [
    { interval: inner, width: summary.innerWidth },
    { interval: outer, width: summary.outerWidth },
  ];
  return bands.map(({ interval, width }) => ({
    label: `Banda del ${interval} %`,
    down: percentText(width.downPercent),
    up: percentText(width.upPercent),
  }));
}

function groupRow(label: string, range: string | null, summary: RangeSummary): GroupRow {
  return {
    label,
    range,
    cases: String(summary.cases),
    independentWindows: String(summary.independentWindows),
    insideInner: percentText(summary.insideInner.percent),
    outerOnly: percentText(summary.outerOnly.percent),
    below: percentText(summary.below.percent),
    above: percentText(summary.above.percent),
    touched: percentText(summary.touches.percent),
  };
}

export function groupRows(validation: RangeValidation): {
  years: GroupRow[];
  volatility: GroupRow[];
} {
  return {
    years: validation.byYear.map(({ year, summary }) => groupRow(String(year), null, summary)),
    volatility: validation.byVolatility.map(({ level, lowestPercent, highestPercent, summary }) =>
      groupRow(
        LEVEL_LABELS[level],
        `${percentText(lowestPercent)} – ${percentText(highestPercent)}`,
        summary,
      ),
    ),
  };
}

export function sortedMisses(days: readonly RangeDay[]): RangeDay[] {
  return days
    .filter((day) => day.position === "BELOW" || day.position === "ABOVE")
    .sort((a, b) => (b.missPercent ?? 0) - (a.missPercent ?? 0) || a.date.localeCompare(b.date));
}

export function exclusionText(excluded: RangeValidation["excluded"]): string | null {
  const reasons = [
    { count: excluded.insufficientHistory, reason: "sin histórico suficiente" },
    { count: excluded.insufficientFuture, reason: "sin sesiones posteriores para comprobar" },
    { count: excluded.estimationFailed, reason: "con una estimación que no converge" },
  ]
    .filter(({ count }) => count > 0)
    .map(({ count, reason }) => `${count} ${count === 1 ? "día" : "días"} ${reason}`);
  const last = reasons.pop();
  if (last === undefined) {
    return null;
  }
  const list = reasons.length === 0 ? last : `${reasons.join(", ")} y ${last}`;
  return `Excluidos: ${list}.`;
}

export function toCsv(days: readonly RangeDay[]): string {
  const header = CSV_COLUMNS.map(([name]) => name);
  const rows = [...days]
    .sort((a, b) => a.date.localeCompare(b.date))
    .map((day) => CSV_COLUMNS.map(([, value]) => value(day)));
  return [header, ...rows].map((cells) => `${cells.join(",")}\n`).join("");
}

export function csvFileName({ ticker, from, to }: RangeValidation): string {
  const safeTicker = ticker.replace(/[\\/:*?"<>|]/g, "-");
  return `validacion-${safeTicker}-${from}-${to}.csv`;
}

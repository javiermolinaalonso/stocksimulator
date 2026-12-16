import type {
  Candle,
  ScheduledEvent,
  ScheduledEventRequest,
  ScheduledEventType,
} from "../api/client";

export const EVENT_TYPES: readonly ScheduledEventType[] = [
  "EARNINGS",
  "NEWS",
  "MACRO",
  "CORPORATE",
];

const LABELS: Record<ScheduledEventType, string> = {
  EARNINGS: "Resultados",
  NEWS: "Noticia",
  MACRO: "Macro",
  CORPORATE: "Corporativo",
};

const MARKS: Record<ScheduledEventType, string> = {
  EARNINGS: "R",
  NEWS: "N",
  MACRO: "M",
  CORPORATE: "C",
};

const MOVE_MESSAGE = "El salto debe ser mayor que 0 % y como mucho 100 %.";
const MOVE_PATTERN = /^\d+(?:[.,]\d+)?$/;

export type MoveParse = { ok: true; value: number | null } | { ok: false; message: string };

export interface EventForm {
  date: string;
  type: ScheduledEventType;
  move: string;
}

export type EventRequestResult =
  | { ok: true; request: ScheduledEventRequest }
  | { ok: false; field: "date" | "expectedMove"; message: string };

export interface EventMarker {
  index: number;
  types: ScheduledEventType[];
  label: string;
}

export function eventTypeLabel(type: ScheduledEventType): string {
  return LABELS[type];
}

export function eventTypeMark(type: ScheduledEventType): string {
  return MARKS[type];
}

export function parseMovePercent(text: string): MoveParse {
  const trimmed = text.trim();
  if (trimmed === "") {
    return { ok: true, value: null };
  }
  if (!MOVE_PATTERN.test(trimmed)) {
    return { ok: false, message: MOVE_MESSAGE };
  }
  const percent = Number(trimmed.replace(",", "."));
  if (!(percent > 0 && percent <= 100)) {
    return { ok: false, message: MOVE_MESSAGE };
  }
  return { ok: true, value: percent / 100 };
}

export function formatMove(fraction: number): string {
  return `${(fraction * 100).toFixed(2)} %`;
}

export function buildEventRequest(form: EventForm): EventRequestResult {
  if (form.date === "") {
    return { ok: false, field: "date", message: "Elige una fecha." };
  }
  const move = parseMovePercent(form.move);
  if (!move.ok) {
    return { ok: false, field: "expectedMove", message: move.message };
  }
  const request: ScheduledEventRequest = { date: form.date, type: form.type };
  if (move.value !== null) {
    request.expectedMove = move.value;
  }
  return { ok: true, request };
}

export function sortEvents(events: readonly ScheduledEvent[]): ScheduledEvent[] {
  return [...events].sort(
    (a, b) =>
      a.date.localeCompare(b.date) || EVENT_TYPES.indexOf(a.type) - EVENT_TYPES.indexOf(b.type),
  );
}

export function affectsChain(event: ScheduledEvent, sessionDate: string): boolean {
  return event.date > sessionDate;
}

export function eventMarkers(
  candles: readonly Candle[],
  events: readonly ScheduledEvent[],
): EventMarker[] {
  const indexByDate = new Map(candles.map((candle, index) => [candle.date, index]));
  const typesByIndex = new Map<number, Set<ScheduledEventType>>();
  for (const event of events) {
    const index = indexByDate.get(event.date);
    if (index !== undefined) {
      typesByIndex.set(index, (typesByIndex.get(index) ?? new Set()).add(event.type));
    }
  }
  return [...typesByIndex.entries()]
    .sort(([a], [b]) => a - b)
    .map(([index, present]) => {
      const types = EVENT_TYPES.filter((type) => present.has(type));
      return { index, types, label: types.map(eventTypeMark).join("·") };
    });
}

export function sliceEventMarkers(markers: readonly EventMarker[], start: number): EventMarker[] {
  return markers
    .filter((marker) => marker.index >= start)
    .map((marker) => ({ ...marker, index: marker.index - start }));
}

export function eventTooltip(markers: readonly EventMarker[], index: number): string | null {
  const marker = markers.find((m) => m.index === index);
  return marker ? marker.types.map(eventTypeLabel).join(" · ") : null;
}

import { afterEach, describe, expect, it, vi } from "vitest";
import {
  ApiError,
  createScheduledEvent,
  deleteScheduledEvent,
  listScheduledEvents,
  updateScheduledEvent,
  type Candle,
  type ScheduledEvent,
  type ScheduledEventRequest,
} from "../api/client";
import {
  EVENT_TYPES,
  affectsChain,
  buildEventRequest,
  eventMarkers,
  eventTooltip,
  eventTypeLabel,
  eventTypeMark,
  formatMove,
  parseMovePercent,
  sliceEventMarkers,
  sortEvents,
} from "./calendar";

const SIMULATION_ID = "00000000-0000-0000-0000-000000000001";
const EVENT_ID = "00000000-0000-0000-0000-0000000000e1";
const MOVE_MESSAGE = "El salto debe ser mayor que 0 % y como mucho 100 %.";

function event(overrides: Partial<ScheduledEvent> = {}): ScheduledEvent {
  return {
    id: EVENT_ID,
    date: "2026-01-06",
    type: "EARNINGS",
    expectedMove: 0.05,
    ...overrides,
  };
}

function candle(date: string): Candle {
  return { date, open: 100, high: 101, low: 99, close: 100, volume: 1000 };
}

const WEEK = ["2026-01-05", "2026-01-06", "2026-01-07", "2026-01-08", "2026-01-09"].map(candle);

describe("event types", () => {
  it("lists the types in display order", () => {
    expect(EVENT_TYPES).toEqual(["EARNINGS", "NEWS", "MACRO", "CORPORATE"]);
  });

  it.each([
    ["EARNINGS", "Resultados", "R"],
    ["NEWS", "Noticia", "N"],
    ["MACRO", "Macro", "M"],
    ["CORPORATE", "Corporativo", "C"],
  ] as const)("labels %s as %s with mark %s", (type, label, mark) => {
    expect(eventTypeLabel(type)).toBe(label);
    expect(eventTypeMark(type)).toBe(mark);
  });
});

describe("parseMovePercent", () => {
  it("converts the simple cases exactly", () => {
    expect(parseMovePercent("5")).toEqual({ ok: true, value: 0.05 });
    expect(parseMovePercent("100")).toEqual({ ok: true, value: 1 });
  });

  it.each([
    ["5,5", 0.055],
    [" 5.5 ", 0.055],
    ["0,01", 0.0001],
  ])("converts %j to the fraction %d", (text, value) => {
    const result = parseMovePercent(text);

    expect(result.ok).toBe(true);
    expect(result.ok && result.value).toBeCloseTo(value, 12);
  });

  it.each(["", "   "])("treats %j as no move to use the default", (text) => {
    expect(parseMovePercent(text)).toEqual({ ok: true, value: null });
  });

  it.each(["0", "-1", "100,1", "100.01", "abc", "5 %", "NaN", "Infinity"])("rejects %j", (text) => {
    expect(parseMovePercent(text)).toEqual({ ok: false, message: MOVE_MESSAGE });
  });
});

describe("formatMove", () => {
  it.each([
    [0.05, "5.00 %"],
    [1, "100.00 %"],
    [0.055, "5.50 %"],
  ])("formats %d as %s", (value, text) => {
    expect(formatMove(value)).toBe(text);
  });
});

describe("buildEventRequest", () => {
  it("rejects an empty date", () => {
    expect(buildEventRequest({ date: "", type: "EARNINGS", move: "5" })).toEqual({
      ok: false,
      field: "date",
      message: "Elige una fecha.",
    });
  });

  it("rejects an invalid move on the expectedMove field", () => {
    expect(buildEventRequest({ date: "2026-01-06", type: "NEWS", move: "0" })).toEqual({
      ok: false,
      field: "expectedMove",
      message: MOVE_MESSAGE,
    });
  });

  it("reports the date before the move when both are wrong", () => {
    expect(buildEventRequest({ date: "", type: "NEWS", move: "abc" })).toMatchObject({
      ok: false,
      field: "date",
    });
  });

  it("converts the form into a request with the move as a fraction", () => {
    expect(buildEventRequest({ date: "2026-01-06", type: "MACRO", move: "5" })).toEqual({
      ok: true,
      request: { date: "2026-01-06", type: "MACRO", expectedMove: 0.05 },
    });
  });

  it.each(["", "  "])("omits expectedMove when the move is %j", (move) => {
    const result = buildEventRequest({ date: "2026-01-06", type: "CORPORATE", move });

    expect(result).toEqual({
      ok: true,
      request: { date: "2026-01-06", type: "CORPORATE" },
    });
    expect(result.ok && "expectedMove" in result.request).toBe(false);
  });
});

describe("sortEvents", () => {
  it("orders by date and then by the order of the types", () => {
    const events = [
      event({ id: "a", date: "2026-02-01", type: "EARNINGS" }),
      event({ id: "b", date: "2026-01-06", type: "CORPORATE" }),
      event({ id: "c", date: "2026-01-06", type: "NEWS" }),
      event({ id: "d", date: "2026-01-06", type: "EARNINGS" }),
    ];

    expect(sortEvents(events).map((e) => e.id)).toEqual(["d", "c", "b", "a"]);
  });

  it("does not mutate its input", () => {
    const events = [event({ id: "a", date: "2026-02-01" }), event({ id: "b" })];
    const snapshot = [...events];

    const sorted = sortEvents(events);

    expect(events).toEqual(snapshot);
    expect(sorted).not.toBe(events);
  });
});

describe("affectsChain", () => {
  it.each([
    ["2026-01-07", "2026-01-06", true],
    ["2026-01-06", "2026-01-06", false],
    ["2026-01-05", "2026-01-06", false],
    ["2027-01-01", "2026-12-31", true],
  ])("event on %s with session %s gives %j", (date, session, expected) => {
    expect(affectsChain(event({ date }), session)).toBe(expected);
  });
});

describe("eventMarkers", () => {
  it("groups the events of a day with a candle and drops the ones without", () => {
    const events = [
      event({ id: "1", date: "2026-01-06", type: "EARNINGS" }),
      event({ id: "2", date: "2026-01-06", type: "MACRO" }),
      event({ id: "3", date: "2026-01-10", type: "NEWS" }),
      event({ id: "4", date: "2027-01-01", type: "NEWS" }),
    ];

    expect(eventMarkers(WEEK, events)).toEqual([
      { index: 1, types: ["EARNINGS", "MACRO"], label: "R·M" },
    ]);
  });

  it("orders the types of a day by EVENT_TYPES whatever the input order", () => {
    const events = [
      event({ id: "1", date: "2026-01-06", type: "CORPORATE" }),
      event({ id: "2", date: "2026-01-06", type: "NEWS" }),
    ];

    expect(eventMarkers(WEEK, events)).toEqual([
      { index: 1, types: ["NEWS", "CORPORATE"], label: "N·C" },
    ]);
  });

  it("returns one marker per day in candle order", () => {
    const events = [
      event({ id: "1", date: "2026-01-09", type: "NEWS" }),
      event({ id: "2", date: "2026-01-05", type: "MACRO" }),
    ];

    expect(eventMarkers(WEEK, events).map((m) => m.index)).toEqual([0, 4]);
  });

  it("returns no markers for empty inputs", () => {
    expect(eventMarkers([], [])).toEqual([]);
    expect(eventMarkers(WEEK, [])).toEqual([]);
    expect(eventMarkers([], [event()])).toEqual([]);
  });
});

describe("sliceEventMarkers", () => {
  const markers = eventMarkers(WEEK, [event({ date: "2026-01-06", type: "EARNINGS" })]);

  it("shifts the index to the visible window", () => {
    expect(sliceEventMarkers(markers, 1)).toEqual([{ index: 0, types: ["EARNINGS"], label: "R" }]);
  });

  it("drops the markers before the window", () => {
    expect(sliceEventMarkers(markers, 2)).toEqual([]);
  });

  it("keeps the index when the window starts at 0", () => {
    expect(sliceEventMarkers(markers, 0)).toEqual(markers);
  });
});

describe("eventTooltip", () => {
  const markers = eventMarkers(WEEK, [
    event({ id: "1", date: "2026-01-06", type: "EARNINGS" }),
    event({ id: "2", date: "2026-01-06", type: "MACRO" }),
  ]);

  it("joins the labels of the types of the candle", () => {
    expect(eventTooltip(markers, 1)).toBe("Resultados · Macro");
  });

  it("returns null for a candle without events", () => {
    expect(eventTooltip(markers, 0)).toBeNull();
  });
});

describe("scheduled events client", () => {
  const BASE = `/api/v1/simulations/${SIMULATION_ID}/events`;
  const REQUEST: ScheduledEventRequest = {
    date: "2026-01-06",
    type: "EARNINGS",
    expectedMove: 0.05,
  };

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  function stubFetch(status: number, body?: unknown) {
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(
        new Response(body === undefined ? null : JSON.stringify(body), {
          status,
          headers: { "Content-Type": "application/json" },
        }),
      ),
    );
    vi.stubGlobal("fetch", fetchMock);
    return fetchMock;
  }

  it("lists the calendar of the asset", async () => {
    const calendar = { defaultExpectedMove: 0.05, events: [event()] };
    const fetchMock = stubFetch(200, calendar);

    await expect(listScheduledEvents(SIMULATION_ID)).resolves.toEqual(calendar);
    expect(fetchMock.mock.calls[0]?.[0]).toBe(BASE);
  });

  it("encodes the simulation id in the url", async () => {
    const fetchMock = stubFetch(200, { defaultExpectedMove: 0.05, events: [] });

    await listScheduledEvents("a b/c");

    expect(fetchMock.mock.calls[0]?.[0]).toBe("/api/v1/simulations/a%20b%2Fc/events");
  });

  it("posts the request as JSON and returns the created event", async () => {
    const fetchMock = stubFetch(201, event());

    await expect(createScheduledEvent(SIMULATION_ID, REQUEST)).resolves.toEqual(event());

    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe(BASE);
    expect(init?.method).toBe("POST");
    expect(init?.headers).toEqual({ "Content-Type": "application/json" });
    expect(init?.body).toBe(JSON.stringify(REQUEST));
  });

  it("puts the request on the event url", async () => {
    const fetchMock = stubFetch(200, event());

    await expect(updateScheduledEvent(SIMULATION_ID, EVENT_ID, REQUEST)).resolves.toEqual(event());

    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe(`${BASE}/${EVENT_ID}`);
    expect(init?.method).toBe("PUT");
    expect(init?.body).toBe(JSON.stringify(REQUEST));
  });

  it("deletes an event and accepts the empty 204 response", async () => {
    const fetchMock = stubFetch(204);

    await expect(deleteScheduledEvent(SIMULATION_ID, EVENT_ID)).resolves.toBeUndefined();

    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe(`${BASE}/${EVENT_ID}`);
    expect(init?.method).toBe("DELETE");
  });

  it("rejects with the status and parameter of an invalid event problem", async () => {
    stubFetch(400, {
      title: "Evento no válido",
      status: 400,
      detail: "Ya hay un evento de ese tipo ese día",
      parameter: "date",
    });

    const failure = createScheduledEvent(SIMULATION_ID, REQUEST);

    await expect(failure).rejects.toBeInstanceOf(ApiError);
    await expect(failure).rejects.toMatchObject({
      status: 400,
      parameter: "date",
      message: "Ya hay un evento de ese tipo ese día",
    });
  });

  it("rejects a failed delete with the status of the problem", async () => {
    stubFetch(404, { title: "Evento no encontrado", status: 404 });

    await expect(deleteScheduledEvent(SIMULATION_ID, EVENT_ID)).rejects.toMatchObject({
      status: 404,
    });
  });
});

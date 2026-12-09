import { afterEach, describe, expect, it, vi } from "vitest";
import {
  ApiError,
  getStatistics,
  type StatisticsReport,
  type StatisticsSection,
} from "../api/client";
import { formatDate } from "../format";
import {
  LOADING_MESSAGE,
  MISSING_MESSAGE,
  SHORT_SAMPLE_MESSAGE,
  correlogramTitle,
  headerFacts,
  histogramTitle,
  isStockId,
  metricRows,
  notFoundOutcome,
  pathIndexOf,
  sectionTitle,
  selectionOptions,
  selectionValue,
  statisticsErrorMessage,
} from "./report";

type Metric = StatisticsSection["metrics"][number];

const STOCK_ID = "00000000-0000-0000-0000-000000000001";
const TAIL_REFERENCE = 0.0026997960632601866;
const GENERIC_ERROR = "No se pudieron calcular las estadísticas. Inténtalo de nuevo.";
const NETWORK_ERROR = "No se pudo conectar con el servidor. Inténtalo de nuevo.";

const CONTRACT_METRIC_IDS = [
  "annualized-mean",
  "annualized-volatility",
  "skewness",
  "kurtosis",
  "tail-share",
  "worst-day",
  "best-day",
  "gap-mean",
  "gap-standard-deviation",
  "gap-kurtosis",
  "volume-absolute-return-correlation",
];

function metric(overrides: Partial<Metric> = {}): Metric {
  return { id: "skewness", unit: "NUMBER", value: 0, reference: null, ...overrides };
}

function section(metrics: Metric[], id = "distribution"): StatisticsSection {
  return { id, metrics, histograms: [], correlograms: [] };
}

function report(overrides: Partial<StatisticsReport> = {}): StatisticsReport {
  return {
    id: STOCK_ID,
    ticker: "ACME",
    source: "SIMULATED",
    firstDate: "2026-01-05",
    lastDate: "2026-12-31",
    sessions: 252,
    returns: 251,
    pathCount: 3,
    pathIndex: 0,
    shortSample: true,
    reliableReturns: 1260,
    sections: [],
    ...overrides,
  };
}

function factValue(facts: { label: string; value: string }[], label: string): string | undefined {
  return facts.find((fact) => fact.label === label)?.value;
}

describe("getStatistics", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  function stubFetch(status: number, body: unknown) {
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(
        new Response(JSON.stringify(body), {
          status,
          headers: { "Content-Type": "application/json" },
        }),
      ),
    );
    vi.stubGlobal("fetch", fetchMock);
    return fetchMock;
  }

  it.each([
    [0, `/api/v1/simulations/${STOCK_ID}/paths/0/statistics`],
    [2, `/api/v1/simulations/${STOCK_ID}/paths/2/statistics`],
    [null, `/api/v1/simulations/${STOCK_ID}/statistics`],
  ] as const)("requests path %j from %s", async (pathIndex, url) => {
    const fetchMock = stubFetch(200, report({ pathIndex }));

    await getStatistics(STOCK_ID, pathIndex);

    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls[0]?.[0]).toBe(url);
  });

  it("encodes the stock id in the url", async () => {
    const fetchMock = stubFetch(200, report());

    await getStatistics("a b/c", null);

    expect(fetchMock.mock.calls[0]?.[0]).toBe("/api/v1/simulations/a%20b%2Fc/statistics");
  });

  it("returns the report of the response body", async () => {
    const body = report({ pathIndex: null, shortSample: false });
    stubFetch(200, body);

    await expect(getStatistics(STOCK_ID, null)).resolves.toEqual(body);
  });

  it("rejects with the status of a problem response", async () => {
    stubFetch(404, { title: "Not Found", status: 404, detail: "Simulation not found" });

    const failure = getStatistics(STOCK_ID, 0);

    await expect(failure).rejects.toBeInstanceOf(ApiError);
    await expect(failure).rejects.toMatchObject({ status: 404 });
  });
});

describe("messages", () => {
  it("warns about a short sample", () => {
    expect(SHORT_SAMPLE_MESSAGE).toBe(
      "Muestra corta: con menos de 5 años de sesiones, la curtosis, las colas y el efecto apalancamiento no son fiables",
    );
  });

  it("tells that the stock is no longer in the watchlist", () => {
    expect(MISSING_MESSAGE).toBe("Esta acción ya no está en la watchlist.");
  });

  it("tells that the report is being computed", () => {
    expect(LOADING_MESSAGE).toBe("Calculando estadísticas…");
  });
});

describe("sectionTitle", () => {
  it.each([
    ["distribution", "Distribución"],
    ["memory", "Memoria"],
    ["leverage", "Apalancamiento"],
    ["gaps-volume", "Gaps y volumen"],
  ])("titles the %s section", (id, title) => {
    expect(sectionTitle(id)).toBe(title);
  });

  it("falls back to the id of an unknown section", () => {
    expect(sectionTitle("future-section")).toBe("future-section");
  });
});

describe("metricRows", () => {
  it("keeps the received order of the metrics", () => {
    const ids = [...CONTRACT_METRIC_IDS].reverse();

    const rows = metricRows(section(ids.map((id) => metric({ id }))));

    expect(rows.map((row) => row.id)).toEqual(ids);
  });

  it("labels every metric of the contract with its own text", () => {
    const rows = metricRows(section(CONTRACT_METRIC_IDS.map((id) => metric({ id }))));

    for (const row of rows) {
      expect(row.label, row.id).not.toBe(row.id);
      expect(row.label.trim(), row.id).not.toBe("");
    }
    expect(new Set(rows.map((row) => row.label)).size).toBe(CONTRACT_METRIC_IDS.length);
  });

  it("falls back to the id of an unknown metric", () => {
    const [row] = metricRows(section([metric({ id: "future-metric" })]));

    expect(row?.label).toBe("future-metric");
  });

  it.each([
    ["FRACTION", 0.1234, "12.34 %"],
    ["FRACTION", -0.05, "-5.00 %"],
    ["NUMBER", 3.14159, "3.142"],
    ["FRACTION", null, "—"],
    ["NUMBER", null, "—"],
  ] as const)("formats a %s value of %j as %j", (unit, value, text) => {
    const [row] = metricRows(section([metric({ unit, value })]));

    expect(row?.value).toBe(text);
  });

  it("formats the normal reference of the tail share", () => {
    const tail = metric({
      id: "tail-share",
      unit: "FRACTION",
      value: 0.004,
      reference: TAIL_REFERENCE,
    });

    const [row] = metricRows(section([tail]));

    expect(row?.reference).toBe("0.27 %");
  });

  it("has no reference when the metric has none", () => {
    const [row] = metricRows(section([metric({ reference: null })]));

    expect(row?.reference).toBeNull();
  });
});

describe("headerFacts", () => {
  it("describes the series of one path", () => {
    const facts = headerFacts(report({ pathIndex: 1, pathCount: 3 }));

    expect(facts).toEqual([
      { label: "Ticker", value: "ACME" },
      { label: "Origen", value: "Simulada" },
      { label: "Periodo", value: `${formatDate("2026-01-05")} → ${formatDate("2026-12-31")}` },
      { label: "Sesiones", value: "252" },
      { label: "Rendimientos", value: "251" },
      { label: "Base", value: "Camino 2 / 3" },
    ]);
  });

  it("marks a real ticker by its origin", () => {
    expect(factValue(headerFacts(report({ source: "TWELVE_DATA" })), "Origen")).toBe(
      "Real · Twelve Data",
    );
  });

  it("bases the mean report on every path", () => {
    expect(factValue(headerFacts(report({ pathIndex: null, pathCount: 3 })), "Base")).toBe(
      "Media de 3 caminos",
    );
  });

  it("names the only path of a single path stock", () => {
    expect(factValue(headerFacts(report({ pathIndex: 0, pathCount: 1 })), "Base")).toBe(
      "Camino 1 / 1",
    );
  });
});

describe("path selection", () => {
  it("offers no selector for a single path", () => {
    expect(selectionOptions(1)).toEqual([]);
  });

  it("offers every path and the mean", () => {
    expect(selectionOptions(3)).toEqual([
      { value: "0", label: "Camino 1" },
      { value: "1", label: "Camino 2" },
      { value: "2", label: "Camino 3" },
      { value: "media", label: "Media de los 3 caminos" },
    ]);
  });

  it.each([
    [0, "0"],
    [4, "4"],
    [null, "media"],
  ] as const)("round-trips path %j through the value %j", (pathIndex, value) => {
    expect(selectionValue(pathIndex)).toBe(value);
    expect(pathIndexOf(value)).toBe(pathIndex);
  });

  it.each(["", "x", "-1", "1.5", "MEDIA"])(
    "reads the invalid value %j as the first path",
    (value) => {
      expect(pathIndexOf(value)).toBe(0);
    },
  );
});

describe("notFoundOutcome", () => {
  it.each([1, 5])("retries the first path when path %j is missing", (pathIndex) => {
    expect(notFoundOutcome(pathIndex)).toBe("retry-first-path");
  });

  it.each([0, null])("reports a missing stock for path %j", (pathIndex) => {
    expect(notFoundOutcome(pathIndex)).toBe("missing");
  });
});

describe("isStockId", () => {
  it.each([
    STOCK_ID,
    "3f2504e0-4f89-11d3-9a0c-0305e82c3301",
    "3F2504E0-4F89-11D3-9A0C-0305E82C3301",
  ])("accepts the uuid %j", (id) => {
    expect(isStockId(id)).toBe(true);
  });

  it.each(["abc", "", `${STOCK_ID}0`, `x${STOCK_ID}`, "3f2504e0-4f89-11d3-9a0c-0305e82c330g"])(
    "rejects %j",
    (id) => {
      expect(isStockId(id)).toBe(false);
    },
  );
});

describe("statisticsErrorMessage", () => {
  it.each([
    ["a server error", new ApiError("NullPointerException in StatisticsService", 500)],
    ["an unavailable service", new ApiError("Service Unavailable", 503)],
    ["a client error", new ApiError("Escenario no encontrado", 404)],
    ["an unexpected error", new Error("boom")],
    ["a non error value", "boom"],
  ])("shows a generic Spanish message for %s", (_case, error) => {
    expect(statisticsErrorMessage(error)).toBe(GENERIC_ERROR);
  });

  it("tells that the server is unreachable on a network error", () => {
    expect(statisticsErrorMessage(new TypeError("Failed to fetch"))).toBe(NETWORK_ERROR);
  });
});

describe("chart titles", () => {
  it.each([
    ["returns", "Rendimientos diarios"],
    ["gaps", "Gap nocturno"],
    ["future-histogram", "future-histogram"],
  ])("titles the %s histogram", (id, title) => {
    expect(histogramTitle(id)).toBe(title);
  });

  it.each([
    ["returns", "Autocorrelación de r"],
    ["absolute-returns", "Autocorrelación de |r|"],
    ["leverage", "Correlación de r_t con |r_t+k|"],
    ["future-correlogram", "future-correlogram"],
  ])("titles the %s correlogram", (id, title) => {
    expect(correlogramTitle(id)).toBe(title);
  });
});

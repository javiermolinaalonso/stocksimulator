import { afterEach, describe, expect, it, vi } from "vitest";
import {
  ApiError,
  getForecast,
  type Forecast,
  type ForecastParameter,
  type ForecastStep,
} from "../api/client";
import { formatDate, formatPrice } from "../format";
import { MISSING_MESSAGE } from "../statistics/report";
import { forecastFacts, forecastFailure, isRetryable, parameterRows } from "./report";

const STOCK_ID = "00000000-0000-0000-0000-000000000001";
const GENERIC_ERROR = "No se pudo calcular la predicción. Inténtalo de nuevo.";
const NETWORK_ERROR = "No se pudo conectar con el servidor. Inténtalo de nuevo.";
const NOT_AVAILABLE = "El modelo necesita al menos 252 sesiones hasta el corte";
const NOT_CONVERGED = "La estimación de GJR-GARCH-t no converge con estos datos";

const GARCH_PARAMETERS: ForecastParameter[] = [
  { id: "annualDrift", unit: "FRACTION", value: -0.081234 },
  { id: "longRunVolatility", unit: "FRACTION", value: 0.2345 },
  { id: "alpha", unit: "NUMBER", value: 0.05 },
  { id: "beta", unit: "NUMBER", value: 0.9012345 },
  { id: "gamma", unit: "NUMBER", value: 0.08 },
  { id: "degreesOfFreedom", unit: "NUMBER", value: 7.65432 },
];

const GARCH_ROWS = [
  { id: "annualDrift", label: "Deriva anual", value: "-8.12 %" },
  { id: "longRunVolatility", label: "Volatilidad a largo plazo", value: "23.45 %" },
  { id: "alpha", label: "α (reacción)", value: "0.050" },
  { id: "beta", label: "β (persistencia)", value: "0.901" },
  { id: "gamma", label: "γ (asimetría)", value: "0.080" },
  { id: "degreesOfFreedom", label: "ν (grados de libertad)", value: "7.654" },
];

function step(date: string, p5: number, p50: number, p95: number): ForecastStep {
  return {
    date,
    price: { p5, p25: (p5 + p50) / 2, p50, p75: (p50 + p95) / 2, p95 },
    volatility: { p5: 0.21, p25: 0.21, p50: 0.21, p75: 0.21, p95: 0.21 },
  };
}

function forecast(overrides: Partial<Forecast> = {}): Forecast {
  return {
    simulationId: STOCK_ID,
    ticker: "ACME",
    pathIndex: 0,
    session: "2026-12-01",
    lastClose: 101.2346,
    model: "gjr-garch-t",
    horizon: 2,
    parameters: GARCH_PARAMETERS,
    steps: [step("2026-12-02", 98.1, 101.3, 104.5), step("2026-12-03", 96.4, 101.9, 1107.25)],
    ...overrides,
  };
}

describe("getForecast", () => {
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
    [0, "gbm", 20],
    [3, "gjr-garch-t", 60],
  ] as const)(
    "requests path %j with model %s and horizon %j",
    async (pathIndex, model, horizon) => {
      const fetchMock = stubFetch(200, forecast());

      await getForecast(STOCK_ID, pathIndex, "2026-12-01", model, horizon);

      expect(fetchMock).toHaveBeenCalledTimes(1);
      expect(fetchMock.mock.calls[0]?.[0]).toBe(
        `/api/v1/simulations/${STOCK_ID}/paths/${pathIndex}/forecast` +
          `?session=2026-12-01&model=${model}&horizon=${horizon}`,
      );
    },
  );

  it("encodes the stock id and the query values", async () => {
    const fetchMock = stubFetch(200, forecast());

    await getForecast("a b/c", 0, "x&y", "gbm", 20);

    expect(fetchMock.mock.calls[0]?.[0]).toBe(
      "/api/v1/simulations/a%20b%2Fc/paths/0/forecast?session=x%26y&model=gbm&horizon=20",
    );
  });

  it("returns the forecast of the response body", async () => {
    const body = forecast();
    stubFetch(200, body);

    await expect(getForecast(STOCK_ID, 0, "2026-12-01", "gjr-garch-t", 2)).resolves.toEqual(body);
  });

  it("rejects with the status, detail and parameter of a problem response", async () => {
    stubFetch(422, {
      title: "La estimación no converge",
      status: 422,
      detail: NOT_CONVERGED,
      parameter: "model",
    });

    const failure = getForecast(STOCK_ID, 0, "2026-12-01", "gjr-garch-t", 20);

    await expect(failure).rejects.toBeInstanceOf(ApiError);
    await expect(failure).rejects.toMatchObject({
      status: 422,
      message: NOT_CONVERGED,
      parameter: "model",
    });
  });
});

describe("parameterRows", () => {
  it("labels the six GARCH parameters and formats fractions and numbers", () => {
    expect(parameterRows(forecast())).toEqual(GARCH_ROWS);
  });

  it("keeps the received order", () => {
    const reversed = forecast({ parameters: [...GARCH_PARAMETERS].reverse() });

    expect(parameterRows(reversed)).toEqual([...GARCH_ROWS].reverse());
  });

  it("falls back to the id of an unknown parameter", () => {
    const unknown = forecast({
      parameters: [{ id: "futureParameter", unit: "NUMBER", value: 1 }],
    });

    expect(parameterRows(unknown)).toEqual([
      { id: "futureParameter", label: "futureParameter", value: "1.000" },
    ]);
  });
});

describe("forecastFacts", () => {
  it("lists cut, last close, model, horizon and the price of the last session", () => {
    expect(forecastFacts(forecast())).toEqual([
      { label: "Corte", value: formatDate("2026-12-01") },
      { label: "Último cierre", value: formatPrice(101.2346) },
      { label: "Modelo", value: "GJR-GARCH (t de Student)" },
      { label: "Horizonte", value: "2 sesiones" },
      { label: "Mediana final", value: formatPrice(101.9) },
      { label: "Rango 5–95 % final", value: `${formatPrice(96.4)} – ${formatPrice(1107.25)}` },
    ]);
  });

  it("writes a one session horizon in singular", () => {
    const facts = forecastFacts(
      forecast({ horizon: 1, steps: [step("2026-12-02", 98.1, 101.3, 104.5)] }),
    );

    expect(facts.find((fact) => fact.label === "Horizonte")?.value).toBe("1 sesión");
  });

  it("names the Brownian model", () => {
    const facts = forecastFacts(forecast({ model: "gbm" }));

    expect(facts.find((fact) => fact.label === "Modelo")?.value).toBe("Browniano geométrico");
  });
});

describe("forecastFailure", () => {
  it("treats a 404 as an empty state", () => {
    expect(forecastFailure(new ApiError("Simulation not found", 404))).toEqual({
      kind: "empty",
      message: MISSING_MESSAGE,
    });
  });

  it.each([
    new ApiError(NOT_AVAILABLE, 400, "session"),
    new ApiError("El horizonte debe estar entre 1 y 60", 400, "horizon"),
    new ApiError(NOT_CONVERGED, 422, "model"),
    new ApiError(NOT_CONVERGED, 422),
  ])("shows the server message of %o", (error) => {
    expect(forecastFailure(error)).toEqual({ kind: "error", message: error.message });
  });

  it.each([
    new ApiError("NullPointerException in ForecastService", 500),
    new ApiError("Service Unavailable", 503),
    new ApiError("Failed to convert value of type java.lang.String", 400),
  ])("hides the server text of %o behind the generic message", (error) => {
    expect(forecastFailure(error)).toEqual({ kind: "error", message: GENERIC_ERROR });
  });

  it("tells that the server is unreachable on a network error", () => {
    expect(forecastFailure(new TypeError("Failed to fetch"))).toEqual({
      kind: "error",
      message: NETWORK_ERROR,
    });
  });

  it.each([new Error("boom"), "boom", null, undefined])(
    "falls back to the generic message for %o",
    (error) => {
      expect(forecastFailure(error)).toEqual({ kind: "error", message: GENERIC_ERROR });
    },
  );
});

describe("isRetryable", () => {
  it.each([
    new ApiError(NOT_AVAILABLE, 400, "session"),
    new ApiError("x", 400),
    new ApiError(NOT_CONVERGED, 422, "model"),
  ])("does not retry %o because the answer would be the same", (error) => {
    expect(isRetryable(error)).toBe(false);
  });

  it.each([new TypeError("Failed to fetch"), new ApiError("x", 500)])("retries %o", (error) => {
    expect(isRetryable(error)).toBe(true);
  });
});

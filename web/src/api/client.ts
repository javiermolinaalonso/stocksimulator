import type { components } from "./schema";

type Schemas = components["schemas"];

type DeepRequired<T> = T extends (infer U)[]
  ? DeepRequired<U>[]
  : T extends object
    ? { [K in keyof T]-?: DeepRequired<T[K]> }
    : T;

export type SimulationRequest = Schemas["SimulationRequestDto"];
export type TickerImportRequest = Schemas["TickerImportRequestDto"];
export type MarketData = DeepRequired<Schemas["MarketDataDto"]>;
// openapi-typescript descarta el null de `market` porque el schema lo declara junto a un $ref.
export type GenerationModel = DeepRequired<Schemas["GenerationModelDto"]>;
// Lo mismo ocurre con `model`, que es null en las acciones reales.
export type SimulationResponse = Omit<
  DeepRequired<Schemas["SimulationResponseDto"]>,
  "market" | "model"
> & {
  market: MarketData | null;
  model: GenerationModel | null;
};
export type SimulationSummary = DeepRequired<Schemas["SimulationSummaryDto"]>;
export type AssetSource = SimulationSummary["source"];
export type Candle = DeepRequired<Schemas["CandleDto"]>;

export type StrategyParameter = Omit<
  DeepRequired<Schemas["StrategyParameterDto"]>,
  "min" | "max"
> & { min: number | null; max: number | null };
export type StrategyDescriptor = Omit<DeepRequired<Schemas["StrategyDto"]>, "parameters"> & {
  parameters: StrategyParameter[];
};
export type PriceModel = Omit<DeepRequired<Schemas["PriceModelDto"]>, "parameters"> & {
  parameters: StrategyParameter[];
};
export type PriceModelRequest = Schemas["PriceModelRequestDto"];
export type BacktestRequest = Schemas["BacktestRequestDto"];
export type BacktestResponse = DeepRequired<Schemas["BacktestResponseDto"]>;

export type StrategySimulationRequest = Schemas["StrategySimulationRequestDto"];
export type DistributionDto = DeepRequired<Schemas["DistributionDto"]>;
// springdoc no marca winRatePercent como nullable aunque el backend lo devuelve null sin operaciones.
export type StrategySimulationSummary = Omit<
  DeepRequired<Schemas["StrategySimulationSummaryDto"]>,
  "winRatePercent"
> & { winRatePercent: DistributionDto | null };
export type StrategySimulationResponse = Omit<
  DeepRequired<Schemas["StrategySimulationResponseDto"]>,
  "summary"
> & { summary: StrategySimulationSummary };
export type StrategyScenarioDetail = DeepRequired<Schemas["StrategyScenarioDetailDto"]>;

export type StatisticsReport = DeepRequired<Schemas["StatisticsReportDto"]>;
export type StatisticsSection = DeepRequired<Schemas["StatisticsSectionDto"]>;
export type StatisticsBin = DeepRequired<Schemas["StatisticsBinDto"]>;
export type Correlogram = DeepRequired<Schemas["CorrelogramDto"]>;

export type OptionChain = DeepRequired<Schemas["OptionChainDto"]>;
export type OptionExpiry = DeepRequired<Schemas["OptionExpiryDto"]>;
export type OptionStrike = DeepRequired<Schemas["OptionStrikeDto"]>;
export type OptionContract = DeepRequired<Schemas["OptionContractDto"]>;
export type OptionTenor = OptionExpiry["tenor"];

export type Forecast = DeepRequired<Schemas["ForecastDto"]>;
export type ForecastStep = DeepRequired<Schemas["ForecastStepDto"]>;
export type ForecastParameter = DeepRequired<Schemas["ForecastParameterDto"]>;

export type RangeValidation = DeepRequired<Schemas["RangeValidationDto"]>;
export type RangeSummary = DeepRequired<Schemas["RangeSummaryDto"]>;
export type RangeDay = DeepRequired<Schemas["RangeDayDto"]>;

export type ScheduledEvent = DeepRequired<Schemas["ScheduledEventDto"]>;
export type ScheduledEventCalendar = DeepRequired<Schemas["ScheduledEventCalendarDto"]>;
export type ScheduledEventRequest = Schemas["ScheduledEventRequestDto"];
export type ScheduledEventType = ScheduledEvent["type"];

export class ApiError extends Error {
  readonly status: number;
  readonly parameter?: string;

  constructor(message: string, status: number, parameter?: string) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    if (parameter !== undefined) {
      this.parameter = parameter;
    }
  }
}

type Problem = Schemas["ProblemDetail"] & { parameter?: unknown };

async function request<T>(input: string, init?: RequestInit): Promise<T> {
  const response = await fetch(input, init);
  if (!response.ok) {
    const problem = await readProblem(response);
    const message = problem.detail ?? problem.title ?? `HTTP ${response.status}`;
    const parameter = typeof problem.parameter === "string" ? problem.parameter : undefined;
    throw new ApiError(message, response.status, parameter);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

async function readProblem(response: Response): Promise<Problem> {
  try {
    return (await response.json()) as Problem;
  } catch {
    return {};
  }
}

export function listSimulations(): Promise<SimulationSummary[]> {
  return request<SimulationSummary[]>("/api/v1/simulations");
}

export function getSimulation(id: string): Promise<SimulationResponse> {
  return request<SimulationResponse>(`/api/v1/simulations/${encodeURIComponent(id)}`);
}

export function listStrategies(): Promise<StrategyDescriptor[]> {
  return request<StrategyDescriptor[]>("/api/v1/strategies");
}

export function listPriceModels(): Promise<PriceModel[]> {
  return request<PriceModel[]>("/api/v1/price-models");
}

export function runBacktest(
  simulationId: string,
  pathIndex: number,
  body: BacktestRequest,
): Promise<BacktestResponse> {
  const path = `/api/v1/simulations/${encodeURIComponent(simulationId)}/paths/${pathIndex}/backtests`;
  return request<BacktestResponse>(path, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

export function runStrategySimulation(
  body: StrategySimulationRequest,
): Promise<StrategySimulationResponse> {
  return request<StrategySimulationResponse>("/api/v1/strategy-simulations", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

export function runStrategyScenario(
  index: number,
  body: StrategySimulationRequest,
): Promise<StrategyScenarioDetail> {
  return request<StrategyScenarioDetail>(`/api/v1/strategy-simulations/scenarios/${index}`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

export function importTicker(body: TickerImportRequest): Promise<SimulationResponse> {
  return request<SimulationResponse>("/api/v1/ticker-imports", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

export function getStatistics(id: string, pathIndex: number | null): Promise<StatisticsReport> {
  const base = `/api/v1/simulations/${encodeURIComponent(id)}`;
  const url = pathIndex === null ? `${base}/statistics` : `${base}/paths/${pathIndex}/statistics`;
  return request<StatisticsReport>(url);
}

export function getOptionChain(
  id: string,
  pathIndex: number,
  session: string,
): Promise<OptionChain> {
  const base = `/api/v1/simulations/${encodeURIComponent(id)}/paths/${pathIndex}/option-chain`;
  return request<OptionChain>(`${base}?session=${encodeURIComponent(session)}`);
}

export function getForecast(
  id: string,
  pathIndex: number,
  session: string,
  model: string,
  horizon: number,
): Promise<Forecast> {
  const base = `/api/v1/simulations/${encodeURIComponent(id)}/paths/${pathIndex}/forecast`;
  const params = new URLSearchParams({ session, model, horizon: String(horizon) });
  return request<Forecast>(`${base}?${params.toString()}`);
}

export interface RangeValidationQuery {
  from: string;
  to: string;
  model: string;
  horizon: number;
  inner: number;
  outer: number;
}

export function getForecastValidation(
  id: string,
  pathIndex: number,
  query: RangeValidationQuery,
): Promise<RangeValidation> {
  const base = `/api/v1/simulations/${encodeURIComponent(id)}/paths/${pathIndex}/forecast/validation`;
  const params = new URLSearchParams({
    from: query.from,
    to: query.to,
    model: query.model,
    horizon: String(query.horizon),
    inner: String(query.inner),
    outer: String(query.outer),
  });
  return request<RangeValidation>(`${base}?${params.toString()}`);
}

function eventsPath(simulationId: string): string {
  return `/api/v1/simulations/${encodeURIComponent(simulationId)}/events`;
}

function sendEvent(
  method: "POST" | "PUT",
  url: string,
  body: ScheduledEventRequest,
): Promise<ScheduledEvent> {
  return request<ScheduledEvent>(url, {
    method,
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

export function listScheduledEvents(id: string): Promise<ScheduledEventCalendar> {
  return request<ScheduledEventCalendar>(eventsPath(id));
}

export function createScheduledEvent(
  id: string,
  body: ScheduledEventRequest,
): Promise<ScheduledEvent> {
  return sendEvent("POST", eventsPath(id), body);
}

export function updateScheduledEvent(
  id: string,
  eventId: string,
  body: ScheduledEventRequest,
): Promise<ScheduledEvent> {
  return sendEvent("PUT", `${eventsPath(id)}/${encodeURIComponent(eventId)}`, body);
}

export function deleteScheduledEvent(id: string, eventId: string): Promise<void> {
  return request<void>(`${eventsPath(id)}/${encodeURIComponent(eventId)}`, { method: "DELETE" });
}

export function createSimulation(body: SimulationRequest): Promise<SimulationResponse> {
  return request<SimulationResponse>("/api/v1/simulations", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

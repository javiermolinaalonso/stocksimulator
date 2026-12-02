import type { components } from "./schema";

type Schemas = components["schemas"];

type DeepRequired<T> = T extends (infer U)[]
  ? DeepRequired<U>[]
  : T extends object
    ? { [K in keyof T]-?: DeepRequired<T[K]> }
    : T;

export type SimulationRequest = Schemas["SimulationRequestDto"];
export type SimulationResponse = DeepRequired<Schemas["SimulationResponseDto"]>;
export type SimulationSummary = DeepRequired<Schemas["SimulationSummaryDto"]>;
export type Candle = DeepRequired<Schemas["CandleDto"]>;

export class ApiError extends Error {
  readonly status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = "ApiError";
    this.status = status;
  }
}

async function request<T>(input: string, init?: RequestInit): Promise<T> {
  const response = await fetch(input, init);
  if (!response.ok) {
    const problem = await readProblem(response);
    const message = problem.detail ?? problem.title ?? `HTTP ${response.status}`;
    throw new ApiError(message, response.status);
  }
  return (await response.json()) as T;
}

async function readProblem(response: Response): Promise<Schemas["ProblemDetail"]> {
  try {
    return (await response.json()) as Schemas["ProblemDetail"];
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

export function createSimulation(body: SimulationRequest): Promise<SimulationResponse> {
  return request<SimulationResponse>("/api/v1/simulations", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

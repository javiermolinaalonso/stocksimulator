import {
  ApiError,
  type OptionChain,
  type OptionContract,
  type OptionExpiry,
  type OptionStrike,
  type OptionTenor,
} from "../api/client";
import { formatDate, formatPrice, formatVolatility, formatVolume } from "../format";
import { MISSING_MESSAGE } from "../statistics/report";

export const LOADING_MESSAGE = "Calculando la cadena de opciones…";
export const NO_SESSIONS_MESSAGE = "Esta acción no tiene sesiones.";
export const NO_EXPIRIES_MESSAGE = "No hay vencimientos listados en esta sesión.";
export const NO_STRIKES_MESSAGE = "Este vencimiento no tiene strikes cotizados.";
export const GENERIC_ERROR = "No se pudo calcular la cadena de opciones. Inténtalo de nuevo.";
export const NETWORK_ERROR = "No se pudo conectar con el servidor. Inténtalo de nuevo.";

const MINUS = "−";

// Misma regla que CandleVolatility.HISTORY_SESSIONS del backend; la API no la publica.
export const MIN_PRIOR_SESSIONS = 252;

export interface SelectOption {
  value: string;
  label: string;
}

export interface ContractCells {
  bid: string;
  ask: string;
  iv: string;
  delta: string;
  volume: string;
  openInterest: string;
}

export interface ChainRow {
  strike: number;
  label: string;
  atm: boolean;
  call: ContractCells;
  put: ContractCells;
}

export interface ChainFact {
  label: string;
  value: string;
}

export interface OptionsFailure {
  kind: "empty" | "error";
  message: string;
}

export function chainSessions(dates: readonly string[]): string[] {
  return dates.slice(MIN_PRIOR_SESSIONS);
}

export function insufficientHistoryMessage(sessionCount: number): string {
  return `La cadena de opciones necesita ${MIN_PRIOR_SESSIONS} sesiones previas a la sesión elegida y esta acción solo tiene ${sessionCount}.`;
}

export function resolveSession(dates: readonly string[], requested: string | null): string | null {
  if (dates.length === 0) {
    return null;
  }
  if (requested !== null && dates.includes(requested)) {
    return requested;
  }
  return dates[dates.length - 1] ?? null;
}

export function sessionOptions(dates: readonly string[]): SelectOption[] {
  return [...dates].reverse().map((value) => ({ value, label: formatDate(value) }));
}

export function resolveExpiry(chain: OptionChain, requested: string | null): OptionExpiry | null {
  const listed =
    requested === null ? undefined : chain.expiries.find((e) => e.expiry === requested);
  if (listed !== undefined) {
    return listed;
  }
  return chain.expiries.find((e) => e.tenor !== "ZERO_DTE") ?? chain.expiries[0] ?? null;
}

const TENOR_LABELS: Record<OptionTenor, string> = {
  ZERO_DTE: "0DTE",
  MONTHLY: "Mensual",
  QUARTERLY: "Trimestral",
};

export function tenorLabel(tenor: OptionTenor): string {
  return TENOR_LABELS[tenor];
}

export function expiryOptions(chain: OptionChain): SelectOption[] {
  return chain.expiries.map((e) => ({
    value: e.expiry,
    label: `${formatDate(e.expiry)} · ${tenorLabel(e.tenor)} · ${e.daysToExpiry} d`,
  }));
}

export function atmStrike(strikes: readonly OptionStrike[], spot: number): number | null {
  let best: number | null = null;
  for (const { strike } of strikes) {
    if (best === null) {
      best = strike;
      continue;
    }
    const distance = Math.abs(strike - spot);
    const bestDistance = Math.abs(best - spot);
    if (distance < bestDistance || (distance === bestDistance && strike < best)) {
      best = strike;
    }
  }
  return best;
}

function formatDelta(delta: number): string {
  const text = Math.abs(delta).toFixed(3);
  return delta < 0 && text !== "0.000" ? `${MINUS}${text}` : text;
}

function cells(contract: OptionContract): ContractCells {
  return {
    bid: formatPrice(contract.bid),
    ask: formatPrice(contract.ask),
    iv: formatVolatility(contract.impliedVolatility),
    delta: formatDelta(contract.delta),
    volume: formatVolume(contract.volume),
    openInterest: formatVolume(contract.openInterest),
  };
}

export function chainRows(expiry: OptionExpiry, spot: number): ChainRow[] {
  const atm = atmStrike(expiry.strikes, spot);
  return expiry.strikes.map((s) => ({
    strike: s.strike,
    label: formatPrice(s.strike),
    atm: s.strike === atm,
    call: cells(s.call),
    put: cells(s.put),
  }));
}

export function chainFacts(chain: OptionChain): ChainFact[] {
  return [
    { label: "Sesión", value: formatDate(chain.session) },
    { label: "Spot", value: formatPrice(chain.spot) },
    { label: "Tipo sin riesgo", value: formatVolatility(chain.riskFreeRate) },
    { label: "Camino", value: `Camino ${chain.pathIndex + 1}` },
  ];
}

export function optionsFailure(error: unknown): OptionsFailure {
  if (error instanceof ApiError) {
    if (error.status === 404) {
      return { kind: "empty", message: MISSING_MESSAGE };
    }
    return { kind: "error", message: GENERIC_ERROR };
  }
  if (error instanceof TypeError) {
    return { kind: "error", message: NETWORK_ERROR };
  }
  return { kind: "error", message: GENERIC_ERROR };
}

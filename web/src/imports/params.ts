export type ImportFieldName = "ticker" | "from" | "to";

export const MAX_IMPORT_YEARS = 20;
export const DEFAULT_IMPORT_YEARS = 10;

const TICKER_PATTERN = /^[A-Z0-9.^=-]{1,20}$/;
const ISO_DATE = /^(\d{4})-(\d{2})-(\d{2})$/;

const MESSAGES = {
  ticker: "El ticker debe tener entre 1 y 20 caracteres: letras, números, punto, guion, ^ o =.",
  from: "La fecha «desde» no es válida.",
  to: "La fecha «hasta» no es válida.",
  order: "La fecha «hasta» debe ser posterior a «desde».",
  future: "La fecha «hasta» no puede ser posterior a hoy.",
  tooLong: `El periodo no puede superar ${MAX_IMPORT_YEARS} años.`,
} as const;

export type ImportParseResult =
  | { ok: true; value: { ticker: string; from: string; to: string } }
  | { ok: false; field: ImportFieldName; message: string };

function pad(value: number, width: number): string {
  return String(value).padStart(width, "0");
}

function daysInMonth(year: number, month: number): number {
  return new Date(Date.UTC(year, month, 0)).getUTCDate();
}

function isValidIsoDate(value: string): boolean {
  const match = ISO_DATE.exec(value);
  if (match === null) {
    return false;
  }
  const [year, month, day] = [Number(match[1]), Number(match[2]), Number(match[3])];
  return month >= 1 && month <= 12 && day >= 1 && day <= daysInMonth(year, month);
}

// Igual que LocalDate.plusYears: el 29 de febrero cae al 28 si el año destino no es bisiesto.
export function addYears(isoDate: string, years: number): string {
  const match = ISO_DATE.exec(isoDate);
  if (match === null) {
    return isoDate;
  }
  const year = Number(match[1]) + years;
  const month = Number(match[2]);
  const day = Math.min(Number(match[3]), daysInMonth(year, month));
  return `${pad(year, 4)}-${pad(month, 2)}-${pad(day, 2)}`;
}

export function defaultImportPeriod(today: string): { from: string; to: string } {
  return { from: addYears(today, -DEFAULT_IMPORT_YEARS), to: today };
}

export function parseImportForm(
  read: (name: ImportFieldName) => string,
  today: string,
): ImportParseResult {
  const ticker = read("ticker").trim().toUpperCase();
  const from = read("from");
  const to = read("to");

  if (!TICKER_PATTERN.test(ticker)) {
    return { ok: false, field: "ticker", message: MESSAGES.ticker };
  }
  if (!isValidIsoDate(from)) {
    return { ok: false, field: "from", message: MESSAGES.from };
  }
  if (!isValidIsoDate(to)) {
    return { ok: false, field: "to", message: MESSAGES.to };
  }
  if (from >= to) {
    return { ok: false, field: "to", message: MESSAGES.order };
  }
  if (to > today) {
    return { ok: false, field: "to", message: MESSAGES.future };
  }
  if (from < addYears(to, -MAX_IMPORT_YEARS)) {
    return { ok: false, field: "from", message: MESSAGES.tooLong };
  }
  return { ok: true, value: { ticker, from, to } };
}

function isImportField(value: string | undefined): value is ImportFieldName {
  return value === "ticker" || value === "from" || value === "to";
}

export function importFieldError(error: {
  status: number;
  message: string;
  parameter?: string;
}): { field: ImportFieldName; message: string } | null {
  return isImportField(error.parameter) ? { field: error.parameter, message: error.message } : null;
}

export function importingLabel(ticker: string): string {
  return `Importando ${ticker}…`;
}

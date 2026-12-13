const priceFormatter = new Intl.NumberFormat("es-ES", {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

const wholeFormatter = new Intl.NumberFormat("es-ES", {
  maximumFractionDigits: 0,
});

const compactFormatter = new Intl.NumberFormat("es-ES", {
  notation: "compact",
  maximumFractionDigits: 1,
});

const dateFormatter = new Intl.DateTimeFormat("es-ES", {
  day: "2-digit",
  month: "short",
  year: "numeric",
  timeZone: "UTC",
});

const shortDateFormatter = new Intl.DateTimeFormat("es-ES", {
  day: "2-digit",
  month: "short",
  timeZone: "UTC",
});

export function formatPrice(value: number): string {
  return priceFormatter.format(value);
}

export function formatMoney(value: number): string {
  const rounded = wholeFormatter.format(Math.abs(value));
  const sign = value < 0 && rounded !== "0" ? "-" : "";
  return `${sign}$${rounded}`;
}

export function formatPercent(value: number): string {
  const sign = value > 0 ? "+" : "";
  return `${sign}${value.toFixed(2)} %`;
}

export function formatVolume(value: number): string {
  return compactFormatter.format(value);
}

export function formatVolatility(value: number): string {
  return `${(value * 100).toFixed(2)} %`;
}

export function formatDate(iso: string): string {
  return dateFormatter.format(toUtcDate(iso));
}

export function formatShortDate(iso: string): string {
  return shortDateFormatter.format(toUtcDate(iso));
}

export function toUtcDate(iso: string): Date {
  return new Date(`${iso}T00:00:00Z`);
}

export function trendClass(value: number): "up" | "down" | "flat" {
  if (value > 0) {
    return "up";
  }
  if (value < 0) {
    return "down";
  }
  return "flat";
}

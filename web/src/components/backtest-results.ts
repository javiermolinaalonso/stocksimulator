import { escapeHtml } from "../dom";
import {
  NO_TRADES_MESSAGE,
  hasTrades,
  metricGroups,
  tradeRows,
  type MetricRow,
  type ResultsData,
  type TradeRow,
} from "../backtest/presentation";

export type ResultsState =
  | { kind: "idle" }
  | { kind: "loading" }
  | { kind: "error"; message: string }
  | { kind: "ready"; response: ResultsData; strategyName: string };

export interface BacktestResults {
  element: HTMLElement;
  render(state: ResultsState): void;
}

const TRADE_HEADS = [
  "Entrada",
  "Precio entrada",
  "Salida",
  "Precio salida",
  "Rentabilidad",
  "Capital invertido",
  "Capital recuperado",
  "Beneficio",
  "Observaciones",
];

export function createBacktestResults(): BacktestResults {
  const element = document.createElement("section");
  element.className = "backtest-results";
  element.setAttribute("aria-label", "Resultados de la estrategia");
  element.setAttribute("aria-live", "polite");
  element.hidden = true;

  function render(state: ResultsState): void {
    element.hidden = state.kind === "idle";
    element.setAttribute("aria-busy", String(state.kind === "loading"));
    switch (state.kind) {
      case "idle":
        element.innerHTML = "";
        break;
      case "loading":
        element.innerHTML = `<p class="empty-state">Calculando resultados…</p>`;
        break;
      case "error":
        element.innerHTML = `<p class="empty-state results-error" role="alert">${escapeHtml(state.message)}</p>`;
        break;
      case "ready":
        element.innerHTML = readyHtml(state.response, state.strategyName);
        break;
    }
  }

  return { element, render };
}

function metricsHtml(rows: MetricRow[]): string {
  return rows
    .map(
      (row) =>
        `<div class="stat"><dt>${escapeHtml(row.label)}</dt><dd>${escapeHtml(row.value)}</dd></div>`,
    )
    .join("");
}

function readyHtml(response: ResultsData, strategyName: string): string {
  const groups = metricGroups(response, strategyName)
    .map(
      (group) => `
      <section class="results-group results-group-${group.id}">
        <h3 class="results-group-title">${escapeHtml(group.title)}</h3>
        <dl class="stats-grid results-metrics">${metricsHtml(group.rows)}</dl>
      </section>`,
    )
    .join("");
  const trades = hasTrades(response)
    ? tradesTable(tradeRows(response))
    : `<p class="empty-state">${NO_TRADES_MESSAGE}</p>`;
  return `
    <h2 class="results-title">Resultados</h2>
    <div class="results-groups">${groups}</div>
    ${trades}
  `;
}

function tradesTable(rows: TradeRow[]): string {
  const heads = TRADE_HEADS.map((label) => `<th scope="col">${label}</th>`).join("");
  const body = rows
    .map(
      (row) => `<tr>
          <td>${row.entryDate}</td>
          <td>${row.entryPrice}</td>
          <td>${row.exitDate}</td>
          <td>${row.exitPrice}</td>
          <td class="trend ${row.trend}">${row.returnPercent}</td>
          <td>${row.entryCapital}</td>
          <td>${row.exitCapital}</td>
          <td class="trend ${row.trend}">${row.profit}</td>
          <td class="results-note">${row.closedAtEnd}</td>
        </tr>`,
    )
    .join("");
  return `
    <div class="results-scroll">
      <table class="results-table">
        <caption>Operaciones</caption>
        <thead><tr>${heads}</tr></thead>
        <tbody>${body}</tbody>
      </table>
    </div>
  `;
}

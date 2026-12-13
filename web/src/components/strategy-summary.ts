import type { StrategySimulationResponse } from "../api/client";
import { escapeHtml } from "../dom";
import { pairMarkup } from "./value-pair";
import {
  SUMMARY_COLUMNS,
  SUMMARY_TITLE,
  histogramBars,
  kpis,
  pairSideChars,
  summaryRows,
  type HistogramBar,
} from "../strategy-simulation/summary";

export function createStrategySummary(response: StrategySimulationResponse): HTMLElement {
  const element = document.createElement("div");
  element.className = "strategy-summary";
  element.innerHTML = `
    <dl class="kpi-row">
      ${kpis(response.summary)
        .map(
          (kpi) => `
        <div class="kpi">
          <dt>${escapeHtml(kpi.label)}</dt>
          <dd class="trend ${kpi.trend}">${escapeHtml(kpi.value)}</dd>
        </div>`,
        )
        .join("")}
    </dl>
    <div class="summary-columns">
      <section class="summary-block" aria-labelledby="histogram-title">
        <h3 class="results-title" id="histogram-title">Distribución de rentabilidad</h3>
        ${histogramMarkup(histogramBars(response.histogram))}
      </section>
      <section class="summary-block" aria-labelledby="summary-table-title">
        <h3 class="results-title" id="summary-table-title">${escapeHtml(SUMMARY_TITLE)}</h3>
        ${tableMarkup(response)}
      </section>
    </div>
  `;
  return element;
}

function histogramMarkup(bars: HistogramBar[]): string {
  if (bars.length === 0) {
    return `<p class="empty-state">Sin datos para el histograma.</p>`;
  }
  const columns = bars
    .map(
      (bar) => `
      <li class="histogram-column">
        <div class="histogram-bar" role="img" style="height: ${bar.heightPercent}%"
             title="${escapeHtml(bar.label)}" aria-label="${escapeHtml(bar.label)}">
          <span class="histogram-gain" style="flex-grow: ${bar.gainCount}"></span>
          <span class="histogram-loss" style="flex-grow: ${bar.lossCount}"></span>
        </div>
      </li>`,
    )
    .join("");
  const labels = bars
    .map((bar) => `<li class="histogram-label">${escapeHtml(bar.range)}</li>`)
    .join("");
  return `
    <div class="histogram">
      <ul class="histogram-bars">${columns}</ul>
      <ul class="histogram-labels">${labels}</ul>
      <p class="histogram-legend">
        <span class="legend-key loss">Sin beneficio</span>
        <span class="legend-key gain">Con beneficio</span>
      </p>
    </div>`;
}

function tableMarkup(response: StrategySimulationResponse): string {
  const head = SUMMARY_COLUMNS.map((column) => `<th scope="col">${escapeHtml(column)}</th>`).join(
    "",
  );
  const body = summaryRows(response.summary)
    .map(
      (row) => `
      <tr>
        <th scope="row">${escapeHtml(row.label)}</th>
        ${row.values.map((value) => `<td>${pairMarkup(value)}</td>`).join("")}
      </tr>`,
    )
    .join("");
  const pairChars = pairSideChars(summaryRows(response.summary).flatMap((row) => row.values));
  return `
    <div class="results-scroll">
      <table class="results-table summary-table" style="--pair-chars: ${pairChars}">
        <caption class="visually-hidden">Estadísticas de la distribución por métrica</caption>
        <thead><tr><th scope="col">Métrica</th>${head}</tr></thead>
        <tbody>${body}</tbody>
      </table>
    </div>`;
}

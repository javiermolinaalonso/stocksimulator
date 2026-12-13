import type { StrategySimulationResponse } from "../api/client";
import { escapeHtml } from "../dom";
import { pairMarkup } from "./value-pair";
import {
  SUMMARY_COLUMNS,
  SUMMARY_TITLE,
  kpis,
  pairSideChars,
  summaryRows,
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
    <section class="summary-block" aria-labelledby="summary-table-title">
      <h3 class="results-title" id="summary-table-title">${escapeHtml(SUMMARY_TITLE)}</h3>
      ${tableMarkup(response)}
    </section>
  `;
  return element;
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

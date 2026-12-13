import type { StrategySimulationResponse } from "../api/client";
import { escapeHtml, query } from "../dom";
import { pairMarkup } from "./value-pair";
import {
  INITIAL_SORT,
  SCENARIO_COLUMNS,
  nextSort,
  scenarioRow,
  sortScenarios,
  type ScenarioColumn,
  type SortState,
} from "../strategy-simulation/scenarios";
import { pairSideChars } from "../strategy-simulation/summary";

type Scenario = StrategySimulationResponse["scenarios"][number];

export type ScenarioSelectListener = (index: number) => void;

export interface ScenarioTable {
  element: HTMLElement;
  // El índice es el del escenario en la respuesta, no la posición en pantalla.
  onSelect(listener: ScenarioSelectListener): void;
  // Marca la fila y avisa a los oyentes sin mover el foco.
  select(index: number): void;
}

const INDICATORS = { asc: "▲", desc: "▼" } as const;
const ARIA_SORT = { asc: "ascending", desc: "descending" } as const;

export function createScenarioTable(scenarios: readonly Scenario[]): ScenarioTable {
  const pairChars = pairSideChars(scenarios.map((scenario) => scenarioRow(scenario).totalReturn));
  const element = document.createElement("section");
  element.className = "scenario-table";
  element.setAttribute("aria-labelledby", "scenario-table-title");
  element.innerHTML = `
    <h3 class="results-title" id="scenario-table-title">Escenarios</h3>
    <div class="scenario-scroll" data-role="scroll">
      <table class="results-table scenario-grid" style="--pair-chars: ${pairChars}" role="grid" aria-label="Escenarios simulados">
        <thead><tr>${SCENARIO_COLUMNS.map(
          ({ id, label }) => `
          <th scope="col" data-column="${id}" aria-sort="none">
            <button type="button" class="sort-button">
              <span>${escapeHtml(label)}</span><span class="sort-indicator" aria-hidden="true"></span>
            </button>
          </th>`,
        ).join("")}</tr></thead>
        <tbody></tbody>
      </table>
    </div>
  `;

  const body = query<HTMLTableSectionElement>(element, "tbody");
  const headers = element.querySelectorAll<HTMLTableCellElement>("th[data-column]");
  const listeners: ScenarioSelectListener[] = [];
  let sort: SortState = INITIAL_SORT;
  let selected: number | null = null;

  for (const header of headers) {
    const column = header.dataset["column"] as ScenarioColumn;
    query<HTMLButtonElement>(header, "button").addEventListener("click", () => {
      sort = nextSort(sort, column);
      renderRows();
      renderHeaders();
    });
  }

  body.addEventListener("click", (event) => {
    const row = (event.target as Element).closest<HTMLTableRowElement>("tr[data-index]");
    if (row !== null) {
      select(Number(row.dataset["index"]), row);
    }
  });
  body.addEventListener("keydown", (event) => {
    const row = (event.target as Element).closest<HTMLTableRowElement>("tr[data-index]");
    if (row === null) {
      return;
    }
    if (event.key === "Enter" || event.key === " ") {
      event.preventDefault();
      select(Number(row.dataset["index"]), row);
      return;
    }
    const sibling =
      event.key === "ArrowDown"
        ? row.nextElementSibling
        : event.key === "ArrowUp"
          ? row.previousElementSibling
          : null;
    if (sibling instanceof HTMLElement) {
      event.preventDefault();
      focusRow(sibling);
    }
  });

  function select(index: number, row: HTMLElement): void {
    focusRow(row);
    choose(index);
  }

  function choose(index: number): void {
    selected = index;
    markSelected();
    for (const listener of listeners) {
      listener(index);
    }
  }

  function focusRow(row: HTMLElement): void {
    for (const other of body.rows) {
      other.tabIndex = -1;
    }
    row.tabIndex = 0;
    row.focus();
  }

  function markSelected(): void {
    for (const row of body.rows) {
      const isSelected = Number(row.dataset["index"]) === selected;
      row.setAttribute("aria-selected", String(isSelected));
      row.classList.toggle("is-selected", isSelected);
    }
  }

  function renderHeaders(): void {
    for (const header of headers) {
      const active = header.dataset["column"] === sort.column;
      header.setAttribute("aria-sort", active ? ARIA_SORT[sort.direction] : "none");
      query<HTMLElement>(header, ".sort-indicator").textContent = active
        ? INDICATORS[sort.direction]
        : "";
    }
  }

  function renderRows(): void {
    const hadFocus = body.contains(document.activeElement);
    body.innerHTML = sortScenarios(scenarios, sort)
      .map((scenario) => {
        const row = scenarioRow(scenario);
        const cells = SCENARIO_COLUMNS.map(({ id }) => {
          if (id === "totalReturn") {
            return `<td class="trend ${row.trend}">${pairMarkup(row[id])}</td>`;
          }
          return `<td>${escapeHtml(row[id])}</td>`;
        }).join("");
        return `<tr data-index="${scenario.index}" tabindex="-1" aria-selected="false">${cells}</tr>`;
      })
      .join("");
    const first = body.rows.item(0);
    const current = body.querySelector<HTMLElement>(`tr[data-index='${selected ?? ""}']`);
    (current ?? first)?.setAttribute("tabindex", "0");
    markSelected();
    if (hadFocus) {
      (current ?? first)?.focus();
    }
  }

  renderRows();
  renderHeaders();

  return {
    element,
    onSelect: (listener) => {
      listeners.push(listener);
    },
    select: choose,
  };
}

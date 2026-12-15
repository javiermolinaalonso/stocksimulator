import type { OptionExpiry } from "../api/client";
import { escapeHtml } from "../dom";
import { formatDate } from "../format";
import { chainRows, type ChainRow, type ContractCells } from "../options/chain";

interface SideColumn {
  key: keyof ContractCells;
  label: string;
}

const SIDE_COLUMNS: readonly SideColumn[] = [
  { key: "bid", label: "Bid" },
  { key: "ask", label: "Ask" },
  { key: "iv", label: "IV" },
  { key: "delta", label: "Delta" },
  { key: "volume", label: "Volumen" },
  { key: "openInterest", label: "OI" },
];

type Side = "call" | "put";

function sideCells(cells: ContractCells, side: Side): string {
  return SIDE_COLUMNS.map(
    ({ key }) => `<td class="opt-num opt-${side}">${escapeHtml(cells[key])}</td>`,
  ).join("");
}

function headerCells(): string {
  return SIDE_COLUMNS.map(
    ({ label }) => `<th scope="col" class="opt-num">${escapeHtml(label)}</th>`,
  ).join("");
}

function rowMarkup(row: ChainRow): string {
  const attributes = row.atm ? ' class="opt-row-atm" aria-current="true"' : "";
  const badge = row.atm
    ? ' <span class="opt-atm-badge">ATM</span><span class="visually-hidden"> (más cercano al spot)</span>'
    : "";
  return `<tr${attributes}>${sideCells(row.call, "call")}<th scope="row" class="opt-strike">${escapeHtml(row.label)}${badge}</th>${sideCells(row.put, "put")}</tr>`;
}

export function createChainTable(expiry: OptionExpiry, spot: number): HTMLElement {
  const span = SIDE_COLUMNS.length;
  const container = document.createElement("div");
  container.className = "opt-table-scroll";
  container.innerHTML = `
    <table class="results-table opt-table">
      <caption class="visually-hidden">Cadena de opciones · ${escapeHtml(formatDate(expiry.expiry))}</caption>
      <thead>
        <tr class="opt-head-groups">
          <th scope="colgroup" colspan="${span}">Calls</th>
          <th scope="col" rowspan="2" class="opt-strike">Strike</th>
          <th scope="colgroup" colspan="${span}">Puts</th>
        </tr>
        <tr class="opt-head-columns">${headerCells()}${headerCells()}</tr>
      </thead>
      <tbody>${chainRows(expiry, spot).map(rowMarkup).join("")}</tbody>
    </table>
  `;
  return container;
}

export function revealAtmRow(container: HTMLElement): void {
  const row = container.querySelector<HTMLElement>(".opt-row-atm");
  if (row === null) {
    return;
  }
  const head = container.querySelector<HTMLElement>("thead");
  const headHeight = head === null ? 0 : head.offsetHeight;
  const rowTop = row.offsetTop;
  const visible = container.clientHeight - headHeight;
  container.scrollTop = Math.max(0, rowTop - headHeight - (visible - row.offsetHeight) / 2);
}

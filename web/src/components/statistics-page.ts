import { ApiError, getStatistics } from "../api/client";
import type { StatisticsReport, StatisticsSection } from "../api/client";
import { loadDesign } from "../designs";
import { escapeHtml, query } from "../dom";
import { DEFAULT_VIEW, hashFor, statisticsHash } from "../router";
import type { StatisticsRoute } from "../router";
import {
  LOADING_MESSAGE,
  MISSING_MESSAGE,
  SHORT_SAMPLE_MESSAGE,
  headerFacts,
  isStockId,
  metricRows,
  notFoundOutcome,
  pathIndexOf,
  sectionTitle,
  selectionOptions,
  selectionValue,
  statisticsErrorMessage,
} from "../statistics/report";
import { createCorrelogramChart, createHistogramChart } from "./statistics-charts";

const TITLE_PREFIX = "Estadísticas";
const BACK_LABEL = "Volver a la aplicación";

export function mountStatisticsPage(root: HTMLElement, route: StatisticsRoute): void {
  root.innerHTML = `
    <div class="app-shell statistics-page">
      <header class="topbar">
        <div class="brand">
          <span class="brand-mark" aria-hidden="true">◆</span>
          <span class="brand-name">Stock Simulator</span>
          <span class="brand-tag">Estadísticas</span>
        </div>
        <a class="secondary-button stat-back" href="${hashFor(DEFAULT_VIEW)}">${BACK_LABEL}</a>
      </header>
      <main class="stat-main" data-role="content" aria-live="polite"></main>
    </div>
  `;
  const content = query<HTMLElement>(root, "[data-role='content']");
  const applyDesign = () => {
    document.documentElement.dataset.design = loadDesign();
  };
  applyDesign();
  window.addEventListener("storage", applyDesign);

  const { id } = route;
  let runCounter = 0;

  function showMessage(text: string, kind: "loading" | "error" | "missing"): void {
    const wrapper = document.createElement("div");
    wrapper.className = `panel stat-state stat-state-${kind}`;
    wrapper.setAttribute("role", kind === "error" ? "alert" : "status");
    const message = document.createElement("p");
    message.textContent = text;
    wrapper.append(message);
    if (kind === "missing") {
      const link = document.createElement("a");
      link.href = hashFor(DEFAULT_VIEW);
      link.textContent = BACK_LABEL;
      wrapper.append(link);
    }
    if (kind === "error") {
      const retry = document.createElement("button");
      retry.type = "button";
      retry.className = "retry-button";
      retry.textContent = "Reintentar";
      retry.addEventListener("click", () => void load(route.pathIndex));
      wrapper.append(retry);
    }
    content.replaceChildren(wrapper);
  }

  async function load(pathIndex: number | null): Promise<void> {
    runCounter += 1;
    const run = runCounter;
    if (!isStockId(id)) {
      showMessage(MISSING_MESSAGE, "missing");
      return;
    }
    showMessage(LOADING_MESSAGE, "loading");
    try {
      const report = await getStatistics(id, pathIndex);
      if (run === runCounter) {
        route.pathIndex = report.pathIndex;
        render(report);
      }
    } catch (error) {
      if (run !== runCounter) {
        return;
      }
      if (error instanceof ApiError && error.status === 404) {
        if (notFoundOutcome(pathIndex) === "retry-first-path") {
          history.replaceState(null, "", statisticsHash(id, 0));
          route.pathIndex = 0;
          void load(0);
        } else {
          showMessage(MISSING_MESSAGE, "missing");
        }
        return;
      }
      showMessage(statisticsErrorMessage(error), "error");
    }
  }

  function render(report: StatisticsReport): void {
    document.title = `${TITLE_PREFIX} · ${report.ticker}`;
    const page = document.createDocumentFragment();
    page.append(renderHeader(report));
    if (report.shortSample) {
      const note = document.createElement("p");
      note.className = "stat-note";
      note.setAttribute("role", "note");
      note.textContent = SHORT_SAMPLE_MESSAGE;
      page.append(note);
    }
    const sections = document.createElement("div");
    sections.className = "stat-sections";
    for (const section of report.sections) {
      sections.append(renderSection(section));
    }
    page.append(sections);
    content.replaceChildren(page);
  }

  function renderHeader(report: StatisticsReport): HTMLElement {
    const header = document.createElement("section");
    header.className = "panel stat-header";
    const facts = headerFacts(report)
      .map(
        (fact) =>
          `<div class="stat"><dt>${escapeHtml(fact.label)}</dt><dd>${escapeHtml(fact.value)}</dd></div>`,
      )
      .join("");
    header.innerHTML = `<h1>${escapeHtml(TITLE_PREFIX)} · ${escapeHtml(report.ticker)}</h1><dl class="stat-facts">${facts}</dl>`;
    const options = selectionOptions(report.pathCount);
    if (options.length > 0) {
      header.append(renderSelector(options, selectionValue(report.pathIndex)));
    }
    return header;
  }

  function renderSelector(
    options: ReturnType<typeof selectionOptions>,
    current: string,
  ): HTMLElement {
    const wrapper = document.createElement("label");
    wrapper.className = "path-switch stat-selector";
    wrapper.append("Ver informe de");
    const select = document.createElement("select");
    for (const option of options) {
      const element = new Option(option.label, option.value, false, option.value === current);
      select.append(element);
    }
    select.addEventListener("change", () => {
      const next = pathIndexOf(select.value);
      route.pathIndex = next;
      history.replaceState(null, "", statisticsHash(id, next));
      void load(next);
    });
    wrapper.append(select);
    return wrapper;
  }

  void load(route.pathIndex);
}

function renderSection(section: StatisticsSection): HTMLElement {
  const element = document.createElement("section");
  element.className = "panel stat-section";
  const heading = document.createElement("h2");
  heading.textContent = sectionTitle(section.id);
  element.append(heading);

  const rows = metricRows(section);
  if (rows.length > 0) {
    const withReference = rows.some((row) => row.reference !== null);
    const body = rows
      .map(
        (row) =>
          `<tr><th scope="row">${escapeHtml(row.label)}</th><td>${escapeHtml(row.value)}</td>${
            withReference ? `<td>${escapeHtml(row.reference ?? "—")}</td>` : ""
          }</tr>`,
      )
      .join("");
    const table = document.createElement("table");
    table.className = "stat-table";
    table.innerHTML = `<thead><tr><th scope="col">Métrica</th><th scope="col">Valor</th>${
      withReference ? '<th scope="col">Normal</th>' : ""
    }</tr></thead><tbody>${body}</tbody>`;
    element.append(table);
  }

  const charts = document.createElement("div");
  charts.className = "stat-charts";
  for (const histogram of section.histograms) {
    const chart = createHistogramChart(histogram.id, histogram.bins);
    if (chart !== null) {
      charts.append(chart);
    }
  }
  for (const correlogram of section.correlograms) {
    charts.append(createCorrelogramChart(correlogram));
  }
  if (charts.childElementCount > 0) {
    element.append(charts);
  }
  return element;
}

import { getOptionChain, getSimulation } from "../api/client";
import type { OptionChain, OptionExpiry } from "../api/client";
import { loadDesign } from "../designs";
import { escapeHtml, query } from "../dom";
import {
  LOADING_MESSAGE,
  NO_EXPIRIES_MESSAGE,
  NO_SESSIONS_MESSAGE,
  NO_STRIKES_MESSAGE,
  chainFacts,
  chainSessions,
  expiryOptions,
  insufficientHistoryMessage,
  optionsFailure,
  resolveExpiry,
  resolveSession,
  sessionOptions,
} from "../options/chain";
import type { SelectOption } from "../options/chain";
import { DEFAULT_VIEW, hashFor, optionsHash } from "../router";
import type { OptionsRoute } from "../router";
import { candlesAt } from "../series";
import { MISSING_MESSAGE, isStockId } from "../statistics/report";
import { createEventsPanel } from "./events-panel";
import type { EventsPanel } from "./events-panel";
import { createChainTable, revealAtmRow } from "./option-chain-table";
import { createSmileChart, createTermStructureChart } from "./options-charts";

const TITLE_PREFIX = "Opciones";
const BACK_LABEL = "Volver a la aplicación";
const PATH_INDEX = 0;

type StateKind = "loading" | "error" | "empty";

function stateElement(text: string, kind: StateKind, onRetry: (() => void) | null): HTMLElement {
  const wrapper = document.createElement("div");
  wrapper.className = `panel stat-state stat-state-${kind}`;
  wrapper.setAttribute("role", kind === "error" ? "alert" : "status");
  if (kind === "loading") {
    wrapper.setAttribute("aria-busy", "true");
    const indicator = document.createElement("span");
    indicator.className = "opt-spinner";
    indicator.setAttribute("aria-hidden", "true");
    wrapper.append(indicator);
  }
  const message = document.createElement("p");
  message.textContent = text;
  wrapper.append(message);
  if (kind === "empty") {
    const link = document.createElement("a");
    link.href = hashFor(DEFAULT_VIEW);
    link.textContent = BACK_LABEL;
    wrapper.append(link);
  }
  if (kind === "error" && onRetry !== null) {
    const retry = document.createElement("button");
    retry.type = "button";
    retry.className = "retry-button";
    retry.textContent = "Reintentar";
    retry.addEventListener("click", onRetry);
    wrapper.append(retry);
  }
  return wrapper;
}

function fillSelect(select: HTMLSelectElement, options: SelectOption[], current: string): void {
  select.replaceChildren(
    ...options.map((o) => new Option(o.label, o.value, false, o.value === current)),
  );
}

function labelledSelect(text: string): { label: HTMLLabelElement; select: HTMLSelectElement } {
  const label = document.createElement("label");
  label.className = "path-switch stat-selector";
  label.append(text);
  const select = document.createElement("select");
  select.disabled = true;
  label.append(select);
  return { label, select };
}

export function mountOptionsPage(root: HTMLElement, route: OptionsRoute): void {
  root.innerHTML = `
    <div class="app-shell statistics-page options-page">
      <header class="topbar">
        <div class="brand">
          <span class="brand-mark" aria-hidden="true">◆</span>
          <span class="brand-name">Stock Simulator</span>
          <span class="brand-tag">${TITLE_PREFIX}</span>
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
  let preferredExpiry = route.expiry;
  let ticker = "";
  let dates: string[] = [];
  let session: string | null = null;
  let chain: OptionChain | null = null;
  let expirySelect: HTMLSelectElement;
  let data: HTMLElement;
  let eventsPanel: EventsPanel;

  function showState(text: string, kind: StateKind, onRetry: (() => void) | null = null): void {
    content.replaceChildren(stateElement(text, kind, onRetry));
  }

  async function start(): Promise<void> {
    runCounter += 1;
    const run = runCounter;
    if (!isStockId(id)) {
      showState(MISSING_MESSAGE, "empty");
      return;
    }
    showState(LOADING_MESSAGE, "loading");
    try {
      const detail = await getSimulation(id);
      if (run !== runCounter) {
        return;
      }
      dates = candlesAt(detail.paths, PATH_INDEX).map((candle) => candle.date);
      ticker = detail.ticker;
    } catch (error) {
      if (run !== runCounter) {
        return;
      }
      const failure = optionsFailure(error);
      showState(failure.message, failure.kind, () => void start());
      return;
    }
    if (dates.length === 0) {
      showState(NO_SESSIONS_MESSAGE, "empty");
      return;
    }
    const eligible = chainSessions(dates);
    session = resolveSession(eligible, route.session);
    if (session === null) {
      showState(insufficientHistoryMessage(dates.length), "empty");
      return;
    }
    document.title = `${TITLE_PREFIX} · ${ticker}`;
    renderShell(session);
    void loadChain();
  }

  function renderShell(initialSession: string): void {
    const header = document.createElement("section");
    header.className = "panel stat-header";
    header.innerHTML = `<h1>${escapeHtml(TITLE_PREFIX)} · ${escapeHtml(ticker)}</h1>`;
    const controls = document.createElement("div");
    controls.className = "opt-controls";
    const sessionControl = labelledSelect("Sesión");
    const expiryControl = labelledSelect("Vencimiento");
    const sessionSelect = sessionControl.select;
    expirySelect = expiryControl.select;
    sessionSelect.disabled = false;
    fillSelect(sessionSelect, sessionOptions(chainSessions(dates)), initialSession);
    sessionSelect.addEventListener("change", () => {
      session = sessionSelect.value;
      eventsPanel.setSession(session);
      void loadChain();
    });
    expirySelect.addEventListener("change", () => {
      if (chain === null) {
        return;
      }
      const expiry = resolveExpiry(chain, expirySelect.value);
      if (expiry !== null) {
        preferredExpiry = expiry.expiry;
        renderData(chain, expiry);
        syncUrl(expiry);
      }
    });
    controls.append(sessionControl.label, expiryControl.label);
    header.append(controls);
    data = document.createElement("div");
    data.className = "opt-data";
    eventsPanel = createEventsPanel({
      id,
      session: initialSession,
      onChange: () => void loadChain(),
    });
    content.replaceChildren(header, eventsPanel.element, data);
  }

  function syncUrl(expiry: OptionExpiry): void {
    history.replaceState(null, "", optionsHash(id, session, expiry.expiry));
  }

  async function loadChain(): Promise<void> {
    runCounter += 1;
    const run = runCounter;
    const requested = session;
    if (requested === null) {
      return;
    }
    chain = null;
    expirySelect.disabled = true;
    data.replaceChildren(stateElement(LOADING_MESSAGE, "loading", null));
    let loaded: OptionChain;
    try {
      loaded = await getOptionChain(id, PATH_INDEX, requested);
    } catch (error) {
      if (run !== runCounter) {
        return;
      }
      const failure = optionsFailure(error);
      data.replaceChildren(stateElement(failure.message, failure.kind, () => void loadChain()));
      return;
    }
    if (run !== runCounter) {
      return;
    }
    chain = loaded;
    const expiry = resolveExpiry(loaded, preferredExpiry);
    if (expiry === null) {
      expirySelect.replaceChildren();
      history.replaceState(null, "", optionsHash(id, requested, null));
      data.replaceChildren(stateElement(NO_EXPIRIES_MESSAGE, "empty", null));
      return;
    }
    preferredExpiry = expiry.expiry;
    fillSelect(expirySelect, expiryOptions(loaded), expiry.expiry);
    expirySelect.disabled = false;
    syncUrl(expiry);
    renderData(loaded, expiry);
  }

  function renderData(loaded: OptionChain, expiry: OptionExpiry): void {
    const facts = chainFacts(loaded)
      .map(
        (fact) =>
          `<div class="stat"><dt>${escapeHtml(fact.label)}</dt><dd>${escapeHtml(fact.value)}</dd></div>`,
      )
      .join("");
    const factList = document.createElement("dl");
    factList.className = "panel stat-facts opt-facts";
    factList.innerHTML = facts;

    const children: HTMLElement[] = [factList];
    const charts = document.createElement("div");
    charts.className = "stat-sections";
    let table: HTMLElement | null = null;
    if (expiry.strikes.length === 0) {
      children.push(stateElement(NO_STRIKES_MESSAGE, "empty", null));
    } else {
      table = createChainTable(expiry, loaded.spot);
      children.push(table);
      const smile = createSmileChart(expiry, loaded.spot);
      if (smile !== null) {
        charts.append(smile);
      }
    }
    const term = createTermStructureChart(loaded, expiry.expiry);
    if (term !== null) {
      charts.append(term);
    }
    if (charts.childElementCount > 0) {
      children.push(charts);
    }
    data.replaceChildren(...children);
    if (table !== null) {
      revealAtmRow(table);
    }
  }

  void start();
}

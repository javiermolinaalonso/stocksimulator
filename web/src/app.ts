import {
  createSimulation,
  getSimulation,
  listSimulations,
  type SimulationRequest,
  type SimulationResponse,
  type SimulationSummary,
} from "./api/client";
import { createChartPanel } from "./components/chart-panel";
import { createCreateForm } from "./components/create-form";
import { createStatsPanel } from "./components/stats";
import { createWatchlist } from "./components/watchlist";
import { DESIGNS, loadDesign, saveDesign, type DesignId } from "./designs";
import { query } from "./dom";
import { formatDate, formatPercent, formatPrice, trendClass } from "./format";
import { candlesAt, seriesStats } from "./series";

export function mountApp(root: HTMLElement): void {
  root.innerHTML = `
    <div class="app-shell">
      <header class="topbar">
        <div class="brand">
          <span class="brand-mark" aria-hidden="true">◆</span>
          <span class="brand-name">Stock Simulator</span>
          <span class="brand-tag">Monte Carlo</span>
        </div>
        <nav class="design-switcher" data-role="designs" aria-label="Elegir diseño"></nav>
      </header>

      <section class="hero" aria-live="polite">
        <div class="hero-copy">
          <p class="hero-eyebrow">Acción simulada</p>
          <h1 data-role="hero-ticker">—</h1>
          <p class="hero-range" data-role="hero-range">Sin datos todavía</p>
        </div>
        <div class="hero-quote">
          <span class="hero-close" data-role="hero-close">—</span>
          <span class="hero-change trend flat" data-role="hero-change">—</span>
        </div>
        <dl class="hero-meta">
          <div><dt>Semilla</dt><dd data-role="hero-seed">—</dd></div>
          <div><dt>Deriva</dt><dd data-role="hero-drift">—</dd></div>
          <div><dt>Volatilidad</dt><dd data-role="hero-vol">—</dd></div>
        </dl>
      </section>

      <main class="workspace">
        <aside class="panel watchlist-panel">
          <header class="panel-head">
            <h2>Acciones generadas</h2>
            <span class="pill" data-role="stock-count">0</span>
          </header>
          <div data-role="watchlist"></div>
        </aside>
        <aside class="panel side-panel">
          <div data-role="form"></div>
          <div data-role="stats"></div>
        </aside>
      </main>

      <div class="toast" data-role="toast" role="alert" hidden></div>
    </div>
  `;

  const workspace = query<HTMLElement>(root, ".workspace");
  const sidePanel = query<HTMLElement>(root, ".side-panel");
  const designSwitcher = query<HTMLElement>(root, "[data-role='designs']");
  const watchlistSlot = query<HTMLElement>(root, "[data-role='watchlist']");
  const formSlot = query<HTMLElement>(root, "[data-role='form']");
  const statsSlot = query<HTMLElement>(root, "[data-role='stats']");
  const count = query<HTMLElement>(root, "[data-role='stock-count']");
  const toast = query<HTMLElement>(root, "[data-role='toast']");
  const heroTicker = query<HTMLElement>(root, "[data-role='hero-ticker']");
  const heroRange = query<HTMLElement>(root, "[data-role='hero-range']");
  const heroClose = query<HTMLElement>(root, "[data-role='hero-close']");
  const heroChange = query<HTMLElement>(root, "[data-role='hero-change']");
  const heroSeed = query<HTMLElement>(root, "[data-role='hero-seed']");
  const heroDrift = query<HTMLElement>(root, "[data-role='hero-drift']");
  const heroVol = query<HTMLElement>(root, "[data-role='hero-vol']");

  let stocks: SimulationSummary[] = [];
  let selectedId: string | null = null;
  let currentDetail: SimulationResponse | null = null;
  let activePath = 0;
  let toastTimer: number | undefined;

  const chartPanel = createChartPanel((index) => {
    activePath = index;
    renderActive();
  });
  const stats = createStatsPanel();
  const watchlist = createWatchlist((id) => {
    void selectStock(id);
  });
  const form = createCreateForm((request) => {
    void submit(request);
  });

  workspace.insertBefore(chartPanel.element, sidePanel);
  watchlistSlot.append(watchlist.element);
  formSlot.append(form.element);
  statsSlot.append(stats.element);

  for (const design of DESIGNS) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = "design-button";
    button.dataset.design = design.id;
    button.title = design.description;
    button.textContent = design.name;
    button.addEventListener("click", () => applyDesign(design.id));
    designSwitcher.append(button);
  }

  function applyDesign(id: DesignId): void {
    document.documentElement.dataset.design = id;
    saveDesign(id);
    for (const button of designSwitcher.querySelectorAll<HTMLButtonElement>("[data-design]")) {
      const active = button.dataset.design === id;
      button.classList.toggle("active", active);
      button.setAttribute("aria-pressed", String(active));
    }
    chartPanel.redraw();
  }

  async function refreshList(): Promise<void> {
    stocks = await listSimulations();
    count.textContent = `${stocks.length} ${stocks.length === 1 ? "acción" : "acciones"}`;
    watchlist.render(stocks, selectedId);
  }

  async function selectStock(id: string): Promise<void> {
    selectedId = id;
    watchlist.render(stocks, selectedId);
    try {
      renderDetail(await getSimulation(id));
    } catch (error) {
      showToast(messageOf(error));
    }
  }

  async function submit(request: SimulationRequest): Promise<void> {
    form.setBusy(true);
    form.showError(null);
    try {
      const created = await createSimulation(request);
      selectedId = created.id;
      renderDetail(created);
      await refreshList();
      if (created.ticker !== request.ticker) {
        showToast(`El ticker ${request.ticker} ya existía: se guardó como ${created.ticker}.`);
      }
    } catch (error) {
      form.showError(messageOf(error));
    } finally {
      form.setBusy(false);
    }
  }

  function renderDetail(detail: SimulationResponse): void {
    currentDetail = detail;
    activePath = 0;
    renderActive();
  }

  function renderActive(): void {
    renderHero(currentDetail, activePath);
    chartPanel.render(currentDetail, activePath);
    stats.render(currentDetail, activePath);
  }

  function renderHero(detail: SimulationResponse | null, pathIndex: number): void {
    if (detail === null) {
      heroTicker.textContent = "—";
      heroRange.textContent = "Sin datos todavía";
      heroClose.textContent = "—";
      heroChange.textContent = "—";
      heroChange.className = "hero-change trend flat";
      heroSeed.textContent = "—";
      heroDrift.textContent = "—";
      heroVol.textContent = "—";
      return;
    }

    const candles = candlesAt(detail.paths, pathIndex);
    const first = candles.at(0);
    const last = candles.at(-1);
    const summary = seriesStats(candles);
    const change = summary?.changePercent ?? 0;

    heroTicker.textContent = detail.ticker;
    heroRange.textContent =
      first !== undefined && last !== undefined
        ? `${formatDate(first.date)} → ${formatDate(last.date)} · ${candles.length} sesiones`
        : "Sin velas";
    heroClose.textContent = summary === null ? "—" : formatPrice(summary.lastClose);
    heroChange.textContent = summary === null ? "—" : formatPercent(change);
    heroChange.className = `hero-change trend ${trendClass(change)}`;
    heroSeed.textContent = String(detail.seed);
    heroDrift.textContent = formatPercent(detail.annualDrift * 100);
    heroVol.textContent = formatPercent(detail.annualVolatility * 100);
  }

  function showToast(message: string): void {
    toast.textContent = message;
    toast.hidden = false;
    toast.classList.add("visible");
    if (toastTimer !== undefined) {
      window.clearTimeout(toastTimer);
    }
    toastTimer = window.setTimeout(() => {
      toast.classList.remove("visible");
      toast.hidden = true;
    }, 4200);
  }

  async function init(): Promise<void> {
    applyDesign(loadDesign());
    try {
      await refreshList();
      const first = stocks.at(0);
      if (first !== undefined) {
        await selectStock(first.id);
      }
    } catch (error) {
      showToast(`No se pudo cargar la lista: ${messageOf(error)}`);
    }
  }

  void init();
}

function messageOf(error: unknown): string {
  return error instanceof Error ? error.message : "Error inesperado";
}

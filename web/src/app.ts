import {
  ApiError,
  createSimulation,
  getSimulation,
  importTicker,
  listScheduledEvents,
  listSimulations,
  listStrategies,
  runBacktest,
  type BacktestRequest,
  type ScheduledEvent,
  type SimulationRequest,
  type SimulationResponse,
  type SimulationSummary,
  type StrategyDescriptor,
  type TickerImportRequest,
} from "./api/client";
import { type Fact, chartTitle, isReal, marketFacts, referenceVolatility } from "./asset/source";
import { buildOverlay, type ChartOverlay } from "./backtest/chart-overlay";
import { backtestErrorMessage, strategyNameFor } from "./backtest/presentation";
import {
  type BacktestRun,
  type BacktestSession,
  changeAsset,
  changeScenario,
  emptySession,
  resultFailed,
  resultShown,
} from "./backtest/session";
import { eventMarkers } from "./events/calendar";
import { createBacktestResults } from "./components/backtest-results";
import { createChartPanel } from "./components/chart-panel";
import { createCreateForm } from "./components/create-form";
import { createImportForm } from "./components/import-form";
import { importFieldError } from "./imports/params";
import { createStrategyDialog } from "./components/strategy-dialog";
import { createWatchlist } from "./components/watchlist";
import { createStrategySimulationView } from "./components/strategy-simulation-view";
import { DESIGNS, loadDesign, saveDesign, type DesignId } from "./designs";
import { query } from "./dom";
import { formatDate, formatPercent, formatPrice, formatVolatility, trendClass } from "./format";
import {
  forecastingHash,
  hashFor,
  optionsHash,
  statisticsHash,
  viewFromHash,
  type ViewId,
} from "./router";
import { candlesAt, seriesStats } from "./series";

const NO_OVERLAY: ChartOverlay = { lines: [], markers: [] };

export function mountApp(root: HTMLElement): void {
  root.innerHTML = `
    <div class="app-shell">
      <header class="topbar">
        <div class="brand">
          <span class="brand-mark" aria-hidden="true">◆</span>
          <span class="brand-name">Stock Simulator</span>
          <span class="brand-tag">Monte Carlo</span>
        </div>
        <nav class="view-tabs" data-role="views" aria-label="Vistas">
          <a class="view-tab" data-view="acciones" href="${hashFor("acciones")}">Acciones</a>
          <a class="view-tab" data-view="estrategias" href="${hashFor("estrategias")}">Estrategias</a>
          <a class="view-tab" data-view="reales" href="${hashFor("reales")}">Reales</a>
          <a class="view-tab" href="${forecastingHash(null, 0, null)}">Forecasting</a>
        </nav>
        <nav class="design-switcher" data-role="designs" aria-label="Elegir diseño"></nav>
      </header>

      <section class="hero" aria-live="polite">
        <div class="hero-copy">
          <p class="hero-eyebrow" data-role="hero-eyebrow">Acción simulada</p>
          <h1 data-role="hero-ticker">—</h1>
          <p class="hero-range" data-role="hero-range">Sin datos todavía</p>
        </div>
        <div class="hero-quote">
          <span class="hero-close" data-role="hero-close">—</span>
          <span class="hero-change trend flat" data-role="hero-change">—</span>
        </div>
        <dl class="hero-meta">
          <div><dt data-role="hero-seed-label">Semilla</dt><dd data-role="hero-seed">—</dd></div>
          <div><dt data-role="hero-drift-label">Modelo</dt><dd data-role="hero-drift">—</dd></div>
          <div><dt data-role="hero-vol-label">Vol. del modelo</dt><dd data-role="hero-vol">—</dd></div>
        </dl>
      </section>

      <main class="workspace">
        <aside class="panel watchlist-panel">
          <header class="panel-head">
            <h2>Watchlist</h2>
            <span class="pill" data-role="stock-count">0</span>
          </header>
          <div data-role="watchlist"></div>
        </aside>
        <aside class="panel side-panel">
          <div data-role="form"></div>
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
  const count = query<HTMLElement>(root, "[data-role='stock-count']");
  const toast = query<HTMLElement>(root, "[data-role='toast']");
  const heroTicker = query<HTMLElement>(root, "[data-role='hero-ticker']");
  const heroRange = query<HTMLElement>(root, "[data-role='hero-range']");
  const heroClose = query<HTMLElement>(root, "[data-role='hero-close']");
  const heroChange = query<HTMLElement>(root, "[data-role='hero-change']");
  const heroEyebrow = query<HTMLElement>(root, "[data-role='hero-eyebrow']");
  const heroSeedLabel = query<HTMLElement>(root, "[data-role='hero-seed-label']");
  const heroDriftLabel = query<HTMLElement>(root, "[data-role='hero-drift-label']");
  const heroVolLabel = query<HTMLElement>(root, "[data-role='hero-vol-label']");
  const heroSeed = query<HTMLElement>(root, "[data-role='hero-seed']");
  const heroDrift = query<HTMLElement>(root, "[data-role='hero-drift']");
  const heroVol = query<HTMLElement>(root, "[data-role='hero-vol']");

  let stocks: SimulationSummary[] = [];
  let selectedId: string | null = null;
  let catalog: StrategyDescriptor[] = [];
  let currentDetail: SimulationResponse | null = null;
  let calendarEvents: readonly ScheduledEvent[] = [];
  let activePath = 0;
  let toastTimer: number | undefined;
  let session: BacktestSession = emptySession();
  let runCounter = 0;

  const results = createBacktestResults();
  const chartPanel = createChartPanel((index) => {
    activePath = index;
    followScenario(index);
    renderActive();
  });
  chartPanel.element.append(results.element);
  const watchlist = createWatchlist((id) => {
    void selectStock(id);
  });
  const form = createCreateForm((request) => {
    void submit(request);
  });
  const importForm = createImportForm((request) => {
    void submitImport(request);
  });

  const strategyDialog = createStrategyDialog({
    onRun: (request) => {
      void applyStrategy(request);
    },
    onRetry: () => {
      void loadCatalog();
    },
  });
  const strategyButton = document.createElement("button");
  strategyButton.type = "button";
  strategyButton.className = "strategy-button";
  strategyButton.textContent = "Aplicar estrategia";
  strategyButton.disabled = true;
  strategyButton.setAttribute("aria-haspopup", "dialog");
  strategyButton.addEventListener("click", () => {
    const ticker = currentDetail?.ticker ?? "";
    strategyDialog.open(`${ticker} · escenario ${activePath + 1}`);
  });
  const statisticsButton = document.createElement("button");
  statisticsButton.type = "button";
  statisticsButton.className = "strategy-button";
  statisticsButton.textContent = "Ver estadísticas";
  statisticsButton.disabled = true;
  statisticsButton.addEventListener("click", () => {
    if (currentDetail === null) {
      return;
    }
    window.open(statisticsHash(currentDetail.id, 0), "_blank", "noopener");
  });
  const optionsButton = document.createElement("button");
  optionsButton.type = "button";
  optionsButton.className = "strategy-button";
  optionsButton.textContent = "Ver opciones";
  optionsButton.disabled = true;
  optionsButton.addEventListener("click", () => {
    if (currentDetail === null) {
      return;
    }
    window.open(optionsHash(currentDetail.id, null, null), "_blank", "noopener");
  });
  const forecastingButton = document.createElement("button");
  forecastingButton.type = "button";
  forecastingButton.className = "strategy-button";
  forecastingButton.textContent = "Ver forecasting";
  forecastingButton.disabled = true;
  forecastingButton.addEventListener("click", () => {
    if (currentDetail === null) {
      return;
    }
    window.open(forecastingHash(currentDetail.id, activePath, null), "_blank", "noopener");
  });
  query<HTMLElement>(chartPanel.element, ".chart-controls").prepend(
    strategyButton,
    statisticsButton,
    optionsButton,
    forecastingButton,
  );
  document.body.append(strategyDialog.element);

  const hero = query<HTMLElement>(root, ".hero");
  const strategyView = createStrategySimulationView();
  strategyView.element.hidden = true;
  workspace.after(strategyView.element);

  function applyView(view: ViewId): void {
    const showsWorkspace = view === "acciones" || view === "reales";
    hero.hidden = !showsWorkspace;
    workspace.hidden = !showsWorkspace;
    form.element.hidden = view !== "acciones";
    importForm.element.hidden = view !== "reales";
    strategyView.element.hidden = view !== "estrategias";
    for (const tab of root.querySelectorAll<HTMLElement>("[data-view]")) {
      if (tab.dataset.view === view) {
        tab.setAttribute("aria-current", "page");
      } else {
        tab.removeAttribute("aria-current");
      }
    }
    chartPanel.setEmptyMessage(
      view === "reales"
        ? "Importa un ticker para ver su gráfico de velas."
        : "Genera una acción para ver su gráfico de velas.",
    );
    if (showsWorkspace) {
      chartPanel.redraw();
    }
  }
  window.addEventListener("hashchange", () => applyView(viewFromHash(window.location.hash)));
  applyView(viewFromHash(window.location.hash));

  workspace.insertBefore(chartPanel.element, sidePanel);
  watchlistSlot.append(watchlist.element);
  formSlot.append(form.element, importForm.element);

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
    strategyView.redraw();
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
      // Un campo deshabilitado no admite foco: hay que rehabilitar antes de enfocar el error del servidor.
      form.setBusy(false);
      if (!form.showModelErrors(error)) {
        form.showError(messageOf(error));
      }
    } finally {
      form.setBusy(false);
    }
  }

  async function submitImport(request: TickerImportRequest): Promise<void> {
    importForm.setBusy(true, request.ticker);
    importForm.clearErrors();
    try {
      const created = await importTicker(request);
      selectedId = created.id;
      renderDetail(created);
      await refreshList();
      if (created.ticker !== request.ticker) {
        showToast(`El ticker ${request.ticker} ya existía: se guardó como ${created.ticker}.`);
      }
    } catch (error) {
      const fieldError =
        error instanceof ApiError
          ? importFieldError({
              status: error.status,
              message: error.message,
              ...(error.parameter === undefined ? {} : { parameter: error.parameter }),
            })
          : null;
      if (fieldError === null) {
        importForm.showError(messageOf(error));
      } else {
        importForm.showFieldError(fieldError.field, fieldError.message);
      }
    } finally {
      importForm.setBusy(false);
    }
  }

  async function loadCatalog(): Promise<void> {
    strategyDialog.setCatalog({ kind: "loading" });
    try {
      catalog = await listStrategies();
      strategyDialog.setCatalog({ kind: "ready", strategies: catalog });
    } catch (error) {
      strategyDialog.setCatalog({ kind: "error", message: messageOf(error) });
    }
  }

  async function applyStrategy(request: BacktestRequest): Promise<void> {
    if (currentDetail === null) {
      strategyDialog.finish(new ApiError("Selecciona una acción primero.", 0));
      return;
    }
    const failure = await executeRun({
      simulationId: currentDetail.id,
      pathIndex: activePath,
      request,
    });
    strategyDialog.finish(
      failure === null
        ? null
        : failure instanceof ApiError
          ? failure
          : new ApiError(failure.message, 0),
    );
  }

  async function executeRun(run: BacktestRun): Promise<Error | null> {
    const token = ++runCounter;
    results.render({ kind: "loading" });
    chartPanel.setOverlay(NO_OVERLAY);
    try {
      const response = await runBacktest(run.simulationId, run.pathIndex, run.request);
      if (token === runCounter) {
        session = resultShown(run);
        results.render({
          kind: "ready",
          response,
          strategyName: strategyNameFor(catalog, run.request.strategyId),
        });
        const paths = currentDetail?.paths ?? [];
        chartPanel.setOverlay(buildOverlay(candlesAt(paths, run.pathIndex), response));
      }
      return null;
    } catch (error) {
      const failure = error instanceof Error ? error : new Error(messageOf(error));
      if (token === runCounter) {
        session = resultFailed(session);
        results.render({ kind: "error", message: backtestErrorMessage(failure) });
        chartPanel.setOverlay(NO_OVERLAY);
      }
      return failure;
    }
  }

  function followScenario(pathIndex: number): void {
    const change = changeScenario(session, pathIndex);
    session = change.session;
    if (change.rerun !== null) {
      void executeRun(change.rerun);
    }
  }

  function renderDetail(detail: SimulationResponse): void {
    const sameAsset = currentDetail?.id === detail.id;
    if (!sameAsset) {
      runCounter++;
      session = changeAsset(session);
      results.render({ kind: "idle" });
      chartPanel.setOverlay(NO_OVERLAY);
    }
    currentDetail = detail;
    activePath = 0;
    calendarEvents = [];
    if (sameAsset) {
      followScenario(0);
    }
    renderActive();
    void loadCalendar(detail.id);
  }

  async function loadCalendar(id: string): Promise<void> {
    try {
      const calendar = await listScheduledEvents(id);
      if (currentDetail?.id === id) {
        calendarEvents = calendar.events;
        renderEventMarks();
      }
    } catch {
      // Sin calendario el gráfico se ve igual que antes: es el contenido principal.
    }
  }

  function renderEventMarks(): void {
    const paths = currentDetail?.paths ?? [];
    chartPanel.setEvents(eventMarkers(candlesAt(paths, activePath), calendarEvents));
  }

  function renderActive(): void {
    strategyButton.disabled = currentDetail === null;
    statisticsButton.disabled = currentDetail === null;
    optionsButton.disabled = currentDetail === null;
    forecastingButton.disabled = currentDetail === null;
    renderHero(currentDetail, activePath);
    chartPanel.render(currentDetail, activePath);
    renderEventMarks();
  }

  function renderHero(detail: SimulationResponse | null, pathIndex: number): void {
    if (detail === null) {
      heroTicker.textContent = "—";
      heroRange.textContent = "Sin datos todavía";
      heroClose.textContent = "—";
      heroChange.textContent = "—";
      heroChange.className = "hero-change trend flat";
      heroEyebrow.textContent = "Acción simulada";
      heroSeedLabel.textContent = "Semilla";
      heroDriftLabel.textContent = "Modelo";
      heroVolLabel.textContent = "Vol. del modelo";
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

    heroTicker.textContent = chartTitle(detail);
    heroRange.textContent =
      first !== undefined && last !== undefined
        ? `${formatDate(first.date)} → ${formatDate(last.date)} · ${candles.length} sesiones`
        : "Sin velas";
    heroClose.textContent = summary === null ? "—" : formatPrice(summary.lastClose);
    heroChange.textContent = summary === null ? "—" : formatPercent(change);
    heroChange.className = `hero-change trend ${trendClass(change)}`;
    if (isReal(detail)) {
      const facts = marketFacts(detail);
      heroEyebrow.textContent = "Ticker real · Twelve Data";
      setHeroMeta(facts, ["Moneda", "Rent. anual", "Vol. realizada"]);
    } else {
      heroEyebrow.textContent = "Acción simulada";
      heroSeedLabel.textContent = "Semilla";
      heroDriftLabel.textContent = "Modelo";
      heroVolLabel.textContent = "Vol. del modelo";
      heroSeed.textContent = String(detail.seed);
      heroDrift.textContent = detail.model?.name ?? "—";
      heroVol.textContent = formatVolatility(referenceVolatility(detail));
    }
  }

  function setHeroMeta(facts: Fact[], labels: [string, string, string]): void {
    const slots: [HTMLElement, HTMLElement][] = [
      [heroSeedLabel, heroSeed],
      [heroDriftLabel, heroDrift],
      [heroVolLabel, heroVol],
    ];
    for (const [index, [labelNode, valueNode]] of slots.entries()) {
      const label = labels[index] ?? "";
      labelNode.textContent = label;
      valueNode.textContent = facts.find((fact) => fact.label === label)?.value ?? "—";
    }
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
    void loadCatalog();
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

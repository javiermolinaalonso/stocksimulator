import { query } from "../dom";

export interface StrategySimulationView {
  element: HTMLElement;
  configSlot: HTMLElement;
  resultsSlot: HTMLElement;
}

export function createStrategySimulationView(): StrategySimulationView {
  const element = document.createElement("main");
  element.className = "strategy-view";
  element.setAttribute("aria-label", "Simulación de estrategias");
  element.innerHTML = `
    <aside class="panel strategy-config" aria-label="Configuración">
      <header class="panel-head">
        <h2>Configuración</h2>
      </header>
      <div class="strategy-config-body" data-role="strategy-config"></div>
    </aside>
    <section class="panel strategy-results" aria-label="Resultados" aria-live="polite">
      <header class="panel-head">
        <h2>Resultados</h2>
      </header>
      <div class="strategy-results-body" data-role="strategy-results">
        <p class="empty-state">Aún no hay resultados. Configura y pulsa «Simular».</p>
      </div>
    </section>
  `;

  return {
    element,
    configSlot: query<HTMLElement>(element, "[data-role='strategy-config']"),
    resultsSlot: query<HTMLElement>(element, "[data-role='strategy-results']"),
  };
}

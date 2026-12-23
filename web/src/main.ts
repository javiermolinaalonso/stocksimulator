import "./style.css";
import { mountApp } from "./app";
import { mountForecastingPage } from "./components/forecasting-page";
import { mountOptionsPage } from "./components/options-page";
import { mountStatisticsPage } from "./components/statistics-page";
import {
  forecastingRouteFromHash,
  optionsRouteFromHash,
  reloadsOnHashChange,
  statisticsRouteFromHash,
} from "./router";

const root = document.querySelector<HTMLDivElement>("#app");
if (root === null) {
  throw new Error("No se encontró el contenedor #app");
}

const statisticsRoute = statisticsRouteFromHash(window.location.hash);
const optionsRoute = optionsRouteFromHash(window.location.hash);
const forecastingRoute = forecastingRouteFromHash(window.location.hash);
const onStandalonePage =
  statisticsRoute !== null || optionsRoute !== null || forecastingRoute !== null;
window.addEventListener("hashchange", () => {
  if (reloadsOnHashChange(onStandalonePage, window.location.hash)) {
    window.location.reload();
  }
});

if (statisticsRoute !== null) {
  mountStatisticsPage(root, statisticsRoute);
} else if (optionsRoute !== null) {
  mountOptionsPage(root, optionsRoute);
} else if (forecastingRoute !== null) {
  mountForecastingPage(root, forecastingRoute);
} else {
  mountApp(root);
}

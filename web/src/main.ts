import "./style.css";
import { mountApp } from "./app";
import { mountStatisticsPage } from "./components/statistics-page";
import { reloadsOnHashChange, statisticsRouteFromHash } from "./router";

const root = document.querySelector<HTMLDivElement>("#app");
if (root === null) {
  throw new Error("No se encontró el contenedor #app");
}

const statisticsRoute = statisticsRouteFromHash(window.location.hash);
const onStatisticsPage = statisticsRoute !== null;
window.addEventListener("hashchange", () => {
  if (reloadsOnHashChange(onStatisticsPage, window.location.hash)) {
    window.location.reload();
  }
});

if (statisticsRoute === null) {
  mountApp(root);
} else {
  mountStatisticsPage(root, statisticsRoute);
}

import "./style.css";
import { mountApp } from "./app";

const root = document.querySelector<HTMLDivElement>("#app");
if (root === null) {
  throw new Error("No se encontró el contenedor #app");
}

mountApp(root);

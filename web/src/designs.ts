export const DESIGNS = [
  {
    id: "terminal",
    name: "Terminal",
    description: "Oscuro y denso: watchlist, gráfico y panel lateral en una sola pantalla.",
  },
  {
    id: "broker",
    name: "Broker",
    description: "Claro y limpio: tarjetas, formulario a la derecha y tabla de acciones.",
  },
  {
    id: "studio",
    name: "Studio",
    description: "Editorial: portada grande, gráfico a todo el ancho y tarjetas debajo.",
  },
] as const;

export type DesignId = (typeof DESIGNS)[number]["id"];

const STORAGE_KEY = "stock-simulator.design";

export function isDesignId(value: string | null): value is DesignId {
  return DESIGNS.some((design) => design.id === value);
}

export function loadDesign(): DesignId {
  try {
    const stored = localStorage.getItem(STORAGE_KEY);
    return isDesignId(stored) ? stored : "terminal";
  } catch {
    return "terminal";
  }
}

export function saveDesign(id: DesignId): void {
  try {
    localStorage.setItem(STORAGE_KEY, id);
  } catch {
    // Almacenamiento no disponible (modo privado): el diseño dura la sesión.
  }
}

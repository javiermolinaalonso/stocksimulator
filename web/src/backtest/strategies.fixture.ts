import type { StrategyDescriptor } from "../api/client";

// Descriptor idéntico al valor actual de GET /api/v1/strategies (contrato de #1).
export const MA_CROSSOVER: StrategyDescriptor = {
  id: "ma-crossover",
  name: "Cruce de medias",
  parameters: [
    {
      name: "maType",
      label: "Tipo de media",
      type: "CHOICE",
      defaultValue: "SMA",
      min: null,
      max: null,
      options: ["SMA", "EMA"],
    },
    {
      name: "shortWindow",
      label: "Ventana corta",
      type: "INTEGER",
      defaultValue: "7",
      min: 2,
      max: 200,
      options: [],
    },
    {
      name: "longWindow",
      label: "Ventana larga",
      type: "INTEGER",
      defaultValue: "21",
      min: 3,
      max: 400,
      options: [],
    },
  ],
};

export const BUY_THE_DIP: StrategyDescriptor = {
  id: "buy-the-dip",
  name: "Compra tras caídas",
  parameters: [
    {
      name: "drawdown",
      label: "Caída desde máximos",
      type: "PERCENT",
      defaultValue: "0.1",
      min: 0.01,
      max: 0.9,
      options: [],
    },
    {
      name: "peakWindow",
      label: "Ventana de máximos (sesiones)",
      type: "INTEGER",
      defaultValue: "252",
      min: 20,
      max: 1260,
      options: [],
    },
  ],
};

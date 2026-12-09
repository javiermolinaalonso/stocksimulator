import { describe, expect, it } from "vitest";
import { DEFAULT_VIEW, hashFor, viewFromHash, type ViewId } from "./router";

const VIEWS: ViewId[] = ["acciones", "estrategias", "reales"];

describe("router", () => {
  it("defaults to the stocks view", () => {
    expect(DEFAULT_VIEW).toBe("acciones");
  });

  it.each(["#/estrategias", "#/estrategias/"])("maps %j to the strategies view", (hash) => {
    expect(viewFromHash(hash)).toBe("estrategias");
  });

  it.each(["#/reales", "#/reales/"])("maps %j to the real tickers view", (hash) => {
    expect(viewFromHash(hash)).toBe("reales");
  });

  it("maps the stocks hash to the stocks view", () => {
    expect(viewFromHash("#/acciones")).toBe("acciones");
  });

  it.each(["", "#", "#/otra", "#/ESTRATEGIAS", "#/REALES"])(
    "falls back to the default view for %j",
    (hash) => {
      expect(viewFromHash(hash)).toBe(DEFAULT_VIEW);
    },
  );

  it.each([
    ["acciones", "#/acciones"],
    ["estrategias", "#/estrategias"],
    ["reales", "#/reales"],
  ] as const)("builds the hash for %s", (view, hash) => {
    expect(hashFor(view)).toBe(hash);
  });

  it.each(VIEWS)("round-trips the %s view through its hash", (view) => {
    expect(viewFromHash(hashFor(view))).toBe(view);
  });
});

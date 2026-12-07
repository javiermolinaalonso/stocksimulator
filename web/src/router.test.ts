import { describe, expect, it } from "vitest";
import { DEFAULT_VIEW, hashFor, viewFromHash, type ViewId } from "./router";

const VIEWS: ViewId[] = ["acciones", "estrategias"];

describe("router", () => {
  it("defaults to the stocks view", () => {
    expect(DEFAULT_VIEW).toBe("acciones");
  });

  it.each(["#/estrategias", "#/estrategias/"])("maps %j to the strategies view", (hash) => {
    expect(viewFromHash(hash)).toBe("estrategias");
  });

  it("maps the stocks hash to the stocks view", () => {
    expect(viewFromHash("#/acciones")).toBe("acciones");
  });

  it.each(["", "#", "#/otra", "#/ESTRATEGIAS"])("falls back to the default view for %j", (hash) => {
    expect(viewFromHash(hash)).toBe(DEFAULT_VIEW);
  });

  it.each([
    ["acciones", "#/acciones"],
    ["estrategias", "#/estrategias"],
  ] as const)("builds the hash for %s", (view, hash) => {
    expect(hashFor(view)).toBe(hash);
  });

  it.each(VIEWS)("round-trips the %s view through its hash", (view) => {
    expect(viewFromHash(hashFor(view))).toBe(view);
  });
});

import { describe, expect, it } from "vitest";
import {
  DEFAULT_VIEW,
  hashFor,
  reloadsOnHashChange,
  statisticsHash,
  statisticsRouteFromHash,
  viewFromHash,
  type ViewId,
} from "./router";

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

  it("keeps the default view for a statistics hash", () => {
    expect(viewFromHash("#/estadisticas/abc")).toBe(DEFAULT_VIEW);
  });
});

describe("statisticsRouteFromHash", () => {
  it.each(["#/estadisticas/abc", "#/estadisticas/abc/"])(
    "reads %j as the first path of the stock",
    (hash) => {
      expect(statisticsRouteFromHash(hash)).toEqual({ id: "abc", pathIndex: 0 });
    },
  );

  it("reads an explicit path index", () => {
    expect(statisticsRouteFromHash("#/estadisticas/abc/3")).toEqual({ id: "abc", pathIndex: 3 });
  });

  it("reads the mean of all paths", () => {
    expect(statisticsRouteFromHash("#/estadisticas/abc/media")).toEqual({
      id: "abc",
      pathIndex: null,
    });
  });

  it.each(["x", "-1", "1.5"])("falls back to the first path for the invalid selection %j", (k) => {
    expect(statisticsRouteFromHash(`#/estadisticas/abc/${k}`)).toEqual({ id: "abc", pathIndex: 0 });
  });

  it.each([
    "#/estadisticas",
    "#/estadisticas/",
    "#/acciones",
    "",
    "#/ESTADISTICAS/abc",
    "#/estadisticas/%E0%A4%A",
  ])("is not a statistics route for %j", (hash) => {
    expect(statisticsRouteFromHash(hash)).toBeNull();
  });

  it("decodes the stock id", () => {
    expect(statisticsRouteFromHash("#/estadisticas/a%20b")).toEqual({ id: "a b", pathIndex: 0 });
  });
});

describe("statisticsHash", () => {
  it("builds the plain link of the first path", () => {
    expect(statisticsHash("abc", 0)).toBe("#/estadisticas/abc");
  });

  it("appends a path index other than the first", () => {
    expect(statisticsHash("abc", 2)).toBe("#/estadisticas/abc/2");
  });

  it("appends the mean selection", () => {
    expect(statisticsHash("abc", null)).toBe("#/estadisticas/abc/media");
  });

  it("encodes the stock id", () => {
    expect(statisticsHash("a b/c", 0)).toBe(`#/estadisticas/${encodeURIComponent("a b/c")}`);
  });

  it.each([
    ["abc", 0],
    ["abc", 1],
    ["abc", 7],
    ["abc", null],
    ["a b/c", 2],
  ] as const)("round-trips %j with path %j through the hash", (id, pathIndex) => {
    const hash = statisticsHash(id, pathIndex);

    const route = statisticsRouteFromHash(hash);

    expect(route).toEqual({ id, pathIndex });
    expect(route === null ? null : statisticsHash(route.id, route.pathIndex)).toBe(hash);
  });
});

describe("reloadsOnHashChange", () => {
  it.each(["#/estadisticas/abc/2", "#/acciones", "#/reales", ""])(
    "reloads the statistics page for any hash, %j included",
    (hash) => {
      expect(reloadsOnHashChange(true, hash)).toBe(true);
    },
  );

  it.each([
    ["#/estadisticas/abc", true],
    ["#/estadisticas/abc/media", true],
    ["#/reales", false],
    ["#/estrategias", false],
    ["#/estadisticas", false],
  ] as const)("reloads the app for %j only if it is a statistics route", (hash, reloads) => {
    expect(reloadsOnHashChange(false, hash)).toBe(reloads);
  });
});

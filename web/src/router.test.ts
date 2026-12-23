import { describe, expect, it } from "vitest";
import {
  DEFAULT_VIEW,
  forecastingHash,
  forecastingRouteFromHash,
  hashFor,
  optionsHash,
  optionsRouteFromHash,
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

describe("optionsRouteFromHash", () => {
  const SESSION = "2026-03-02";
  const EXPIRY = "2026-03-20";

  it.each(["#/opciones/abc", "#/opciones/abc/"])(
    "reads %j as the stock without session nor expiry",
    (hash) => {
      expect(optionsRouteFromHash(hash)).toEqual({ id: "abc", session: null, expiry: null });
    },
  );

  it("reads the session", () => {
    expect(optionsRouteFromHash(`#/opciones/abc/${SESSION}`)).toEqual({
      id: "abc",
      session: SESSION,
      expiry: null,
    });
  });

  it.each([`#/opciones/abc/${SESSION}/${EXPIRY}`, `#/opciones/abc/${SESSION}/${EXPIRY}/`])(
    "reads %j as the session and the expiry",
    (hash) => {
      expect(optionsRouteFromHash(hash)).toEqual({ id: "abc", session: SESSION, expiry: EXPIRY });
    },
  );

  it.each(["x", "2026-3-2", "20260302", "2026-03-02T00:00"])(
    "ignores the invalid session %j and the expiry after it",
    (session) => {
      expect(optionsRouteFromHash(`#/opciones/abc/${session}/${EXPIRY}`)).toEqual({
        id: "abc",
        session: null,
        expiry: null,
      });
    },
  );

  it.each(["x", "2026-3-20"])("ignores the invalid expiry %j", (expiry) => {
    expect(optionsRouteFromHash(`#/opciones/abc/${SESSION}/${expiry}`)).toEqual({
      id: "abc",
      session: SESSION,
      expiry: null,
    });
  });

  it("keeps a well-formed date even if it is not a session", () => {
    expect(optionsRouteFromHash("#/opciones/abc/2026-03-07")?.session).toBe("2026-03-07");
  });

  it("decodes the stock id", () => {
    expect(optionsRouteFromHash("#/opciones/a%20b")).toEqual({
      id: "a b",
      session: null,
      expiry: null,
    });
  });

  it.each([
    "#/opciones",
    "#/opciones/",
    "#/OPCIONES/abc",
    "#/estadisticas/abc",
    "#/acciones",
    "",
    "#/opciones/%E0%A4%A",
  ])("is not an options route for %j", (hash) => {
    expect(optionsRouteFromHash(hash)).toBeNull();
  });
});

describe("optionsHash", () => {
  it("builds the plain link of the stock", () => {
    expect(optionsHash("abc", null, null)).toBe("#/opciones/abc");
  });

  it("appends the session", () => {
    expect(optionsHash("abc", "2026-03-02", null)).toBe("#/opciones/abc/2026-03-02");
  });

  it("appends the session and the expiry", () => {
    expect(optionsHash("abc", "2026-03-02", "2026-03-20")).toBe(
      "#/opciones/abc/2026-03-02/2026-03-20",
    );
  });

  it("drops an expiry without session", () => {
    expect(optionsHash("abc", null, "2026-03-20")).toBe("#/opciones/abc");
  });

  it("encodes the stock id", () => {
    expect(optionsHash("a b/c", null, null)).toBe(`#/opciones/${encodeURIComponent("a b/c")}`);
  });

  it.each([
    ["abc", null, null],
    ["abc", "2026-03-02", null],
    ["abc", "2026-03-02", "2026-03-20"],
    ["a b/c", "2026-03-02", "2026-06-19"],
  ] as const)("round-trips %j, %j, %j through the hash", (id, session, expiry) => {
    const hash = optionsHash(id, session, expiry);

    const route = optionsRouteFromHash(hash);

    expect(route).toEqual({ id, session, expiry });
    expect(route === null ? null : optionsHash(route.id, route.session, route.expiry)).toBe(hash);
  });
});

describe("options hash next to the existing routes", () => {
  it("keeps the default view for an options hash", () => {
    expect(viewFromHash("#/opciones/abc")).toBe(DEFAULT_VIEW);
  });

  it("is not a statistics route for an options hash", () => {
    expect(statisticsRouteFromHash("#/opciones/abc")).toBeNull();
  });
});

describe("reloadsOnHashChange with standalone pages", () => {
  it.each([
    ["#/opciones/abc", true],
    ["#/opciones/abc/2026-03-02/2026-03-20", true],
    ["#/opciones", false],
    ["#/opciones/", false],
  ] as const)("reloads the app for %j only if it is a standalone route", (hash, reloads) => {
    expect(reloadsOnHashChange(false, hash)).toBe(reloads);
  });

  it.each(["#/opciones/abc/2026-03-03", "#/acciones"])(
    "reloads the options page for any hash, %j included",
    (hash) => {
      expect(reloadsOnHashChange(true, hash)).toBe(true);
    },
  );
});

describe("forecastingRouteFromHash", () => {
  const SESSION = "2026-03-02";

  it.each(["#/forecasting", "#/forecasting/"])("reads %j as the page without a stock", (hash) => {
    expect(forecastingRouteFromHash(hash)).toEqual({ id: null, pathIndex: 0, session: null });
  });

  it.each(["#/forecasting/abc", "#/forecasting/abc/"])(
    "reads %j as the first path of the stock without session",
    (hash) => {
      expect(forecastingRouteFromHash(hash)).toEqual({ id: "abc", pathIndex: 0, session: null });
    },
  );

  it.each(["#/forecasting/abc/3", "#/forecasting/abc/3/"])("reads the path index of %j", (hash) => {
    expect(forecastingRouteFromHash(hash)).toEqual({ id: "abc", pathIndex: 3, session: null });
  });

  it.each([`#/forecasting/abc/3/${SESSION}`, `#/forecasting/abc/3/${SESSION}/`])(
    "reads the cut session of %j",
    (hash) => {
      expect(forecastingRouteFromHash(hash)).toEqual({
        id: "abc",
        pathIndex: 3,
        session: SESSION,
      });
    },
  );

  it.each(["x", "-1", "1.5"])(
    "falls back to the first path for the invalid index %j and keeps the session",
    (index) => {
      expect(forecastingRouteFromHash(`#/forecasting/abc/${index}/${SESSION}`)).toEqual({
        id: "abc",
        pathIndex: 0,
        session: SESSION,
      });
    },
  );

  it.each(["x", "2026-3-2", "20260302", "2026-03-02T00:00"])(
    "ignores the invalid session %j",
    (session) => {
      expect(forecastingRouteFromHash(`#/forecasting/abc/3/${session}`)).toEqual({
        id: "abc",
        pathIndex: 3,
        session: null,
      });
    },
  );

  it("decodes the stock id", () => {
    expect(forecastingRouteFromHash("#/forecasting/a%20b")?.id).toBe("a b");
  });

  it.each([
    "",
    "#/acciones",
    "#/FORECASTING",
    "#/forecastings",
    "#/opciones/abc",
    "#/forecasting/%E0%A4%A",
  ])("is not a forecasting route for %j", (hash) => {
    expect(forecastingRouteFromHash(hash)).toBeNull();
  });
});

describe("forecastingHash", () => {
  it.each([
    [null, 0, null, "#/forecasting"],
    ["abc", 0, null, "#/forecasting/abc"],
    ["abc", 2, null, "#/forecasting/abc/2"],
    ["abc", 0, "2026-03-02", "#/forecasting/abc/0/2026-03-02"],
    ["abc", 2, "2026-03-02", "#/forecasting/abc/2/2026-03-02"],
  ] as const)("builds the link of %j, path %j, session %j", (id, pathIndex, session, hash) => {
    expect(forecastingHash(id, pathIndex, session)).toBe(hash);
  });

  it("encodes the stock id", () => {
    expect(forecastingHash("a b/c", 0, null)).toBe(`#/forecasting/${encodeURIComponent("a b/c")}`);
  });

  it.each([
    [null, 0, null],
    ["abc", 0, null],
    ["abc", 7, null],
    ["abc", 0, "2026-03-02"],
    ["a b/c", 2, "2026-03-02"],
  ] as const)("round-trips %j, %j, %j through the hash", (id, pathIndex, session) => {
    const hash = forecastingHash(id, pathIndex, session);

    const route = forecastingRouteFromHash(hash);

    expect(route).toEqual({ id, pathIndex, session });
    expect(route === null ? null : forecastingHash(route.id, route.pathIndex, route.session)).toBe(
      hash,
    );
  });
});

describe("forecasting hash next to the existing routes", () => {
  it("keeps the default view for a forecasting hash", () => {
    expect(viewFromHash("#/forecasting/abc")).toBe(DEFAULT_VIEW);
  });

  it("is neither a statistics nor an options route", () => {
    expect(statisticsRouteFromHash("#/forecasting/abc")).toBeNull();
    expect(optionsRouteFromHash("#/forecasting/abc")).toBeNull();
  });

  it.each([
    ["#/forecasting", true],
    ["#/forecasting/abc", true],
    ["#/forecasting/abc/3/2026-03-02", true],
    ["#/forecastings", false],
  ] as const)("reloads the app for %j only if it is a standalone route", (hash, reloads) => {
    expect(reloadsOnHashChange(false, hash)).toBe(reloads);
  });
});

import { afterEach, describe, expect, it, vi } from "vitest";
import { DESIGNS, isDesignId, loadDesign, saveDesign } from "./designs";

function storage(initial: Record<string, string> = {}): Storage {
  const data = new Map(Object.entries(initial));
  return {
    get length() {
      return data.size;
    },
    clear: () => data.clear(),
    getItem: (key) => data.get(key) ?? null,
    key: (index) => [...data.keys()][index] ?? null,
    removeItem: (key) => data.delete(key),
    setItem: (key, value) => data.set(key, value),
  };
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("designs", () => {
  it("exposes three designs", () => {
    expect(DESIGNS.map((design) => design.id)).toEqual(["terminal", "broker", "studio"]);
  });

  it("validates design ids", () => {
    expect(isDesignId("broker")).toBe(true);
    expect(isDesignId("nope")).toBe(false);
    expect(isDesignId(null)).toBe(false);
  });

  it("loads the stored design", () => {
    vi.stubGlobal("localStorage", storage({ "stock-simulator.design": "studio" }));
    expect(loadDesign()).toBe("studio");
  });

  it("falls back to terminal for missing or invalid values", () => {
    vi.stubGlobal("localStorage", storage());
    expect(loadDesign()).toBe("terminal");
    vi.stubGlobal("localStorage", storage({ "stock-simulator.design": "nope" }));
    expect(loadDesign()).toBe("terminal");
  });

  it("falls back to terminal when storage is unavailable", () => {
    vi.stubGlobal("localStorage", {
      getItem: () => {
        throw new Error("blocked");
      },
    });
    expect(loadDesign()).toBe("terminal");
  });

  it("persists the chosen design", () => {
    const fake = storage();
    vi.stubGlobal("localStorage", fake);
    saveDesign("broker");
    expect(fake.getItem("stock-simulator.design")).toBe("broker");
  });

  it("ignores storage errors when saving", () => {
    vi.stubGlobal("localStorage", {
      setItem: () => {
        throw new Error("blocked");
      },
    });
    expect(() => saveDesign("studio")).not.toThrow();
  });
});

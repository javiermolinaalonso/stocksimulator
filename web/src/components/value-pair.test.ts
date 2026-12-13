import { describe, expect, it } from "vitest";
import type { Side } from "../strategy-simulation/summary";
import { pairMarkup } from "./value-pair";

const SPAN = /<span( class="([^"]*)")?>([^<]*)<\/span>/g;

function sides(better: Side | null, strategy = "10%", dca = "5%") {
  const html = pairMarkup({ strategy, dca, better });
  const inner = html.replace(/^<span class="value-pair">/, "").replace(/<\/span>$/, "");
  return [...inner.matchAll(SPAN)].map((m) => ({ cls: m[2] ?? "", text: m[3] }));
}

describe("pairMarkup", () => {
  it("renders strategy left, a slash, and dca right", () => {
    expect(sides(null).map((s) => s.text)).toEqual(["10%", "/", "5%"]);
  });

  it("escapes html on both sides", () => {
    const html = pairMarkup({ strategy: "<b>&", dca: "<i>", better: null });
    expect(html).toContain("&lt;b&gt;&amp;");
    expect(html).toContain("&lt;i&gt;");
    expect(html).not.toContain("<b>");
    expect(html).not.toContain("<i>");
  });

  it("marks strategy as better and dca as worse", () => {
    const [left, slash, right] = sides("strategy");
    expect(left.cls).toBe("value-pair-better");
    expect(slash.cls).toBe("");
    expect(right.cls).toBe("value-pair-worse");
  });

  it("marks dca as better and strategy as worse", () => {
    const [left, slash, right] = sides("dca");
    expect(left.cls).toBe("value-pair-worse");
    expect(slash.cls).toBe("");
    expect(right.cls).toBe("value-pair-better");
  });

  it("adds no class when there is no better side", () => {
    expect(sides(null).map((s) => s.cls)).toEqual(["", "", ""]);
  });
});

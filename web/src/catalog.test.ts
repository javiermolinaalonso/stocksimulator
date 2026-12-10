import { describe, expect, it } from "vitest";
import { pickCatalogItem } from "./catalog";

const A = { id: "a", name: "Primero" };
const B = { id: "b", name: "Segundo" };

describe("pickCatalogItem", () => {
  it("returns the item with the preferred id", () => {
    expect(pickCatalogItem([A, B], "b")).toBe(B);
  });

  it("returns the first item when there is no preferred id", () => {
    expect(pickCatalogItem([A, B], null)).toBe(A);
  });

  it("falls back to the first item when the preferred id is not in the catalog", () => {
    expect(pickCatalogItem([A, B], "desconocido")).toBe(A);
  });

  it("returns null for an empty catalog", () => {
    expect(pickCatalogItem([], "b")).toBeNull();
  });
});

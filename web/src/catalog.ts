export function pickCatalogItem<T extends { id: string }>(
  items: readonly T[],
  id: string | null,
): T | null {
  return items.find((candidate) => candidate.id === id) ?? items[0] ?? null;
}

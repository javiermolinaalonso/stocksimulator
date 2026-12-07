export type ViewId = "acciones" | "estrategias";

export const DEFAULT_VIEW: ViewId = "acciones";

const PREFIX = "#/";

export function hashFor(view: ViewId): string {
  return `${PREFIX}${view}`;
}

export function viewFromHash(hash: string): ViewId {
  if (!hash.startsWith(PREFIX)) {
    return DEFAULT_VIEW;
  }
  const path = hash.slice(PREFIX.length).replace(/\/$/, "");
  return path === "estrategias" ? "estrategias" : DEFAULT_VIEW;
}

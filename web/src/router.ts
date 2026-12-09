export type ViewId = "acciones" | "estrategias" | "reales";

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
  if (path === "estrategias" || path === "reales") {
    return path;
  }
  return DEFAULT_VIEW;
}

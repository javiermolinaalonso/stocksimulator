export const SEED_LIMIT = 1_000_000;

// Un envío nunca repite la semilla del anterior: dos clics seguidos darían la misma acción.
export function nextSeed(previous: number | null, random: () => number = Math.random): number {
  const seed = Math.floor(random() * SEED_LIMIT);
  return seed === previous ? (seed + 1) % SEED_LIMIT : seed;
}

import type { Spot } from "@/features/expertise/ui/map/ball-camera";

const WAYS: Readonly<Record<string, readonly [number, number]>> = {
  ArrowRight: [1, 0],
  ArrowLeft: [-1, 0],
  ArrowDown: [0, 1],
  ArrowUp: [0, -1],
};
/** A knot off to the side costs more than one straight on, and one at the back more than one in front. */
const ASIDE = 2;
const BEHIND = 120;
const WIDEST = 1.5;

/** The knot a key leads to from another: the nearest that way, or the first and the last. Null for any other key. */
export function knotTowards(
  key: string,
  from: number,
  spots: readonly Spot[],
): number | null {
  if (key === "Home") return 0;
  if (key === "End") return spots.length - 1;
  const way = WAYS[key];
  const start = spots[from];
  if (way === undefined || start === undefined) return null;
  let best = { place: from, cost: Infinity };
  spots.forEach(({ x, y, depth }, place) => {
    const along = (x - start.x) * way[0] + (y - start.y) * way[1];
    const aside = Math.abs((x - start.x) * way[1] + (y - start.y) * way[0]);
    if (along <= 0 || aside > along * WIDEST) return;
    const cost = along + aside * ASIDE + (1 - depth) * BEHIND;
    if (cost < best.cost) best = { place, cost };
  });
  return best.place;
}

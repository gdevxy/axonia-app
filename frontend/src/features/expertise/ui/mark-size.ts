import type { GraphSize } from "@/features/expertise/ui/use-graph-size";

/** A mark's share of the shorter side of the box, in pixels, and what it may be at either end of the zoom. */
const MARK_PX_SHARE = 0.0155;
const MARK_PX_MIN = 5;
const MARK_PX_MAX = 22;

export function markPxFor(size: GraphSize, zoom: number): number {
  const base = Math.min(size.width, size.height) * MARK_PX_SHARE;
  return Math.min(MARK_PX_MAX, Math.max(MARK_PX_MIN, base * zoom));
}

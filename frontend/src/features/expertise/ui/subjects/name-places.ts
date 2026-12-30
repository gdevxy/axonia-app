import {
  isNarrow,
  type Projection,
  type Viewport,
} from "@/components/nerve/camera";

const FANNED_OUT = 0.8;

/** Moves names that would lie on each other apart, and keeps the whole column where it was. */
export function spreadApart(
  tops: readonly number[],
  heights: readonly number[],
): number[] {
  const placed: number[] = [];
  tops.forEach((top, index) => {
    const above = placed[index - 1];
    const floor = above === undefined ? top : above + (heights[index - 1] ?? 0);
    placed.push(Math.max(top, floor));
  });
  const pushed = (placed.at(-1) ?? 0) - (tops.at(-1) ?? 0);
  return placed.map((top) => top - pushed / 2);
}

/** How high each name lies: level with its strand's end, or above its strand on a phone. */
export function nameTops(
  viewport: Viewport,
  ends: readonly number[],
  heights: readonly number[],
): number[] {
  const share = isNarrow(viewport) ? 1 : 0.5;
  return spreadApart(
    ends.map((end, index) => end - (heights[index] ?? 0) * share),
    heights,
  );
}

/** The names wait until the strands have left each other. */
export function areFannedOut(projection: Projection): boolean {
  return projection.pose.fan > FANNED_OUT;
}

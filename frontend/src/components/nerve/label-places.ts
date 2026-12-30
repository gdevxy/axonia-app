/** Moves labels down where they would overlap, then up again from `floor` when the column runs past it. */
export function labelTops(
  ends: readonly number[],
  heights: readonly number[],
  floor: number,
): number[] {
  let free = Number.NEGATIVE_INFINITY;
  const placed = ends.map((end, index) => {
    const height = heights[index] ?? 0;
    const at = Math.max(end - height / 2, free);
    free = at + height;
    return at;
  });
  let ceiling = floor;
  for (let index = placed.length - 1; index >= 0; index--) {
    ceiling = Math.min(placed[index] ?? 0, ceiling - (heights[index] ?? 0));
    placed[index] = ceiling;
  }
  return placed;
}

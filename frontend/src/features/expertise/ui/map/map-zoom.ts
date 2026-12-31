export const ZOOM_MIN = 0.6;
/** Close enough to part what the busiest tag piles on top of itself over time. */
export const ZOOM_MAX = 8;
export const ZOOM_STEP = 1.15;

export function clampZoom(zoom: number): number {
  return Math.min(ZOOM_MAX, Math.max(ZOOM_MIN, zoom));
}

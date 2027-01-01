import type { Pose, Room, Viewport } from "@/components/nerve/camera";
import { FOCAL } from "@/components/nerve/focal";

/** Half the ring's width in the world, its loosest hairs included. */
export const RING_REACH = 2.35;

const CLOSEST = 8.4;
const COLUMN = { margin: 0.05, widest: 576, share: 0.38, gap: 32 };

/** Where the words beside the ring end: the column `PreviewFrame` gives them. */
export function wordsEnd(width: number): number {
  return (
    width * COLUMN.margin +
    Math.min(COLUMN.widest, width * COLUMN.share) +
    COLUMN.gap
  );
}

/** The ring stands in the middle of the width the words leave free, and steps back until it fits
 *  there: sized on the height alone, it grew over the words in a tall window. */
export function ringBeside({
  width,
  height,
}: Viewport): Pick<Pose, "eyeZ" | "shiftX"> {
  const start = wordsEnd(width);
  const free = width - start;
  return {
    eyeZ: Math.max(CLOSEST, (RING_REACH * FOCAL * height) / free),
    shiftX: (start + width) / width - 1,
  };
}

/** The ring fills the room a page keeps for it, and no more of the window than that. */
export function ringInRoom(
  { width, height }: Viewport,
  { top, bottom }: Room,
): Pick<Pose, "eyeZ" | "shiftX" | "shiftY"> {
  const across = Math.max(1, Math.min(bottom - top, width));
  return {
    eyeZ: (RING_REACH * FOCAL * height) / across,
    shiftX: 0,
    shiftY: 1 - (top + bottom) / height,
  };
}

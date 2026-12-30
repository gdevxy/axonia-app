import type { StrandPaint } from "@/components/woven/strand-paint";
import type { Thread } from "@/components/woven/thread";

const FIBRES = 14;
const SPREAD = 18;

/** One of the threads that come in from the window's left edge together and part on their way down a list. */
export function trunkThread(
  knot: string,
  place: number,
  { rgb }: StrandPaint,
  fibres = FIBRES,
): Thread {
  return {
    id: knot,
    from: { edge: "left", place },
    to: { knot, side: "left" },
    rgb,
    fibres,
    spread: SPREAD,
  };
}

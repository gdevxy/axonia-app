import { useState } from "react";

import type { Stop } from "@/features/community/domain/time-travel";
import {
  isInWindow,
  type TimeWindow,
  windowAround,
} from "@/features/community/domain/time-window";

/**
 * The year of sessions the line shows. It stands still while the reader moves inside it, so what
 * is dragged stays under the finger, and centres on the session that leads out of it.
 */
export function useTimeWindow(
  stops: readonly Stop[],
  place: number,
): TimeWindow {
  const [kept, setKept] = useState(() => ({
    stops,
    window: windowAround(stops, place),
  }));
  if (kept.stops === stops && isInWindow(kept.window, place))
    return kept.window;
  const window = windowAround(stops, place);
  setKept({ stops, window });
  return window;
}

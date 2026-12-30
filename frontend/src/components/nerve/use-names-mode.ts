import { useCallback, useEffect, useState } from "react";

import { useDrawable } from "@/components/nerve/use-nerve";

/** How long the names wait for a first picture before they stand as a plain list. */
const PATIENCE_MS = 4000;

export type NamesMode = "waiting" | "placed" | "list";

/** Names wait for the strands they stand on, and never longer than a reader would: a picture that
 *  cannot be drawn leaves a plain list. A window in the background draws nothing, so it waits. */
export function useNamesMode(): { mode: NamesMode; onPlaced: () => void } {
  const drawable = useDrawable();
  const [stand, setMode] = useState<NamesMode>("waiting");
  const mode = drawable ? stand : "list";
  const waiting = mode === "waiting";
  useEffect(() => {
    if (!waiting) return undefined;
    let patience: number | undefined;
    const wait = () => {
      window.clearTimeout(patience);
      if (!document.hidden) {
        patience = window.setTimeout(() => setMode("list"), PATIENCE_MS);
      }
    };
    wait();
    document.addEventListener("visibilitychange", wait);
    return () => {
      window.clearTimeout(patience);
      document.removeEventListener("visibilitychange", wait);
    };
  }, [waiting]);
  return { mode, onPlaced: useCallback(() => setMode("placed"), []) };
}

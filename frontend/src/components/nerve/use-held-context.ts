import { type RefObject, useEffect, useState } from "react";
import { flushSync } from "react-dom";

import type { NerveStore } from "@/components/nerve/nerve-store";

/** How long a lost context may take to come back before the page does without its picture. */
const PATIENCE_MS = 4000;

/**
 * Whether the browser holds the canvas's context. A lost one is asked back once: a second loss
 * means the machine cannot keep it, and the pages then stand without a picture.
 */
export function useHeldContext(
  canvasRef: RefObject<HTMLCanvasElement | null>,
  store: NerveStore,
): boolean {
  const [held, setHeld] = useState(true);
  useEffect(() => {
    const canvas = canvasRef.current;
    if (canvas === null) return undefined;
    let lostBefore = false;
    let patience: number | undefined;
    const lost = (event: Event) => {
      // At once: a drawing let go of later would take the context that came back with it.
      flushSync(() => setHeld(false));
      if (lostBefore) {
        store.draws(false);
        return;
      }
      lostBefore = true;
      // Without this the browser never gives the context back.
      event.preventDefault();
      patience = window.setTimeout(() => store.draws(false), PATIENCE_MS);
    };
    const restored = () => {
      window.clearTimeout(patience);
      store.draws(true);
      setHeld(true);
    };
    canvas.addEventListener("webglcontextlost", lost);
    canvas.addEventListener("webglcontextrestored", restored);
    return () => {
      window.clearTimeout(patience);
      canvas.removeEventListener("webglcontextlost", lost);
      canvas.removeEventListener("webglcontextrestored", restored);
    };
  }, [canvasRef, store]);
  return held;
}

import {
  createContext,
  useContext,
  useEffect,
  useSyncExternalStore,
} from "react";

import { UNBORN } from "@/components/nerve/nerve-data";
import type { NerveScene } from "@/components/nerve/nerve-renderer";
import { NerveStore } from "@/components/nerve/nerve-store";

export const NerveContext = createContext<NerveStore>(new NerveStore());

export function useNerveStore(): NerveStore {
  return useContext(NerveContext);
}

/** Whether this page has a picture, for words that speak of it. A layout asks with `undrawn:`. */
export function useDrawable(): boolean {
  const store = useNerveStore();
  return useSyncExternalStore(store.subscribe, store.drawable, () => false);
}

/** States what the canvas behind this page shows, over whatever its place shows. Keep the scene's
 *  identity stable. `null` leaves the place's own picture. */
export function useNerve(scene: NerveScene | null): void {
  const store = useNerveStore();
  useEffect(() => {
    store.showPage(scene);
    return () => store.showPage(null);
  }, [store, scene]);
}

/** The picture of a whole place, which every page in it falls back to. For a shell. */
export function useNervePlace(scene: NerveScene | null): void {
  const store = useNerveStore();
  useEffect(() => {
    store.showPlace(scene);
    return () => store.showPlace(null);
  }, [store, scene]);
}

/** Stops the nerve while a page shows a picture of its own. */
export function useNerveAsleep(): void {
  const store = useNerveStore();
  useEffect(() => {
    store.rest(true);
    return () => store.rest(false);
  }, [store]);
}

/** Lets the picture move up with a page whose own words stand on it. */
export function useNerveMovesWithPage(): void {
  const store = useNerveStore();
  useEffect(() => {
    store.anchor(true);
    return () => store.anchor(false);
  }, [store]);
}

/** Fades the picture as the window scrolls, for a page outside the shell. */
export function useNerveFadesWithWindow(active = true): void {
  const store = useNerveStore();
  useEffect(() => {
    if (!active) return undefined;
    const fade = () => store.scrolled(window.scrollY);
    fade();
    window.addEventListener("scroll", fade, { passive: true });
    return () => {
      window.removeEventListener("scroll", fade);
      store.scrolled(0);
    };
  }, [store, active]);
}

/** The width of Tailwind's `lg`: below it the words of these pages stand under the ring. */
const BESIDE_FROM = 1024;

const RING: NerveScene = {
  data: UNBORN,
  view: { kind: "ring" },
  highlight: null,
  steer: ({ width }) =>
    width < BESIDE_FROM ? { eyeZ: 12.3, shiftX: 0, shiftY: 0.42 } : {},
};

/** The ring nobody has threaded yet, behind a page that stands outside every guild. */
export function useRingBackdrop(): void {
  useNerve(RING);
  useNerveFadesWithWindow();
}

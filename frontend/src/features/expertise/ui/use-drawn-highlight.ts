import { useState } from "react";

import {
  type DrawnHighlight,
  transitionFor,
} from "@/features/expertise/ui/echo-transition";
import type { MapHighlight } from "@/features/expertise/ui/map-highlight";
import type { MapSearch } from "@/features/expertise/ui/map-search";
import { useMediaQuery } from "@/lib/use-media-query";

/** What the drawing shows and how it gets there, decided in render from what it showed before. */
export function useDrawnHighlight({
  lit,
  settled,
  found,
}: Readonly<{
  lit: MapHighlight;
  settled: string;
  found: MapSearch | null;
}>): DrawnHighlight {
  const reduced = useMediaQuery("(prefers-reduced-motion: reduce)");
  // The previous term is kept in state rather than a ref so the transition is decided in render, from what was shown.
  const [shown, setShown] = useState<{ term: string; drawn: DrawnHighlight }>({
    term: settled,
    drawn: { highlight: lit, transition: "snap" },
  });
  if (shown.drawn.highlight !== lit) {
    setShown({
      term: settled,
      drawn: {
        highlight: lit,
        transition: transitionFor({
          from: shown.term,
          to: settled,
          found,
          reduced,
        }),
      },
    });
  }
  return shown.drawn;
}

import { type RefObject, useEffect, useState } from "react";

export interface ScrollEdges {
  /** Whether content lies hidden past the upper edge, and past the lower one. */
  readonly above: boolean;
  readonly below: boolean;
}

const NOTHING_HIDDEN: ScrollEdges = { above: false, below: false };

/** What a box that scrolls hides, kept true as it scrolls and as the box or its one child grows. */
export function useScrollEdges(
  ref: RefObject<HTMLElement | null>,
): ScrollEdges {
  const [edges, setEdges] = useState(NOTHING_HIDDEN);
  useEffect(() => {
    const box = ref.current;
    if (box === null) return;
    const measure = () => {
      const above = box.scrollTop > 1;
      const below = box.scrollHeight - box.clientHeight - box.scrollTop > 1;
      setEdges((known) =>
        known.above === above && known.below === below
          ? known
          : { above, below },
      );
    };
    measure();
    const sizes = new ResizeObserver(measure);
    sizes.observe(box);
    if (box.firstElementChild !== null) sizes.observe(box.firstElementChild);
    box.addEventListener("scroll", measure, { passive: true });
    return () => {
      sizes.disconnect();
      box.removeEventListener("scroll", measure);
    };
  }, [ref]);
  return edges;
}

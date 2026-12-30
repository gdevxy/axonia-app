import { type RefObject, useLayoutEffect } from "react";

import type { Room } from "@/components/nerve/camera";

/** Says where the element the strands run behind stands in the window, and null once it is gone. */
export function useRoom(
  ref: RefObject<HTMLElement | null>,
  onMeasure: (room: Room | null) => void,
): void {
  useLayoutEffect(() => {
    const element = ref.current;
    if (element === null) return undefined;
    const measure = () => {
      const { top, bottom } = element.getBoundingClientRect();
      const scrolled = element.closest("main")?.scrollTop ?? 0;
      if (bottom > top) {
        onMeasure({
          top: Math.round(top + scrolled),
          bottom: Math.round(bottom + scrolled),
        });
      }
    };
    measure();
    const observer = new ResizeObserver(measure);
    observer.observe(element);
    if (element.parentElement !== null) observer.observe(element.parentElement);
    return () => {
      observer.disconnect();
      onMeasure(null);
    };
  }, [ref, onMeasure]);
}

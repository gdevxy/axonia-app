import { useCallback, useEffect, useState } from "react";

import { clampZoom, ZOOM_STEP } from "@/features/expertise/ui/map/map-zoom";

/**
 * How close the picture is, by the wheel, a pinch or the buttons. React listens to the wheel passively, which cannot
 * keep the page from scrolling along, hence the listener of its own.
 */
export function useMapZoom(box: HTMLElement | null): {
  zoom: number;
  setZoom: (next: number) => void;
  zoomBy: (factor: number) => void;
} {
  const [zoom, setZoom] = useState(1);
  const zoomBy = useCallback(
    (factor: number) => setZoom((now) => clampZoom(now * factor)),
    [],
  );

  useEffect(() => {
    if (box === null) return undefined;
    const onWheel = (event: WheelEvent) => {
      event.preventDefault();
      if (event.deltaY === 0) return;
      zoomBy(event.deltaY < 0 ? ZOOM_STEP : 1 / ZOOM_STEP);
    };
    box.addEventListener("wheel", onWheel, { passive: false });
    return () => box.removeEventListener("wheel", onWheel);
  }, [box, zoomBy]);

  return { zoom, setZoom, zoomBy };
}

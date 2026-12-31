import { type PointerEvent, useState } from "react";

import { useHand } from "@/features/expertise/ui/map/use-hand";
import type { GraphSize } from "@/features/expertise/ui/use-graph-size";

/** Where the picture is held, in its own pixels from the middle. */
export interface Pan {
  readonly x: number;
  readonly y: number;
}

const RESTING: Pan = { x: 0, y: 0 };

const within = (value: number, limit: number) =>
  Math.min(limit, Math.max(-limit, value));

/** The picture goes exactly as far as the zoom pushed it out of the frame, and at rest nowhere. */
function heldInFrame(pan: Pan, size: GraphSize, zoom: number): Pan {
  const share = Math.max(0, 1 - 1 / zoom) / 2;
  return {
    x: within(pan.x, size.width * share),
    y: within(pan.y, size.height * share),
  };
}

/** Carries the picture under the hand, and brings it closer between two fingers. */
export function useStreamPan({
  size,
  zoom,
  onZoomBy,
  onTap,
}: Readonly<{
  size: GraphSize;
  zoom: number;
  onZoomBy: (factor: number) => void;
  onTap: (event: PointerEvent<HTMLElement>) => void;
}>) {
  const [pan, setPan] = useState(RESTING);
  const { handlers } = useHand({
    onDrag: (dx, dy) =>
      setPan((now) =>
        heldInFrame({ x: now.x - dx / zoom, y: now.y - dy / zoom }, size, zoom),
      ),
    onPinch: onZoomBy,
    onTap,
  });
  return { pan: heldInFrame(pan, size, zoom), handlers };
}

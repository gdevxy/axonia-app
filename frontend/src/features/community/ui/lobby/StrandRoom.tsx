import { useRef } from "react";

import type { Room } from "@/components/nerve/camera";
import { useRoom } from "@/components/nerve/use-room";

/** Holds the page open for the strands behind it, and says where that opening is. Closed when their names stand as a list. */
export function StrandRoom({
  onMeasure,
}: Readonly<{ onMeasure: (room: Room | null) => void }>) {
  const ref = useRef<HTMLDivElement>(null);
  useRoom(ref, onMeasure);
  return (
    <div
      ref={ref}
      aria-hidden
      className="min-h-44 flex-1 group-has-data-listed/front:hidden lg:col-span-2 lg:row-start-2 lg:min-h-48 lg:self-stretch"
    />
  );
}

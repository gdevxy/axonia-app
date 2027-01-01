import { useRef } from "react";

import type { Room } from "@/components/nerve/camera";
import { useRoom } from "@/components/nerve/use-room";

/** The ring's room on a page too narrow for it to stand beside the words. */
export function RingRoom({
  onMeasure,
}: Readonly<{ onMeasure: (room: Room | null) => void }>) {
  const ref = useRef<HTMLDivElement>(null);
  useRoom(ref, onMeasure);
  return (
    <div
      ref={ref}
      aria-hidden
      data-testid="ring-room"
      className="undrawn:hidden h-[clamp(11rem,28svh,20rem)]"
    />
  );
}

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

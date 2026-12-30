import { type RefObject, useEffect } from "react";

import {
  isNarrow,
  project,
  type Projection,
  strandY,
  stretchOf,
} from "@/components/nerve/camera";
import type { Weave } from "@/components/nerve/nerve-data";
import { COLUMN_STEP } from "@/components/nerve/shaders";
import { useNerveStore } from "@/components/nerve/use-nerve";

export interface PinnedAt {
  readonly x: number;
  readonly y: number;
  readonly narrow: boolean;
  /** Whether the whole nerve is spread out and the strand has grown this far. */
  readonly reached: boolean;
  /** The share of the year the strands have grown to. */
  readonly grown: number;
}

/** Where a label of this width starts so that it stays in the window, as near to `left` as it can. */
export function keptInside(
  left: number,
  label: number,
  width: number,
  margin: number,
): number {
  return Math.min(width - label - margin, Math.max(margin, left));
}

/** Tells, on every frame, where a place on a strand stands in the window. */
export function pinOn(
  projection: Projection,
  weave: Weave,
  { strand, column }: Readonly<{ strand: number; column: number }>,
): PinnedAt {
  const { pose, viewport } = projection;
  const along = column * COLUMN_STEP;
  const x = along * stretchOf(pose, weave);
  const { x: left, y: top } = project(
    projection,
    x,
    strandY(weave, viewport, strand, x),
  );
  return {
    x: left,
    y: top,
    narrow: isNarrow(viewport),
    reached: pose.fan > 0.85 && pose.grown > along + 1,
    grown: pose.grown / ((weave.now + 1) * COLUMN_STEP),
  };
}

/** Keeps the children of a list on their places of the strands for as long as it is shown. */
export function usePins(
  list: RefObject<HTMLElement | null>,
  shown: boolean,
  place: (
    item: HTMLElement,
    index: number,
    at: Projection,
    weave: Weave,
  ) => void,
): void {
  const store = useNerveStore();
  useEffect(() => {
    if (!shown) return undefined;
    return store.onFrame((projection, weave) => {
      Array.from(list.current?.children ?? []).forEach((item, index) => {
        if (item instanceof HTMLElement) place(item, index, projection, weave);
      });
    });
  }, [store, list, shown, place]);
}

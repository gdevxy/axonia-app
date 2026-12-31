import { useMemo } from "react";

import type { PlacedContribution } from "@/features/expertise/ui/contribution-placement";
import type { Pan } from "@/features/expertise/ui/map/use-stream-pan";
import { streamLabels } from "@/features/expertise/ui/map-labels";
import {
  type PlacedLabel,
  placeLabels,
} from "@/features/expertise/ui/map-labels-placement";
import type { DrawnGroup } from "@/features/expertise/ui/named-area-grouping";
import { buildStream } from "@/features/expertise/ui/stream-bins";
import {
  binsFor,
  type Spot,
  stack,
  type StreamCamera,
  streamPointOf,
  streamSpotOf,
} from "@/features/expertise/ui/stream-layout";
import type { GraphSize } from "@/features/expertise/ui/use-graph-size";

export interface StreamScene {
  readonly camera: StreamCamera;
  readonly spotOf: (mark: PlacedContribution) => Spot | null;
  /** The names there is room for, as the camera stands. */
  readonly labels: PlacedLabel[];
}

/** One camera for the drawing and for all that has to agree with it: the buttons, the pointer and the names. */
export function useStreamScene(
  marks: PlacedContribution[],
  groups: readonly DrawnGroup[],
  size: GraphSize,
  at: Readonly<{ zoom: number; pan: Pan }>,
): StreamScene {
  const { zoom, pan } = at;
  const camera = useMemo(() => ({ zoom, pan }), [zoom, pan]);
  const spotOf = useMemo(
    () => streamSpotOf(marks, size, camera),
    [marks, size, camera],
  );
  const names = useMemo(
    () =>
      streamLabels(
        stack(buildStream(marks, binsFor(size.width)), size),
        groups,
        size,
      ),
    [marks, groups, size],
  );
  return {
    camera,
    spotOf,
    labels: placeLabels(names, streamPointOf(size, camera), size),
  };
}

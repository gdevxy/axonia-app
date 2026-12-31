import { useMemo, useState } from "react";

import type { TopicMap } from "@/features/expertise/domain/expertise";
import {
  buildReading,
  type Reading,
  type ReadingId,
} from "@/features/expertise/ui/expertise-readings";
import {
  type BallGraph,
  ballGraphOf,
} from "@/features/expertise/ui/map/ball-graph";
import type { Attention } from "@/features/expertise/ui/map/ball-light";
import { attentionTo, tagsOf } from "@/features/expertise/ui/map/map-choice";
import type { TermSearch } from "@/features/expertise/ui/map/use-map-search";
import {
  type DrawnGroup,
  groupsFor,
} from "@/features/expertise/ui/named-area-grouping";
import { useNow } from "@/lib/use-wake-at";

type Shown = ReadingId | "everything";

export interface MapPick {
  readonly groups: DrawnGroup[];
  readonly graph: BallGraph;
  readonly shown: Shown;
  readonly show: (next: Shown) => void;
  readonly reading: Reading | null;
  readonly chosen: string | null;
  /** Its place in the graph; -1 for none. */
  readonly chosenPlace: number;
  readonly choose: (knot: string | null) => void;
  /** The tags the picture is about; null for all of them. */
  readonly pointedOut: ReadonlySet<string> | null;
  readonly attention: Attention;
}

/** What is picked out of the map: a term comes before a chosen knot, and that before a reading. */
export function useMapPick(
  { topics, links, namedAreas }: TopicMap,
  { tags, clear }: Pick<TermSearch, "tags" | "clear">,
): MapPick {
  const [shown, setShown] = useState<Shown>("everything");
  const [picked, setPicked] = useState<string | null>(null);
  const now = useNow();
  const groups = useMemo(
    () => groupsFor(topics, links, namedAreas),
    [topics, links, namedAreas],
  );
  const graph = useMemo(
    () => ballGraphOf(topics, links, groups),
    [topics, links, groups],
  );
  const chosenPlace = graph.knots.findIndex(({ id }) => id === picked);
  // A tag merged or a subject renamed since it was picked is no longer there to say anything about.
  const chosen = chosenPlace === -1 ? null : picked;
  const reading = useMemo(
    () => (shown === "everything" ? null : buildReading(shown, topics, now)),
    [shown, topics, now],
  );
  const pointedOut = useMemo(() => {
    if (tags !== null) return tags;
    if (chosen !== null) return new Set(tagsOf(chosen, groups));
    return reading === null || reading.rows.length === 0
      ? null
      : new Set(reading.rows.map(({ tag }) => tag));
  }, [tags, chosen, groups, reading]);
  const attention = useMemo(
    () =>
      tags === null && chosenPlace !== -1
        ? ({ on: "knot", place: chosenPlace } as const)
        : attentionTo(graph, pointedOut),
    [tags, chosenPlace, graph, pointedOut],
  );
  const choose = (knot: string | null) => {
    clear();
    setPicked(knot);
  };
  const show = (next: Shown) => {
    choose(null);
    setShown(next);
  };
  return {
    groups,
    graph,
    shown,
    show,
    reading,
    chosen,
    chosenPlace,
    choose,
    pointedOut,
    attention,
  };
}

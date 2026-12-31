import {
  lazy,
  type PointerEvent,
  Suspense,
  useCallback,
  useMemo,
  useRef,
  useState,
} from "react";

import { strandHex } from "@/components/nerve/spectrum";
import type {
  MapContributions,
  TopicNode,
} from "@/features/expertise/domain/expertise";
import {
  authorOf,
  labelsFor,
} from "@/features/expertise/ui/contribution-labels";
import {
  nearestMark,
  reachFor,
} from "@/features/expertise/ui/contribution-picking";
import {
  placeContributions,
  type PlacedContribution,
} from "@/features/expertise/ui/contribution-placement";
import { ContributionOverlay } from "@/features/expertise/ui/ContributionOverlay";
import { ContributionStrip } from "@/features/expertise/ui/ContributionStrip";
import type { TermSearch } from "@/features/expertise/ui/map/use-map-search";
import { useStreamPan } from "@/features/expertise/ui/map/use-stream-pan";
import { useStreamScene } from "@/features/expertise/ui/map/use-stream-scene";
import { withSearch } from "@/features/expertise/ui/map-highlight";
import { MapLabelLayer } from "@/features/expertise/ui/MapLabelLayer";
import { markPxFor } from "@/features/expertise/ui/mark-size";
import type { DrawnGroup } from "@/features/expertise/ui/named-area-grouping";
import { useDrawnHighlight } from "@/features/expertise/ui/use-drawn-highlight";
import {
  type GraphSize,
  useGraphSize,
} from "@/features/expertise/ui/use-graph-size";
import { cn } from "@/lib/cn";
import { useIsDarkTheme } from "@/theme/use-is-dark-theme";

/** three.js is large, and only this picture needs it. */
const StreamCanvas = lazy(() =>
  import("@/features/expertise/ui/StreamCanvas").then((m) => ({
    default: m.StreamCanvas,
  })),
);

const QUIET_BAND = "#8b7fa8";

interface Props {
  topics: readonly TopicNode[];
  groups: readonly DrawnGroup[];
  contributions: MapContributions | undefined;
  highlight: ReadonlySet<string> | null;
  search: TermSearch;
  zoom: number;
  onZoomBy: (factor: number) => void;
}

/** Everything held and shared, as bands of its subjects from the first day to the last. */
export function OverTime(props: Readonly<Props>) {
  const box = useRef<HTMLDivElement>(null);
  const size = useGraphSize(box);
  const { topics, groups, contributions } = props;
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const items = useMemo(() => contributions?.items ?? [], [contributions]);
  const people = useMemo(
    () => new Map((contributions?.people ?? []).map((p) => [p.userId, p])),
    [contributions],
  );
  const marks = useMemo(
    () => placeContributions(items, topics, groups),
    [items, topics, groups],
  );
  const labels = useMemo(() => labelsFor(items, people), [items, people]);
  const selected = items.find((c) => c.signalId === selectedId) ?? null;
  return (
    <div className="flex h-full flex-col gap-3">
      <div ref={box} className="relative min-h-0 flex-1">
        {size !== null && (
          <Stream
            {...props}
            size={size}
            marks={marks}
            labels={labels}
            selectedId={selectedId}
            onSelect={setSelectedId}
          />
        )}
      </div>
      {contributions?.truncated === true && (
        <p className="text-muted-foreground text-sm">
          Showing the most recent 5,000 contributions
        </p>
      )}
      <ContributionStrip
        contribution={selected}
        author={authorOf(selected, people)}
      />
    </div>
  );
}

function Stream({
  groups,
  highlight,
  search,
  zoom,
  onZoomBy,
  size,
  marks,
  labels,
  selectedId,
  onSelect,
}: Readonly<
  Props & {
    size: GraphSize;
    marks: PlacedContribution[];
    labels: ReadonlyMap<number, string>;
    selectedId: number | null;
    onSelect: (signalId: number | null) => void;
  }
>) {
  const dark = useIsDarkTheme();
  const { pan, handlers } = useStreamPan({
    size,
    zoom,
    onZoomBy,
    onTap: (event) => onSelect(markUnder(event)),
  });
  const scene = useStreamScene(marks, groups, size, { zoom, pan });
  const { found, settled } = search;
  const lit = useMemo(() => withSearch(highlight, found), [highlight, found]);
  const drawn = useDrawnHighlight({ lit, settled, found });
  const colourOf = useCallback(
    (slot: number) => {
      const strand = groups[slot]?.strand ?? null;
      return strand === null
        ? QUIET_BAND
        : strandHex(strand.index, strand.count, dark);
    },
    [groups, dark],
  );

  function markUnder(event: PointerEvent<HTMLElement>): number | null {
    const box = event.currentTarget.getBoundingClientRect();
    const hit = nearestMark({
      marks,
      spotOf: scene.spotOf,
      size,
      at: { x: event.clientX - box.left, y: event.clientY - box.top },
      reach: reachFor(markPxFor(size, zoom)),
    });
    return hit?.signalId ?? null;
  }

  return (
    <div
      data-testid="map-picture"
      className={cn(
        "absolute inset-0 cursor-grab active:cursor-grabbing",
        zoom > 1 ? "touch-none" : "touch-pan-y",
      )}
      {...handlers}
      onPointerMove={(event) => {
        handlers.onPointerMove(event);
        event.currentTarget.style.cursor =
          event.buttons === 0 && markUnder(event) !== null ? "pointer" : "";
      }}
    >
      <Suspense fallback={null}>
        <StreamCanvas
          marks={marks}
          size={size}
          camera={scene.camera}
          drawn={drawn}
          chosen={selectedId}
          colourOf={colourOf}
        />
      </Suspense>
      <MapLabelLayer labels={scene.labels} highlight={drawn.highlight.tags} />
      <ContributionOverlay
        spotOf={scene.spotOf}
        size={size}
        marks={marks}
        labels={labels}
        selectedId={selectedId}
        onSelect={onSelect}
      />
    </div>
  );
}

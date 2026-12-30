import {
  isNarrow,
  project,
  type Projection,
  strandY,
} from "@/components/nerve/camera";
import type { Weave } from "@/components/nerve/nerve-data";

/** Just past the last column, where every strand has long left the root. */
const END_OF_STRANDS = 104;
const FAR_ALONG = Number.MAX_SAFE_INTEGER;
const EDGE = 12;
/** Ends a name's text where the bar above it ends. */
const END_EDGE = 20;
const LEAST_WIDTH = 240;

/** More names than this keep to one line each, so the column still fits the window. */
const ROOMY = 9;

export interface LabelColumn {
  /** The one left edge every name keeps, however long it is. */
  readonly x: number;
  /** The room a name has before the window ends. */
  readonly width: number;
  /** The height each strand ends at, in the strands' order. */
  readonly ends: readonly number[];
}

/** Where the names stand: past the strands' ends in a wide window, over their start in a narrow one. */
export function labelColumn(
  projection: Projection,
  weave: Weave,
  count: number,
): LabelColumn {
  const { viewport } = projection;
  const ends = Array.from({ length: count }, (_, strand) =>
    project(
      projection,
      END_OF_STRANDS,
      strandY(weave, viewport, strand, FAR_ALONG),
    ),
  );
  const narrow = isNarrow(viewport);
  const right = viewport.width - (narrow ? EDGE : END_EDGE);
  const x = narrow
    ? EDGE
    : Math.max(
        EDGE,
        Math.min(right - LEAST_WIDTH, ...ends.map((end) => end.x)),
      );
  return { x, width: right - x, ends: ends.map(({ y }) => y) };
}

export const LABEL_ROOM = "max-w-(--label-room)";

/** Gives the names their room, then measures them in it. */
export function measureLabels(
  list: HTMLElement,
  { width }: LabelColumn,
): number[] {
  const room = `${String(Math.floor(width))}px`;
  if (list.style.getPropertyValue("--label-room") !== room) {
    list.style.setProperty("--label-room", room);
  }
  return [...list.children].map((item) => (item as HTMLElement).offsetHeight);
}

/** A long name takes a second line, then ends in an ellipsis. */
export function nameLines(count: number): string {
  return count > ROOMY ? "line-clamp-1 break-all" : "line-clamp-2";
}

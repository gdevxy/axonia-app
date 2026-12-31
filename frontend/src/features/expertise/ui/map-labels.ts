import {
  type DrawnGroup,
  groupNames,
} from "@/features/expertise/ui/named-area-grouping";
import { type Stacked, xOf } from "@/features/expertise/ui/stream-layout";
import type { GraphSize } from "@/features/expertise/ui/use-graph-size";

/**
 * A place a name would accept, and what it would be standing on there. The tags are what a reading lights the name
 * by, so a name is bright exactly when the ground under it is: a headline left white over a region a reading has
 * set aside points the reader at the one region the reading is not about.
 */
export interface LabelSeat {
  x: number;
  y: number;
  tags: string[];
}

/**
 * A name the drawing carries. Colour alone says a region exists; it cannot say what the region is about, and a reader
 * looking at five teals with no word on them is being asked to take the picture on trust.
 */
export interface MapLabel {
  key: string;
  text: string;
  kind: DrawnGroup["kind"] | "area";
  /** How much practice stands behind the name: names that cannot both fit are decided on it. */
  weight: number;
  /**
   * Where the name would stand, best first: it takes the next seat when one is taken or out of the frame.
   */
  at: readonly LabelSeat[];
}

/** A band thinner than this has no room to hold a word, and a name floating over it names nothing a reader can see. */
const MIN_BAND_PX = 11;

/**
 * A neighbourhood of one is its own area, and its headline would only repeat the name under it. A named area of one
 * is headlined all the same: its name is what a person called it, not the area's own.
 */
function minimumOf(group: DrawnGroup): number {
  return group.kind === "named" ? 1 : 2;
}

function headlineKey(group: DrawnGroup): string {
  return `${group.kind === "named" ? "named" : "around"}:${group.anchor}`;
}

/** Named first, since a person wrote them. */
const RANK: Record<MapLabel["kind"], number> = {
  named: 0,
  neighbourhood: 1,
  area: 2,
};

/**
 * Headlines own the space, then the busiest area: the mockup's rule, and the only one that survives a dense map. A
 * named headline takes its seat before any detected one.
 */
function byRank(labels: MapLabel[]): MapLabel[] {
  const rank = (label: MapLabel) => RANK[label.kind];
  return [...labels].sort(
    (a, b) =>
      rank(a) - rank(b) || b.weight - a.weight || a.key.localeCompare(b.key),
  );
}

interface Seat {
  bin: number;
  thickness: number;
  middle: number;
}

/**
 * Where a set of bands has room to hold a word, thickest first. The thickest point alone is often a history's newest
 * edge, where a name centred on it runs out of the box, so the next thickest stands behind it.
 */
function seatsOf(bands: Stacked[]): Seat[] {
  const seats: Seat[] = [];
  for (let bin = 0; bin < (bands[0]?.lower.length ?? 0); bin++) {
    const lower = Math.min(...bands.map((band) => band.lower[bin]!));
    const upper = Math.max(...bands.map((band) => band.upper[bin]!));
    if (upper - lower >= MIN_BAND_PX) {
      seats.push({
        bin,
        thickness: upper - lower,
        middle: (lower + upper) / 2,
      });
    }
  }
  return seats.sort((a, b) => b.thickness - a.thickness || a.bin - b.bin);
}

/** One name over a run of bands, or none when they have no room between them to hold a word. */
function seated(
  bands: Stacked[],
  bins: number,
  size: GraphSize,
  named: Omit<MapLabel, "weight" | "at">,
): MapLabel[] {
  const seats = seatsOf(bands);
  if (seats.length === 0) return [];
  const tags = bands.map((band) => band.tag);
  return [
    {
      ...named,
      weight: seats[0]!.thickness,
      at: seats.map(({ bin, middle }) => ({
        x: xOf(bin, bins, size),
        y: middle,
        tags,
      })),
    },
  ];
}

/** The names the stream carries. Neighbours are stacked together, so a headline spans a contiguous run of bands. */
export function streamLabels(
  stacked: Stacked[],
  groups: readonly DrawnGroup[],
  size: GraphSize,
): MapLabel[] {
  const bins = stacked[0]?.lower.length ?? 0;

  const areas = stacked.flatMap((band) =>
    seated([band], bins, size, {
      key: `area:${band.tag}`,
      text: band.tag,
      kind: "area",
    }),
  );
  const headlines = [...new Set(stacked.map((band) => band.slot))].flatMap(
    (slot) => {
      const group = groups[slot];
      const bands = stacked.filter((band) => band.slot === slot);
      if (group === undefined || bands.length < minimumOf(group)) return [];
      return seated(bands, bins, size, {
        key: headlineKey(group),
        text: groupNames(group).short,
        kind: group.kind,
      });
    },
  );

  return byRank([...headlines, ...areas]);
}

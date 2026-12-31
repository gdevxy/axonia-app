import { around, type BallGraph } from "@/features/expertise/ui/map/ball-graph";

const TONES = { back: 0.14, plain: 1, lit: 1.55 } as const;
/** Threads light each other up where they cross, so past this many each gives a little less. */
const CALM_FIBRES = 900;
const CALMS_BY = 0.62;
const STEP = 0.14;
const SETTLED = 0.004;

/** What the picture is about: one knot and its neighbours, a set of knots, or everything. */
export type Attention =
  | { readonly on: "everything" }
  | { readonly on: "knot"; readonly place: number }
  | { readonly on: "set"; readonly places: ReadonlySet<number> };

export const EVERYTHING: Attention = { on: "everything" };

export function litKnots(
  graph: BallGraph,
  attention: Attention,
): ReadonlySet<number> | null {
  if (attention.on === "everything") return null;
  return attention.on === "knot"
    ? around(graph, attention.place)
    : attention.places;
}

function calmOf(ties: BallGraph["ties"]): number {
  const drawn = ties.reduce((sum, { fibres }) => sum + fibres, 0);
  return Math.min(1, (CALM_FIBRES / Math.max(1, drawn)) ** CALMS_BY);
}

/** How strong each tie shows. */
export function tieTones({ ties }: BallGraph, attention: Attention): number[] {
  const calm = calmOf(ties);
  if (attention.on === "everything") return ties.map(() => TONES.plain * calm);
  const lit =
    attention.on === "knot"
      ? ({ from, to }: { from: number; to: number }) =>
          from === attention.place || to === attention.place
      : ({ from, to }: { from: number; to: number }) =>
          attention.places.has(from) && attention.places.has(to);
  return ties.map((tie) => (lit(tie) ? TONES.lit : TONES.back * calm));
}

/** Carries every fibre's strength a step on, and tells whether any still moves. */
export function easeTones(
  tones: Float32Array,
  wanted: readonly number[],
  atOnce: boolean,
): boolean {
  let moves = false;
  wanted.forEach((value, place) => {
    const rest = value - tones[place]!;
    const there = atOnce || Math.abs(rest) < SETTLED;
    tones[place] = there ? value : tones[place]! + rest * STEP;
    moves ||= !there;
  });
  return moves;
}

/** The threads round the ball step back with the rest, but never go. */
export function fibreTones(
  tieOf: readonly (number | null)[],
  ties: readonly number[],
  attention: Attention,
): number[] {
  const wrapped = attention.on === "everything" ? TONES.plain : 0.45;
  return tieOf.map((tie) => (tie === null ? wrapped : ties[tie]!));
}

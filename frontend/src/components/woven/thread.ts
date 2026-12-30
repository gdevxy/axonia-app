import type { Rgb } from "@/components/nerve/spectrum";

type Side = "left" | "right" | "top" | "bottom";

/** Where a thread holds: at a knot's side, at the window's left edge, or nowhere. */
type Anchor =
  | { readonly knot: string; readonly side: Side }
  /** The window's left edge, `place` counting the threads that enter there from the top. */
  | { readonly edge: "left"; readonly place: number }
  /** An end that frays into nothing, so many pixels on. */
  | { readonly loose: number };

export interface Thread {
  readonly id: string;
  readonly from: Exclude<Anchor, { loose: number }>;
  readonly to: Anchor;
  readonly rgb: Rgb;
  readonly fibres: number;
  /** How far its fibres part between its ends, in pixels. */
  readonly spread?: number;
  /** Stands out or steps back beside the others, for as long as somebody points at something. */
  readonly tone?: "lit" | "quiet";
}

/** A spot on the field, with the way a thread leaves it. */
export interface Hold {
  readonly x: number;
  readonly y: number;
  readonly dx: number;
  readonly dy: number;
}

export interface Box {
  readonly left: number;
  readonly top: number;
  readonly width: number;
  readonly height: number;
}

export interface Curve {
  /** Two ends and the two points that bend the way between them: x, y, four times. */
  readonly points: readonly [
    number,
    number,
    number,
    number,
    number,
    number,
    number,
    number,
  ];
  /** Half the width of the bundle at its start and at its end. */
  readonly ends: readonly [number, number];
}

const SIDES: Record<Side, readonly [number, number]> = {
  left: [-1, 0],
  right: [1, 0],
  top: [0, -1],
  bottom: [0, 1],
};

const TIED = 3;
const FRAYED = 26;
const EDGE_WIDTH = 22;
const EDGE_TOP = 24;
const EDGE_STEP = 5;
const EDGE_REACH = 90;
/** Where the margin is narrow the threads part beyond the window, so they come in already apart. */
const EDGE_ROOM = 240;
const LONGEST_BEND = 120;
const BEND = 0.45;

export function holdAt(box: Box, side: Side): Hold {
  const [dx, dy] = SIDES[side];
  return {
    x: box.left + (box.width * (1 + dx)) / 2,
    y: box.top + (box.height * (1 + dy)) / 2,
    dx,
    dy,
  };
}

function bendBetween(from: Hold, to: Hold): number {
  const along = Math.abs(from.dx) > 0 ? to.x - from.x : to.y - from.y;
  return Math.min(LONGEST_BEND, Math.abs(along) * BEND);
}

export function curveBetween(from: Hold, to: Hold): Curve {
  const bend = bendBetween(from, to);
  return {
    points: [
      from.x,
      from.y,
      from.x + from.dx * bend,
      from.y + from.dy * bend,
      to.x + to.dx * bend,
      to.y + to.dy * bend,
      to.x,
      to.y,
    ],
    ends: [TIED, TIED],
  };
}

/** The way in from the window's left edge, where every thread of the field runs as one trunk. */
export function curveFromEdge(edge: number, place: number, to: Hold): Curve {
  const top = EDGE_TOP + place * EDGE_STEP;
  const turn = to.x - EDGE_REACH;
  return {
    points: [
      Math.min(edge, turn - EDGE_ROOM),
      top,
      turn,
      top,
      turn,
      to.y,
      to.x,
      to.y,
    ],
    ends: [EDGE_WIDTH, TIED],
  };
}

export function curveIntoNothing(from: Hold, length: number): Curve {
  const end = curveBetween(from, {
    x: from.x + from.dx * length,
    y: from.y + from.dy * length,
    dx: -from.dx,
    dy: -from.dy,
  });
  return { ...end, ends: [TIED, FRAYED] };
}

/** One fibre's own way of swaying, drawn once. */
export interface Fibre {
  readonly place: number;
  readonly pace: number;
  readonly light: number;
}

export function fibresOf(count: number, random: () => number): Fibre[] {
  return Array.from({ length: count }, () => ({
    place: random(),
    pace: random(),
    light: 0.55 + 0.45 * random(),
  }));
}

/** Where a fibre is at `at`, from 0 to 1 along its thread, `time` seconds in. */
export function pointOn(
  { points, ends }: Curve,
  spread: number,
  { place, pace }: Fibre,
  [at, time]: readonly [number, number],
): readonly [number, number] {
  const [ax, ay, bx, by, cx, cy, dx, dy] = points;
  const left = 1 - at;
  const a = left * left * left;
  const b = 3 * left * left * at;
  const c = 3 * left * at * at;
  const d = at * at * at;
  const alongX =
    left * left * (bx - ax) + 2 * left * at * (cx - bx) + at * at * (dx - cx);
  const alongY =
    left * left * (by - ay) + 2 * left * at * (cy - by) + at * at * (dy - cy);
  const length = Math.hypot(alongX, alongY) || 1;
  const width = ends[0] * left + ends[1] * at + spread * Math.sin(Math.PI * at);
  const sway =
    (place * 2 - 1) * 0.55 +
    0.5 *
      Math.sin(
        at * (3 + pace * 5) + place * Math.PI * 2 + time * (0.25 + pace * 0.35),
      );
  const off = (width * sway) / length;
  return [
    a * ax + b * bx + c * cx + d * dx - alongY * off,
    a * ay + b * by + c * cy + d * dy + alongX * off,
  ];
}

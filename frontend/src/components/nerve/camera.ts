import { FOCAL } from "@/components/nerve/focal";
import type { Weave } from "@/components/nerve/nerve-data";
import { ringBeside, ringInRoom } from "@/components/nerve/ring-pose";
import { COLUMN_STEP } from "@/components/nerve/shaders";

/** The band of the window the picture has to itself, in CSS pixels from its top. */
export interface Room {
  readonly top: number;
  readonly bottom: number;
}

export type NerveView =
  | { readonly kind: "ring"; readonly room?: Room }
  | { readonly kind: "near"; readonly column: number }
  | { readonly kind: "whole"; readonly room?: Room }
  | { readonly kind: "strand"; readonly strand: number }
  | { readonly kind: "loose" }
  | { readonly kind: "hint" };

export interface Viewport {
  readonly width: number;
  readonly height: number;
}

/** Every number the picture depends on. Each one glides to its target, so a change of view is a move. */
export interface Pose {
  focusX: number;
  eyeX: number;
  eyeY: number;
  eyeZ: number;
  targetY: number;
  shiftX: number;
  shiftY: number;
  loose: number;
  ring: number;
  fan: number;
  selected: number;
  range: number;
  power: number;
  width: number;
  gain: number;
  aperture: number;
  /** The place along the nerve the strands have grown to. */
  grown: number;
  /** How far the ring tilts while it turns. */
  tilt: number;
}

const NARROW = 768;
const FULLY_GROWN = 9000;

export const isNarrow = (viewport: Viewport) => viewport.width < NARROW;

function smooth(from: number, to: number, value: number): number {
  const t = Math.max(0, Math.min(1, (value - from) / (to - from)));
  return t * t * (3 - 2 * t);
}

export function laneOf(weave: Weave, viewport: Viewport): number {
  return weave.lane * (isNarrow(viewport) ? 2.35 : 1);
}

/** The height a strand runs at when the whole nerve is in view. */
export function strandY(
  weave: Weave,
  viewport: Viewport,
  strand: number,
  x: number,
): number {
  const birth = (weave.births[strand] ?? 0) * COLUMN_STEP * weave.spread;
  return (
    ((weave.strandCount - 1) / 2 - strand) *
    laneOf(weave, viewport) *
    smooth(birth - 1, birth + 9, x)
  );
}

function nearPose(column: number, narrow: boolean): Pose {
  return {
    focusX: column * COLUMN_STEP,
    eyeX: -1.9,
    eyeY: 1.3,
    eyeZ: narrow ? 11 : 6.8,
    targetY: 0,
    shiftX: narrow ? 0 : 0.38,
    shiftY: narrow ? 0.42 : 0.06,
    loose: 0,
    ring: 0,
    fan: 0,
    selected: 0,
    range: 30,
    power: 1.7,
    width: 0.0105,
    gain: narrow ? 0.15 : 0.17,
    aperture: 1.5,
    grown: FULLY_GROWN,
    tilt: 1,
  };
}

function wholePose(weave: Weave, viewport: Viewport): Pose {
  const narrow = isNarrow(viewport);
  const aspect = viewport.width / viewport.height;
  return {
    ...nearPose(0, narrow),
    focusX: (narrow ? 51 : 69) / weave.spread,
    eyeX: narrow ? 0 : -9,
    eyeY: narrow ? 0 : 7,
    eyeZ: narrow ? 100 / (0.63 * aspect) : Math.max(128, 232 / aspect),
    shiftX: 0,
    shiftY: narrow ? -0.1 : -0.14,
    fan: 1,
    range: 78 / weave.spread,
    power: 1.02,
    width: narrow ? 0.2 : 0.085,
    gain: weave.strandCount < 6 ? 0.22 : 0.32,
    aperture: 0.2,
  };
}

/** The end of the strands, seen from the point the whole nerve is centred on. */
const REACH = { narrow: 49, wide: 31 };

/** Steps back until every strand fits the room, and keeps their ends where the names stand. */
function poseInRoom(weave: Weave, viewport: Viewport, room: Room): Pose {
  const pose = wholePose(weave, viewport);
  const height = Math.max(1, room.bottom - room.top);
  const span = laneOf(weave, viewport) * weave.strandCount;
  const eyeZ = Math.max(
    pose.eyeZ,
    (viewport.height * FOCAL * span) / (2 * height),
  );
  const reach = isNarrow(viewport) ? REACH.narrow : REACH.wide;
  const across = (FOCAL * viewport.height * reach) / viewport.width;
  return {
    ...pose,
    eyeZ,
    shiftX: across * (1 / pose.eyeZ - 1 / eyeZ),
    shiftY: 1 - (room.top + room.bottom) / viewport.height,
  };
}

function ringPose(viewport: Viewport, room: Room | undefined): Partial<Pose> {
  if (room !== undefined) return ringInRoom(viewport, room);
  return isNarrow(viewport) ? {} : ringBeside(viewport);
}

function strandPose(weave: Weave, viewport: Viewport, strand: number): Pose {
  const narrow = isNarrow(viewport);
  const whole = wholePose(weave, viewport);
  const y = strandY(weave, viewport, strand, 60);
  return {
    ...whole,
    focusX: 50 / weave.spread,
    targetY: y,
    eyeY: y + 6,
    eyeZ: whole.eyeZ * (narrow ? 0.8 : 0.62),
    selected: 1,
    shiftY: narrow ? 0.2 : 0.3,
    gain: 0.34,
    width: 0.05,
  };
}

const RESTING: Record<
  "ring" | "loose" | "hint",
  Readonly<{ narrow: Partial<Pose>; wide: Partial<Pose>; both: Partial<Pose> }>
> = {
  ring: {
    narrow: { eyeZ: 12.3 },
    wide: {},
    both: {
      ring: 1,
      eyeX: 0,
      eyeY: 0.4,
      width: 0.0095,
      aperture: 0.7,
      gain: 0.085,
      power: 1,
    },
  },
  loose: {
    narrow: { eyeZ: 14 },
    wide: { eyeZ: 9 },
    both: { loose: 1, gain: 0.14 },
  },
  hint: {
    narrow: { eyeZ: 15, shiftY: 0.9 },
    wide: { eyeZ: 13, shiftY: 0.95 },
    both: { eyeX: -6, shiftX: 0.1, gain: 0.045, aperture: 1 },
  },
};

export function poseFor(
  view: NerveView,
  weave: Weave,
  viewport: Viewport,
): Pose {
  const narrow = isNarrow(viewport);
  switch (view.kind) {
    case "near":
      return nearPose(view.column, narrow);
    case "whole":
      return view.room === undefined
        ? wholePose(weave, viewport)
        : poseInRoom(weave, viewport, view.room);
    case "strand":
      return strandPose(weave, viewport, view.strand);
    default: {
      const resting = RESTING[view.kind];
      return {
        ...nearPose(weave.now, narrow),
        ...resting.both,
        ...(narrow ? resting.narrow : resting.wide),
        ...(view.kind === "ring" ? ringPose(viewport, view.room) : {}),
      };
    }
  }
}

export function glide(from: Pose, to: Pose, amount: number): Pose {
  const next = { ...from };
  for (const key of Object.keys(to) as Array<keyof Pose>) {
    next[key] = from[key] + (to[key] - from[key]) * amount;
  }
  return next;
}

export function settled(from: Pose, to: Pose): boolean {
  return (Object.keys(to) as Array<keyof Pose>).every(
    (key) => Math.abs(to[key] - from[key]) <= 1e-3 * (1 + Math.abs(to[key])),
  );
}

type Vector = readonly [number, number, number];
const minus = (a: Vector, b: Vector): Vector => [
  a[0] - b[0],
  a[1] - b[1],
  a[2] - b[2],
];
const dot = (a: Vector, b: Vector) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
const cross = (a: Vector, b: Vector): Vector => [
  a[1] * b[2] - a[2] * b[1],
  a[2] * b[0] - a[0] * b[2],
  a[0] * b[1] - a[1] * b[0],
];
function unit(a: Vector): Vector {
  const length = Math.hypot(...a) || 1;
  return [a[0] / length, a[1] / length, a[2] / length];
}

/** Column-major view-projection of an eye looking at a target, with the depth row left to the shader. */
export function viewProjection(
  eye: Vector,
  target: Vector,
  aspect: number,
): Float32Array {
  const back = unit(minus(eye, target));
  const right = unit(cross([0, 1, 0], back));
  const up = cross(back, right);
  const across = FOCAL / aspect;
  const matrix = new Float32Array(16);
  for (const axis of [0, 1, 2] as const) {
    matrix[axis * 4] = across * right[axis];
    matrix[axis * 4 + 1] = FOCAL * up[axis];
    matrix[axis * 4 + 3] = -back[axis];
  }
  matrix[12] = across * -dot(right, eye);
  matrix[13] = FOCAL * -dot(up, eye);
  matrix[15] = dot(back, eye);
  return matrix;
}

export interface Projection {
  readonly matrix: Float32Array;
  readonly pose: Pose;
  readonly viewport: Viewport;
}

/** Where a point of the nerve lands on the page, in CSS pixels. */
export function project(
  { matrix, pose, viewport }: Projection,
  x: number,
  y: number,
): { x: number; y: number } {
  const row = (r: number) =>
    (matrix[r] ?? 0) * x + (matrix[4 + r] ?? 0) * y + (matrix[12 + r] ?? 0);
  const w = row(3) || 1;
  return {
    x: ((row(0) / w + pose.shiftX) * 0.5 + 0.5) * viewport.width,
    y: (0.5 - (row(1) / w + pose.shiftY) * 0.5) * viewport.height,
  };
}

/** How much the columns are stretched at this moment of a move between near and whole. */
export function stretchOf(pose: Pose, weave: Weave): number {
  return 1 + (weave.spread - 1) * pose.fan;
}

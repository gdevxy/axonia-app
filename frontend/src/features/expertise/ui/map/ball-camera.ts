import type { Place, Vec3 } from "@/features/expertise/ui/map/ball-layout";

export interface Aim {
  /** How far the ball has turned, in radians. */
  readonly yaw: number;
  readonly pitch: number;
  /** One for the ball, zero for the plane, and between them while one becomes the other. */
  readonly round: number;
  readonly zoom: number;
  /** How far the picture is carried from the middle, in pixels of the picture before it is zoomed. */
  readonly panX: number;
  readonly panY: number;
}

export type Pan = Pick<Aim, "panX" | "panY">;

export const RESTING: Aim = {
  yaw: 0.25,
  pitch: 0.16,
  round: 1,
  zoom: 1,
  panX: 0,
  panY: 0,
};

export interface Box {
  readonly width: number;
  readonly height: number;
  /** What a panel covers of it on the right. */
  readonly covered: number;
}

/** What turns a place into a spot on screen; the shader reads the very same numbers. */
export interface Lens {
  readonly centreX: number;
  readonly centreY: number;
  readonly radius: number;
  readonly halfWidth: number;
  readonly halfHeight: number;
  readonly turn: readonly [number, number, number, number];
  readonly round: number;
}

export interface Spot {
  readonly x: number;
  readonly y: number;
  /** One right in front, minus one at the back. */
  readonly depth: number;
}

export const STEEPEST = 1.25;
export const PERSPECTIVE = 0.22;
export const FLAT_DEPTH = 0.6;
const RADIUS_SHARE = 0.37;
const NAME_ROOM = { x: 96, y: 40 } as const;

export function lensOf(aim: Aim, { width, height, covered }: Box): Lens {
  const open = width - covered;
  return {
    centreX: open / 2 + aim.panX * aim.zoom,
    centreY: height / 2 + aim.panY * aim.zoom,
    radius: Math.min(open, height) * RADIUS_SHARE * aim.zoom,
    halfWidth: Math.max(open / 4, open / 2 - NAME_ROOM.x) * aim.zoom,
    halfHeight: Math.max(height / 4, height / 2 - NAME_ROOM.y) * aim.zoom,
    turn: [
      Math.cos(aim.yaw),
      Math.sin(aim.yaw),
      Math.cos(aim.pitch),
      Math.sin(aim.pitch),
    ],
    round: aim.round,
  };
}

function turned(
  [x, y, z]: Vec3,
  [cosYaw, sinYaw, cosPitch, sinPitch]: Lens["turn"],
): Vec3 {
  const across = x * cosYaw + z * sinYaw;
  const deep = z * cosYaw - x * sinYaw;
  return [
    across,
    y * cosPitch - deep * sinPitch,
    y * sinPitch + deep * cosPitch,
  ];
}

const mix = (from: number, to: number, share: number) =>
  from + (to - from) * share;

export function spotOf({ ball, flat }: Place, lens: Lens): Spot {
  const [x, y, z] = turned(ball, lens.turn);
  const near = lens.radius / (1 - z * PERSPECTIVE);
  return {
    x: lens.centreX + mix(flat[0] * lens.halfWidth, x * near, lens.round),
    y: lens.centreY + mix(flat[1] * lens.halfHeight, -y * near, lens.round),
    depth: mix(FLAT_DEPTH, z, lens.round),
  };
}

/** The turn that brings a place to the front, by the shorter way round from where the ball stands. */
export function turnTo(
  [x, y, z]: Vec3,
  yaw: number,
): { yaw: number; pitch: number } {
  const wanted = Math.atan2(-x, z);
  const full = 2 * Math.PI;
  const rest = (((wanted - yaw) % full) + full) % full;
  return {
    yaw: yaw + (rest > Math.PI ? rest - full : rest),
    pitch: Math.max(
      -STEEPEST,
      Math.min(STEEPEST, Math.atan2(y, Math.hypot(x, z)) * 0.8),
    ),
  };
}

/** What carries the plane until a place on it is in the middle. */
export function panTo([x, y]: Place["flat"], box: Box): Pan {
  const { halfWidth, halfHeight } = lensOf(RESTING, box);
  return { panX: -x * halfWidth, panY: -y * halfHeight };
}

const within = (value: number, limit: number) =>
  Math.max(-limit, Math.min(limit, value));

/** A plane goes no further than what the zoom pushed out of the frame. */
export function heldInFrame(
  { panX, panY }: Pan,
  { width, height }: Box,
  zoom: number,
): Pan {
  const share = Math.max(0, 1 - 1 / zoom) / 2;
  return {
    panX: within(panX, width * share),
    panY: within(panY, height * share),
  };
}

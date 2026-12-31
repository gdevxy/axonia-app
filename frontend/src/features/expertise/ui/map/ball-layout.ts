import type { BallGraph, Knot } from "@/features/expertise/ui/map/ball-graph";
import { seededRandom, seedOf } from "@/lib/seeded-random";

export type Vec3 = readonly [number, number, number];

/** Where a knot stands on the ball, a unit away from its middle, and on the plane, from -1 to 1 both ways. */
export interface Place {
  readonly ball: Vec3;
  readonly flat: readonly [number, number];
}

type Point = [number, number, number];

/** What the one relaxation does differently on the ball and on the plane. */
interface Ground {
  readonly homeOf: (home: number, homes: number) => Point;
  readonly settle: (point: Point) => void;
  /** Keeps the knots all round, rather than on the side their ties draw them to. */
  readonly balances: boolean;
  /** Keeps two knots this far apart when nothing pulls on them. */
  readonly room: (knots: number) => number;
}

const GOLDEN_ANGLE = Math.PI * (3 - Math.sqrt(5));
const PASSES = 240;
const FEWEST_PASSES = 90;
const CALM_COUNT = 60;
const JITTER = 0.35;
const PULL = { tie: 0.05, home: 0.035 } as const;
/** A knot with more ties than this shares its pull out among them, or a well tied community falls into one heap. */
const FEW_TIES = 6;
const BALANCE = 0.25;
const PUSH = 0.5;
const SUBJECT_ROOM = 1.5;
const EDGE = 0.94;

const BALL: Ground = {
  homeOf: (home, homes) => {
    const y = homes < 2 ? 0 : 0.8 - (1.6 * home) / (homes - 1);
    const around = home * GOLDEN_ANGLE + 0.5;
    const radius = Math.sqrt(1 - y * y);
    return [Math.sin(around) * radius, y, Math.cos(around) * radius];
  },
  settle: (point) => {
    const length = Math.hypot(...point) || 1;
    point[0] /= length;
    point[1] /= length;
    point[2] /= length;
  },
  balances: true,
  room: (knots) => Math.min(0.62, 3.1 / Math.sqrt(knots)),
};

const PLANE: Ground = {
  homeOf: (home, homes) => {
    if (homes < 2) return [0, 0, 0];
    const around = (home / homes) * 2 * Math.PI - Math.PI / 2;
    return [Math.cos(around) * 0.62, Math.sin(around) * 0.6, 0];
  },
  settle: (point) => {
    point[0] = Math.max(-EDGE, Math.min(EDGE, point[0]));
    point[1] = Math.max(-EDGE, Math.min(EDGE, point[1]));
    point[2] = 0;
  },
  balances: false,
  room: (knots) => Math.min(0.5, 1.7 / Math.sqrt(knots)),
};

/** The same graph always lies the same way: what shares people pulls together, and everything keeps its distance. */
export function layOut(graph: BallGraph): Place[] {
  const ball = relax(graph, BALL);
  const flat = filled(relax(graph, PLANE));
  return ball.map((point, place) => ({
    ball: point,
    flat: [flat[place]![0], flat[place]![1]],
  }));
}

/** Spreads the plane's knots over all of it, both ways. */
function filled(points: readonly Point[]): Point[] {
  const spread = ([0, 1] as const).map((axis) => {
    const values = points.map((point) => point[axis]);
    const least = Math.min(...values);
    const most = Math.max(...values);
    return { middle: (least + most) / 2, half: (most - least) / 2 || 1 };
  });
  return points.map(([x, y]) => [
    (x - spread[0]!.middle) / spread[0]!.half,
    (y - spread[1]!.middle) / spread[1]!.half,
    0,
  ]);
}

/** A group's knots start from one home; a tag in no group has one of its own. */
function homesOf(knots: readonly Knot[]): { homeOf: number[]; homes: number } {
  const known = new Map<string, number>();
  const homeOf = knots.map(({ group, id }) => {
    const key = group === null ? id : `group ${group}`;
    const home = known.get(key) ?? known.size;
    known.set(key, home);
    return home;
  });
  return { homeOf, homes: known.size };
}

function tiesPerKnot({ knots, ties }: BallGraph): number[] {
  const held = knots.map(() => 0);
  for (const { from, to } of ties) {
    held[from]! += 1;
    held[to]! += 1;
  }
  return held;
}

function relax(graph: BallGraph, ground: Ground): Point[] {
  const { knots, ties } = graph;
  const held = tiesPerKnot(graph);
  const shareOf = ties.map(
    ({ from, to, fibres }) =>
      (fibres / 9) * Math.min(1, FEW_TIES / Math.max(held[from]!, held[to]!)),
  );
  const { homeOf, homes } = homesOf(knots);
  const middle = homeOf.map((home) => ground.homeOf(home, homes));
  const points = knots.map(({ id }, place) => {
    const random = seededRandom(seedOf(id));
    const home = middle[place]!;
    const point = home.map(
      (value) => value + (random() - 0.5) * JITTER,
    ) as Point;
    ground.settle(point);
    return point;
  });
  const roomOf = knots.map(
    ({ kind }) =>
      ground.room(knots.length) * (kind === "subject" ? SUBJECT_ROOM : 1),
  );
  const passes = Math.max(
    FEWEST_PASSES,
    Math.round(PASSES * Math.min(1, CALM_COUNT / knots.length)),
  );
  for (let pass = 0; pass < passes; pass++) {
    const heat = 1 - pass / passes;
    ties.forEach(({ from, to }, tie) =>
      pull(points[from]!, points[to]!, PULL.tie * heat * shareOf[tie]!),
    );
    points.forEach((point, place) =>
      lean(point, middle[place]!, PULL.home * heat),
    );
    spreadOut(points, roomOf);
    if (ground.balances) balance(points);
    points.forEach(ground.settle);
  }
  return points;
}

function balance(points: readonly Point[]): void {
  for (const axis of [0, 1, 2] as const) {
    const off =
      points.reduce((sum, point) => sum + point[axis], 0) / points.length;
    for (const point of points) point[axis] -= off * BALANCE;
  }
}

function pull(a: Point, b: Point, share: number): void {
  for (const axis of [0, 1, 2] as const) {
    const step = (b[axis] - a[axis]) * share;
    a[axis] += step;
    b[axis] -= step;
  }
}

function lean(point: Point, home: Point, share: number): void {
  for (const axis of [0, 1, 2] as const)
    point[axis] += (home[axis] - point[axis]) * share;
}

function spreadOut(points: readonly Point[], roomOf: readonly number[]): void {
  for (let i = 0; i < points.length; i++) {
    for (let j = i + 1; j < points.length; j++) {
      const a = points[i]!;
      const b = points[j]!;
      const room = (roomOf[i]! + roomOf[j]!) / 2;
      const away: Point = [b[0] - a[0], b[1] - a[1], b[2] - a[2]];
      const distance = Math.hypot(...away) || 0.001;
      if (distance >= room) continue;
      const share = (PUSH * (room - distance)) / distance;
      for (const axis of [0, 1, 2] as const) {
        a[axis] -= away[axis] * share * 0.5;
        b[axis] += away[axis] * share * 0.5;
      }
    }
  }
}

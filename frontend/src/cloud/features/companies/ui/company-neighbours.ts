import type { Field, Point } from "@/components/patterns/ceremony/spark-field";
import {
  type Beat,
  easeOutCubic,
  lerp,
  progress,
} from "@/components/patterns/ceremony/timeline";
import { seededRandom } from "@/lib/seeded-random";

import { between, centreOf, drawGlow, FIBRES, toneOf } from "./company-light";

export const NEIGHBOUR_BEATS = {
  arrive: { start: 0, duration: 0.6 },
  spark: { start: 0.2, duration: 0.9 },
  letGo: { start: 0.9, duration: 0.9 },
  drift: { start: 0.9, duration: 1.7 },
} satisfies Record<string, Beat>;

const NEIGHBOURS = 11;

interface Seed {
  readonly angle: number;
  readonly reach: number;
  readonly bend: number;
  readonly delay: number;
  readonly size: number;
  readonly tone: string;
}

const SEEDS: readonly Seed[] = (() => {
  const random = seededRandom(11);
  return Array.from({ length: NEIGHBOURS }, (_, index) => ({
    angle: ((index + 0.2 + random() * 0.6) / NEIGHBOURS) * Math.PI * 2,
    reach: 0.42 + random() * 0.38,
    bend: (random() - 0.5) * 0.5,
    delay: random() * 0.3,
    size: 3.4 + random() * 2.6,
    tone: toneOf(random()),
  }));
})();

/** Where a ray from the centre of `box` leaves it. */
function edgeOf(box: DOMRect, from: Point, angle: number): Point {
  const along = { x: Math.cos(angle), y: Math.sin(angle) };
  const reachX =
    ((along.x > 0 ? box.right : box.left) - from.x) / (along.x || 1e-6);
  const reachY =
    ((along.y > 0 ? box.bottom : box.top) - from.y) / (along.y || 1e-6);
  const reach = Math.min(reachX, reachY);
  return { x: from.x + along.x * reach, y: from.y + along.y * reach };
}

/** Another community, and the thread that ties it to the one on the card. */
export interface Neighbour {
  readonly knot: Point;
  readonly tie: Point;
  readonly bend: Point;
  readonly alpha: number;
  readonly size: number;
  readonly tone: string;
}

/** What is at the heart of the picture, and the card that will be walled in around it. */
export interface Home {
  readonly community: DOMRect;
  readonly card: DOMRect;
}

/** The public communities around `card`. Each lets go of its thread, then drifts out of sight. */
export function neighboursAt(
  t: number,
  { community, card }: Home,
  field: Field,
): Neighbour[] {
  const centre = centreOf(community);
  const screen = new DOMRect(0, 0, field.width, field.height);
  return SEEDS.flatMap((seed) => {
    const late = (beat: Beat): number =>
      progress({ ...beat, start: beat.start + seed.delay }, t);
    const drift = late(NEIGHBOUR_BEATS.drift);
    if (drift >= 1) return [];
    const wall = edgeOf(card, centre, seed.angle);
    const held = edgeOf(community, centre, seed.angle);
    const edge = edgeOf(screen, centre, seed.angle);
    const away = lerp(seed.reach, 1.3, drift ** 2);
    const knot = between(wall, edge, away);
    const tie = between(
      held,
      knot,
      easeOutCubic(late(NEIGHBOUR_BEATS.letGo)) * 0.82,
    );
    const middle = between(tie, knot, 0.5);
    return [
      {
        knot,
        tie,
        bend: {
          x: middle.x - (knot.y - tie.y) * seed.bend,
          y: middle.y + (knot.x - tie.x) * seed.bend,
        },
        alpha: progress(NEIGHBOUR_BEATS.arrive, t) * (1 - drift ** 1.5),
        size: seed.size,
        tone: seed.tone,
      },
    ];
  });
}

/** A place on the quadratic curve the thread is drawn as. */
function onThread({ knot, tie, bend }: Neighbour, p: number): Point {
  return between(between(tie, bend, p), between(bend, knot, p), p);
}

export function drawNeighbour(
  context: CanvasRenderingContext2D,
  neighbour: Neighbour,
  t: number,
): void {
  const { knot, tie, bend, alpha, size, tone } = neighbour;
  const sparkAt = progress(NEIGHBOUR_BEATS.spark, t);
  context.strokeStyle = tone;
  context.lineWidth = 1.3;
  context.globalAlpha = alpha * 0.6;
  for (const fibre of FIBRES) {
    context.beginPath();
    context.moveTo(tie.x, tie.y);
    context.quadraticCurveTo(
      bend.x + fibre * 7,
      bend.y + fibre * 7,
      knot.x,
      knot.y,
    );
    context.stroke();
  }
  drawGlow(context, knot, size * 4.5, neighbour);
  if (sparkAt > 0 && sparkAt < 1) {
    drawGlow(context, onThread(neighbour, 1 - sparkAt), size * 2, neighbour);
  }
}

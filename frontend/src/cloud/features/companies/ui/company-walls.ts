import type { Point } from "@/components/patterns/ceremony/spark-field";

import { centreOf, drawGlow, FIBRES, toneOf } from "./company-light";

const STEPS = 240;
const STRETCH = 10;

/** The way round half of a rounded box, from the middle of its floor up to the middle of its roof. */
function halfWall(box: DOMRect, radius: number): Point[] {
  const { x: middle } = centreOf(box);
  const flat = box.width / 2 - radius;
  const upright = box.height - 2 * radius;
  const corner = (Math.PI / 2) * radius;
  const around = (from: number, turn: number, y: number): Point => ({
    x: box.right - radius + Math.cos(from - turn) * radius,
    y: y + Math.sin(from - turn) * radius,
  });
  const at = (way: number): Point => {
    if (way <= flat) return { x: middle + way, y: box.bottom };
    const first = way - flat;
    if (first <= corner)
      return around(Math.PI / 2, first / radius, box.bottom - radius);
    const up = first - corner;
    if (up <= upright) return { x: box.right, y: box.bottom - radius - up };
    const second = up - upright;
    if (second <= corner) return around(0, second / radius, box.top + radius);
    return { x: middle + flat - (second - corner), y: box.top };
  };
  const length = 2 * flat + 2 * corner + upright;
  return Array.from({ length: STEPS + 1 }, (_, step) =>
    at((step / STEPS) * length),
  );
}

/** The walls' two halves, right and left, each from below the community to above it. */
export function wallPoints(box: DOMRect, radius: number): [Point[], Point[]] {
  const right = halfWall(box, radius);
  const { x: middle } = centreOf(box);
  return [right, right.map(({ x, y }) => ({ x: 2 * middle - x, y }))];
}

const LOOSE = 9;

interface Weave {
  readonly built: number;
  readonly alpha: number;
  readonly side: 1 | -1;
}

/** A thread of the wall waves about its line and is drawn taut as the wall closes. */
function woven(
  point: Point,
  {
    way,
    fibre,
    slack,
  }: Readonly<{ way: number; fibre: number; slack: number }>,
): Point {
  const swing = (Math.sin(way * 0.126 + fibre * 2.1) * LOOSE + fibre) * slack;
  return { x: point.x + swing, y: point.y + swing };
}

/** The same way round on both sides, so that the two halves meet in one colour. */
const wallTone = (step: number) => toneOf(1 - step / STEPS);

function trace(context: CanvasRenderingContext2D, line: readonly Point[]) {
  context.beginPath();
  for (const { x, y } of line) context.lineTo(x, y);
  context.stroke();
}

function drawFibre(
  context: CanvasRenderingContext2D,
  line: readonly Point[],
  alpha: number,
): void {
  for (let start = 0; start < line.length - 1; start += STRETCH) {
    const stretch = line.slice(start, start + STRETCH + 1);
    context.strokeStyle = wallTone(start);
    context.lineWidth = 7;
    context.globalAlpha = alpha * 0.1;
    trace(context, stretch);
    context.lineWidth = 1.6;
    context.globalAlpha = alpha * 0.75;
    trace(context, stretch);
  }
}

export function drawWall(
  context: CanvasRenderingContext2D,
  points: readonly Point[],
  { built, alpha, side }: Weave,
): void {
  const reached = Math.round(built * STEPS);
  const wall = points.slice(0, reached + 1);
  const slack = 1 - built ** 2;
  for (const fibre of FIBRES) {
    const line = wall.map((point, step) =>
      woven(point, { way: side * step, fibre, slack }),
    );
    drawFibre(context, line, alpha);
  }
  const head = wall.at(-1);
  if (built < 1 && head !== undefined) {
    drawGlow(context, head, 26, { tone: wallTone(reached), alpha });
  }
}

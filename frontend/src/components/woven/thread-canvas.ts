import {
  type Box,
  type Curve,
  curveBetween,
  curveFromEdge,
  curveIntoNothing,
  holdAt,
  type Thread,
} from "@/components/woven/thread";
import {
  type PlacedThread,
  type ThreadLook,
  ThreadPainter,
} from "@/components/woven/thread-painter";

/** Room around the threads for their sway, and the step the canvas grows in, so it is seldom sized again. */
const ROOM = 40;
const GRAIN = 64;
/** How far past the window the canvas reaches, so a scroll moves what is already drawn. */
const BEYOND = 320;
const OVERHANG = 24;
const MAX_DENSITY = 2;

interface Frame extends Box {
  readonly density: number;
}

const NOTHING: Frame = { left: 0, top: 0, width: 0, height: 0, density: 1 };

const sameFrame = (a: Frame, b: Frame) =>
  a.left === b.left &&
  a.top === b.top &&
  a.width === b.width &&
  a.height === b.height &&
  a.density === b.density;

const down = (value: number) => Math.floor(value / GRAIN) * GRAIN;
const up = (value: number) => Math.ceil(value / GRAIN) * GRAIN;

/**
 * The one canvas of a field. It follows the knots wherever they are, reads their places anew for
 * each frame, and is only as large as what the window shows of its threads.
 */
export class ThreadCanvas {
  private readonly painter: ThreadPainter;
  private readonly context: CanvasRenderingContext2D;
  private frame: Frame = NOTHING;
  private threads: readonly Thread[] = [];

  constructor(
    private readonly field: HTMLElement,
    private readonly canvas: HTMLCanvasElement,
    context: CanvasRenderingContext2D,
  ) {
    this.context = context;
    this.painter = new ThreadPainter(context);
  }

  show(threads: readonly Thread[]): void {
    this.threads = threads;
  }

  send(id: string, back: boolean): void {
    this.painter.send(id, back, performance.now());
  }

  draw(look: ThreadLook, now: number): void {
    const origin = this.field.getBoundingClientRect();
    const placed = this.placed(origin);
    this.fit(placed, origin);
    const { left, top, density } = this.frame;
    this.context.setTransform(1, 0, 0, 1, 0, 0);
    this.context.clearRect(0, 0, this.canvas.width, this.canvas.height);
    this.context.setTransform(
      density,
      0,
      0,
      density,
      -left * density,
      -top * density,
    );
    this.painter.paint(placed, look, now);
  }

  /** The threads that cross what is in sight, with their ends where the page has them now. */
  private placed(origin: DOMRect): PlacedThread[] {
    const knots = new Map<string, Element>();
    for (const knot of this.field.querySelectorAll("[data-knot]"))
      knots.set(knot.getAttribute("data-knot") ?? "", knot);
    const boxOf = (name: string): Box | null => {
      const box = knots.get(name)?.getBoundingClientRect();
      return box === undefined || box.width === 0
        ? null
        : {
            left: box.left - origin.left,
            top: box.top - origin.top,
            width: box.width,
            height: box.height,
          };
    };
    const above = -origin.top - BEYOND;
    const below = -origin.top + window.innerHeight + BEYOND;
    return this.threads.flatMap((thread) => {
      const curve = curveOf(thread, boxOf, -origin.left);
      if (curve === null) return [];
      return isNear(thread, curve, above, below) ? [{ thread, curve }] : [];
    });
  }

  /** Never past the window's sides nor far below the field, where a canvas would make the page scroll. */
  private around(placed: readonly PlacedThread[], origin: DOMRect): Frame {
    const xs = placed.flatMap(({ curve: { points } }) =>
      points.filter((_, place) => place % 2 === 0),
    );
    const ys = placed.flatMap(({ curve: { points } }) =>
      points.filter((_, place) => place % 2 === 1),
    );
    const left = Math.max(-origin.left, down(Math.min(...xs) - ROOM));
    const top = Math.max(
      -OVERHANG,
      down(Math.max(-origin.top - BEYOND, Math.min(...ys) - ROOM)),
    );
    const right = Math.min(
      this.rightEdge() - origin.left,
      up(Math.max(...xs) + ROOM),
    );
    const bottom = Math.min(
      origin.height + OVERHANG,
      up(
        Math.min(
          -origin.top + window.innerHeight + BEYOND,
          Math.max(...ys) + ROOM,
        ),
      ),
    );
    return {
      left,
      top,
      width: Math.max(0, right - left),
      height: Math.max(0, bottom - top),
      density: Math.min(MAX_DENSITY, window.devicePixelRatio),
    };
  }

  private rightEdge(): number {
    const page = this.field.closest("main") ?? document.documentElement;
    return page.getBoundingClientRect().left + page.clientWidth;
  }

  private fit(placed: readonly PlacedThread[], origin: DOMRect): void {
    const wanted = placed.length === 0 ? NOTHING : this.around(placed, origin);
    if (sameFrame(wanted, this.frame)) return;
    this.frame = wanted;
    const { style } = this.canvas;
    style.width = `${wanted.width}px`;
    style.height = `${wanted.height}px`;
    style.transform = `translate(${wanted.left}px, ${wanted.top}px)`;
    const width = Math.round(wanted.width * wanted.density);
    const height = Math.round(wanted.height * wanted.density);
    if (this.canvas.width !== width) this.canvas.width = width;
    if (this.canvas.height !== height) this.canvas.height = height;
  }
}

/** The trunk passes by what is in sight on its way further down; a thread between two parts leads somewhere near. */
function isNear(
  { from }: Thread,
  { points }: Curve,
  above: number,
  below: number,
): boolean {
  const start = points[1];
  const end = points[7];
  return "edge" in from
    ? Math.max(start, end) >= above && Math.min(start, end) <= below
    : end >= above && end <= below;
}

function curveOf(
  { from, to }: Thread,
  boxOf: (knot: string) => Box | null,
  windowEdge: number,
): Curve | null {
  if ("knot" in from) {
    const start = boxOf(from.knot);
    if (start === null) return null;
    const leaving = holdAt(start, from.side);
    if ("loose" in to) return curveIntoNothing(leaving, to.loose);
    const end = "knot" in to ? boxOf(to.knot) : null;
    return end === null || !("knot" in to)
      ? null
      : curveBetween(leaving, holdAt(end, to.side));
  }
  const end = "knot" in to ? boxOf(to.knot) : null;
  return end === null || !("knot" in to)
    ? null
    : curveFromEdge(windowEdge, from.place, holdAt(end, to.side));
}

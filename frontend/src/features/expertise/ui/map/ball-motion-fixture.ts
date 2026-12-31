import { vi } from "vitest";

import { spotOf } from "@/features/expertise/ui/map/ball-camera";
import { layOut } from "@/features/expertise/ui/map/ball-layout";
import { EVERYTHING } from "@/features/expertise/ui/map/ball-light";
import {
  BallMotion,
  type Wanted,
} from "@/features/expertise/ui/map/ball-motion";
import type {
  BallFrame,
  BallPainter,
} from "@/features/expertise/ui/map/ball-painter";
import type { KnotStage } from "@/features/expertise/ui/map/knot-stage";
import { smallGraph } from "@/features/expertise/ui/map/map-fixture";

export const graph = smallGraph();
export const places = layOut(graph);
export const colours = graph.knots.map(() => [1, 1, 1] as const);
export const WANTED: Wanted = {
  round: true,
  zoom: 1,
  box: { width: 800, height: 600, covered: 0 },
  attention: EVERYTHING,
  still: false,
  dark: true,
};

const painter = { load: vi.fn(), tone: vi.fn(), draw: vi.fn() };
export const stage = { place: vi.fn() };
let waiting: FrameRequestCallback | null = null;
let now = 0;

export function frames(count: number) {
  for (let frame = 0; frame < count && waiting !== null; frame++) {
    const due = waiting;
    waiting = null;
    now += 16;
    due(now);
  }
}

export const drawn = (): BallFrame =>
  (painter.draw.mock.lastCall as [BallFrame])[0];
export const yaw = () => Math.atan2(drawn().lens.turn[1], drawn().lens.turn[0]);
export const depthOf = (place: number) =>
  spotOf(places[place]!, drawn().lens).depth;

export function moving(over: Partial<Wanted> = {}) {
  const motion = new BallMotion(
    stage as unknown as KnotStage,
    painter as unknown as BallPainter,
  );
  motion.show(graph, places, colours);
  motion.want({ ...WANTED, ...over });
  frames(2);
  return motion;
}

/** The frame asked for and not drawn yet. */
export const frameDue = () => waiting !== null;

export function clockwork() {
  vi.clearAllMocks();
  waiting = null;
  now = 0;
  vi.stubGlobal("requestAnimationFrame", (due: FrameRequestCallback) => {
    waiting = due;
    return 1;
  });
  vi.stubGlobal("cancelAnimationFrame", () => {
    waiting = null;
  });
}

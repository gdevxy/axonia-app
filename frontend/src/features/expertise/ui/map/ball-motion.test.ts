import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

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

const graph = smallGraph();
const places = layOut(graph);
const colours = graph.knots.map(() => [1, 1, 1] as const);
const WANTED: Wanted = {
  round: true,
  zoom: 1,
  box: { width: 800, height: 600, covered: 0 },
  attention: EVERYTHING,
  still: false,
  dark: true,
};

const painter = { load: vi.fn(), tone: vi.fn(), draw: vi.fn() };
const stage = { place: vi.fn() };
let waiting: FrameRequestCallback | null = null;
let now = 0;

function frames(count: number) {
  for (let frame = 0; frame < count && waiting !== null; frame++) {
    const due = waiting;
    waiting = null;
    now += 16;
    due(now);
  }
}

const drawn = (): BallFrame => (painter.draw.mock.lastCall as [BallFrame])[0];
const yaw = () => Math.atan2(drawn().lens.turn[1], drawn().lens.turn[0]);
const depthOf = (place: number) => spotOf(places[place]!, drawn().lens).depth;

function moving(over: Partial<Wanted> = {}) {
  const motion = new BallMotion(
    stage as unknown as KnotStage,
    painter as unknown as BallPainter,
  );
  motion.show(graph, places, colours);
  motion.want({ ...WANTED, ...over });
  frames(2);
  return motion;
}

describe("BallMotion", () => {
  beforeEach(() => {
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
  });

  afterEach(() => vi.unstubAllGlobals());

  it("drifts while nothing is picked, and stops for a picked knot", () => {
    // given
    const motion = moving();
    const before = yaw();

    // when
    frames(30);
    const drifted = yaw();
    motion.want({ ...WANTED, attention: { on: "knot", place: 2 } });
    frames(30);

    // then
    expect(drifted).toBeGreaterThan(before);
    expect(yaw()).toBeCloseTo(drifted, 6);
  });

  it("brings a knot round to the front", () => {
    // given
    const motion = moving({ attention: { on: "knot", place: 4 } });

    // when
    motion.face(4);
    frames(120);

    // then
    expect(depthOf(4)).toBeGreaterThan(0.9);
  });

  it("faces nothing where there is no such knot", () => {
    // given
    const motion = moving({ attention: { on: "knot", place: 4 } });
    const before = yaw();

    // when
    motion.face(99);
    frames(10);

    // then
    expect(yaw()).toBeCloseTo(before, 6);
  });

  it("turns under the hand, holds still in it, and glides on when let go", () => {
    // given
    const motion = moving({ attention: { on: "knot", place: 2 } });
    const before = yaw();

    // when
    motion.hold(true);
    motion.drag(40, 0);
    frames(1);
    const turned = yaw();
    frames(4);
    const held = yaw();
    motion.hold(false);
    frames(40);

    // then
    expect(turned).toBeGreaterThan(before);
    expect(held).toBeCloseTo(turned, 6);
    expect(yaw()).toBeGreaterThan(held);
  });

  it("flings nothing when the hand rested before it let go", () => {
    // given
    const motion = moving({ attention: { on: "knot", place: 2 } });
    motion.hold(true);
    motion.drag(40, 0);
    frames(40);
    const rested = yaw();

    // when
    motion.hold(false);
    frames(40);

    // then
    expect(yaw()).toBeCloseTo(rested, 2);
  });

  it("never lets the hand tip the ball over", () => {
    // given
    const motion = moving();

    // when
    motion.drag(0, 5000);
    frames(1);

    // then
    expect(drawn().lens.turn[2]).toBeGreaterThan(0);
  });

  it("carries the plane only as far as the zoom pushed it out of the frame", () => {
    // given
    const motion = moving({ round: false });
    const middle = drawn().lens.centreX;

    // when
    motion.drag(5000, 0);
    frames(2);
    const atRest = drawn().lens.centreX;
    motion.want({ ...WANTED, round: false, zoom: 2 });
    frames(120);
    motion.drag(5000, 0);
    frames(2);

    // then
    expect(atRest).toBe(middle);
    expect(drawn().lens.centreX).toBeCloseTo(middle + 400, 0);
  });

  it("unrolls from the ball to the plane, and eases to a new zoom", () => {
    // given
    const motion = moving();

    // when
    motion.want({ ...WANTED, round: false, zoom: 3 });
    frames(3);
    const under = drawn().lens.round;
    frames(200);

    // then
    expect(under).toBeGreaterThan(0);
    expect(under).toBeLessThan(1);
    expect(drawn().lens.round).toBeCloseTo(0, 3);
  });

  it("is there at once and then rests where nothing may move", () => {
    // given
    const motion = moving({ still: true });
    frames(5);
    expect(waiting).toBeNull();

    // when
    motion.want({ ...WANTED, still: true, round: false });
    frames(1);

    // then
    expect(drawn().lens.round).toBe(0);
    expect(drawn().time).toBe(0);
    frames(5);
    expect(waiting).toBeNull();
  });

  it("asks for no further frame once it is stopped", () => {
    // given
    const motion = moving();

    // when
    motion.stop();

    // then
    expect(waiting).toBeNull();
  });

  it("keeps the knots in place where no thread can be drawn", () => {
    // given
    const motion = new BallMotion(stage as unknown as KnotStage, null);

    // when
    motion.show(graph, places, colours);
    motion.want(WANTED);
    frames(1);

    // then
    expect(stage.place).toHaveBeenCalled();
  });
});

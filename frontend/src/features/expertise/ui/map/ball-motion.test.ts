import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { BallMotion } from "@/features/expertise/ui/map/ball-motion";
import {
  clockwork,
  colours,
  depthOf,
  drawn,
  frameDue,
  frames,
  graph,
  moving,
  places,
  stage,
  WANTED,
  yaw,
} from "@/features/expertise/ui/map/ball-motion-fixture";
import type { KnotStage } from "@/features/expertise/ui/map/knot-stage";

describe("BallMotion", () => {
  beforeEach(clockwork);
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

  it("is there at once and then rests where nothing may move", () => {
    // given
    const motion = moving({ still: true });
    frames(5);
    expect(frameDue()).toBe(false);

    // when
    motion.want({ ...WANTED, still: true, round: false });
    frames(1);

    // then
    expect(drawn().lens.round).toBe(0);
    expect(drawn().time).toBe(0);
    frames(5);
    expect(frameDue()).toBe(false);
  });

  it("keeps no swing from a drag where nothing may move", () => {
    // given
    const motion = moving({ still: true });
    motion.hold(true);
    motion.drag(40, 0);
    motion.hold(false);
    frames(5);
    const released = yaw();

    // when
    motion.want({
      ...WANTED,
      still: true,
      attention: { on: "knot", place: 2 },
    });
    frames(5);

    // then
    expect(yaw()).toBeCloseTo(released, 6);
  });

  it("brings a knot all the way round when only the tilt is left to go", () => {
    // given
    const motion = moving({ attention: { on: "knot", place: 4 } });
    motion.face(4);
    frames(200);
    const front = depthOf(4);
    motion.drag(0, 150);
    frames(1);

    // when
    motion.face(4);
    frames(200);

    // then
    expect(depthOf(4)).toBeCloseTo(front, 2);
  });

  it("rests while it is out of sight, and goes on when it is back", () => {
    // given
    const motion = moving();

    // when
    motion.hide(true);
    motion.want(WANTED);

    // then
    expect(frameDue()).toBe(false);
    motion.hide(false);
    expect(frameDue()).toBe(true);
  });

  it("asks for no further frame once it is stopped", () => {
    // given
    const motion = moving();

    // when
    motion.stop();

    // then
    expect(frameDue()).toBe(false);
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

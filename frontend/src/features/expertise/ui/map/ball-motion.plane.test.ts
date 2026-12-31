import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { spotOf } from "@/features/expertise/ui/map/ball-camera";
import {
  clockwork,
  drawn,
  frames,
  moving,
  places,
  WANTED,
} from "@/features/expertise/ui/map/ball-motion-fixture";

describe("BallMotion on the plane", () => {
  beforeEach(clockwork);
  afterEach(() => vi.unstubAllGlobals());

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

  it("carries a zoomed plane along to a knot, and keeps it there when it zooms on", () => {
    // given
    const motion = moving({ round: false, zoom: 4 });
    const inside = places.findIndex(
      ({ flat }) => Math.max(Math.abs(flat[0]), Math.abs(flat[1])) < 0.75,
    );
    const xOf = () => spotOf(places[inside]!, drawn().lens).x;

    // when
    motion.face(inside);
    frames(200);
    const brought = xOf();
    motion.want({ ...WANTED, round: false, zoom: 5 });
    frames(200);

    // then
    expect(brought).toBeCloseTo(400, -1);
    expect(xOf()).toBeCloseTo(400, -1);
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
});

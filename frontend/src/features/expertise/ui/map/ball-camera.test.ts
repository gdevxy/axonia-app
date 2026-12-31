import { describe, expect, it } from "vitest";

import {
  type Aim,
  lensOf,
  spotOf,
  STEEPEST,
  turnTo,
} from "@/features/expertise/ui/map/ball-camera";
import type { Place, Vec3 } from "@/features/expertise/ui/map/ball-layout";

const AIM: Aim = { yaw: 0, pitch: 0, round: 1, zoom: 1, panX: 0, panY: 0 };
const BOX = { width: 1000, height: 600, covered: 0 };
const at = (ball: Vec3): Place => ({ ball, flat: [1, -1] });

describe("spotOf", () => {
  it("sees the front of the ball in the middle, and the back behind it", () => {
    // given
    const lens = lensOf(AIM, BOX);

    // when
    const front = spotOf(at([0, 0, 1]), lens);
    const back = spotOf(at([0, 0, -1]), lens);

    // then
    expect(front).toStrictEqual({ x: 500, y: 300, depth: 1 });
    expect(back).toMatchObject({ x: 500, y: 300, depth: -1 });
  });

  it("draws up as up, and what is near wider apart than what is far", () => {
    // given
    const lens = lensOf(AIM, BOX);

    // when
    const near = spotOf(at([0.6, 0, 0.8]), lens);
    const far = spotOf(at([0.6, 0, -0.8]), lens);

    // then
    expect(spotOf(at([0, 1, 0]), lens).y).toBeLessThan(300);
    expect(near.x).toBeGreaterThan(far.x);
  });

  it("lays the plane inside the box with room for the names", () => {
    // when
    const actual = spotOf(at([0, 0, 1]), lensOf({ ...AIM, round: 0 }, BOX));

    // then
    expect(actual.x).toBe(1000 - 96);
    expect(actual.y).toBe(40);
  });

  it("moves aside for what a panel covers, and follows the hand", () => {
    // when
    const actual = spotOf(
      at([0, 0, 1]),
      lensOf({ ...AIM, panX: 7, panY: -3 }, { ...BOX, covered: 300 }),
    );

    // then
    expect(actual).toMatchObject({ x: 357, y: 297 });
  });
});

describe("turnTo", () => {
  it.each<[Vec3]>([[[1, 0, 0]], [[-0.6, 0, -0.8]], [[0, 0, -1]]])(
    "brings %o round to the front",
    (ball) => {
      // when
      const turn = turnTo(ball, 0.4);

      // then
      const lens = lensOf({ ...AIM, ...turn }, BOX);
      expect(spotOf(at(ball), lens).depth).toBeCloseTo(1, 6);
    },
  );

  it("takes the shorter way round, however often the ball has turned", () => {
    // given
    const yaw = 6 * Math.PI + 0.1;

    // when
    const actual = turnTo([Math.sin(0.2), 0, Math.cos(0.2)], yaw);

    // then
    expect(Math.abs(actual.yaw - yaw)).toBeCloseTo(0.3, 6);
  });

  it("never tips the ball over", () => {
    expect(Math.abs(turnTo([0, 1, 0], 0).pitch)).toBeLessThanOrEqual(STEEPEST);
  });
});

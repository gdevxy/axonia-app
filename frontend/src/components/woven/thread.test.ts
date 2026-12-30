import { describe, expect, it } from "vitest";

import {
  curveBetween,
  curveFromEdge,
  curveIntoNothing,
  fibresOf,
  holdAt,
  pointOn,
} from "@/components/woven/thread";

const BOX = { left: 100, top: 50, width: 40, height: 20 };
const STRAIGHT = { place: 0.5, pace: 0, light: 1 };

describe("holdAt", () => {
  it.each([
    ["left", 100, 60],
    ["right", 140, 60],
    ["top", 120, 50],
    ["bottom", 120, 70],
  ] as const)("holds at the middle of the %s side", (side, x, y) => {
    // when
    const actual = holdAt(BOX, side);

    // then
    expect(actual).toMatchObject({ x, y });
  });
});

describe("curveBetween", () => {
  it("leaves and lands straight on to the sides it holds at", () => {
    // given
    const from = holdAt(BOX, "right");
    const to = holdAt({ ...BOX, left: 300, top: 200 }, "left");

    // when
    const { points } = curveBetween(from, to);

    // then
    const [ax, ay, bx, by, cx, cy, dx, dy] = points;
    expect([ax, ay, dx, dy]).toEqual([140, 60, 300, 210]);
    expect([by, cy]).toEqual([ay, dy]);
    expect(bx).toBeGreaterThan(ax);
    expect(cx).toBeLessThan(dx);
  });

  it("bends no further on a long way than on a middling one", () => {
    // given
    const from = holdAt(BOX, "bottom");

    // when
    const { points } = curveBetween(from, holdAt({ ...BOX, top: 5000 }, "top"));

    // then
    expect(points[3] - points[1]).toBe(120);
  });
});

describe("curveFromEdge", () => {
  const knot = holdAt({ left: 400, top: 300, width: 50, height: 50 }, "left");

  it("starts at the window's edge, each thread a little under the one before", () => {
    // when
    const first = curveFromEdge(-100, 0, knot);
    const second = curveFromEdge(-100, 1, knot);

    // then
    expect(first.points[0]).toBe(-100);
    expect(second.points[1]).toBeGreaterThan(first.points[1]);
    expect(first.points.slice(6)).toEqual([400, 325]);
  });

  it("starts beyond the window where the margin is narrow", () => {
    // when
    const { points } = curveFromEdge(350, 0, knot);

    // then
    expect(points[0]).toBeLessThan(350);
  });
});

it("frays wider at the end that holds nothing", () => {
  // when
  const { points, ends } = curveIntoNothing(holdAt(BOX, "right"), 80);

  // then
  expect(points[6]).toBe(220);
  expect(ends[1]).toBeGreaterThan(ends[0]);
});

it("draws every fibre its own way", () => {
  // given
  const numbers = [0.1, 0.2, 0.3, 0.4, 0.5, 0.6];

  // when
  const actual = fibresOf(2, () => numbers.shift() ?? 0);

  // then
  expect(actual).toHaveLength(2);
  expect(actual[0]).not.toEqual(actual[1]);
});

describe("pointOn", () => {
  const curve = curveBetween(
    holdAt(BOX, "right"),
    holdAt({ ...BOX, left: 300 }, "left"),
  );

  it("keeps a fibre close to its knots and lets it part between them", () => {
    // when
    const offAt = (at: number) =>
      Math.abs(pointOn(curve, 30, { ...STRAIGHT, place: 1 }, [at, 0])[1] - 60);

    // then
    expect(offAt(0)).toBeLessThanOrEqual(3);
    expect(offAt(1)).toBeLessThanOrEqual(3);
    expect(offAt(0.5)).toBeGreaterThan(offAt(0));
  });

  it("sways with time", () => {
    // when
    const before = pointOn(curve, 30, STRAIGHT, [0.5, 0]);
    const after = pointOn(curve, 30, STRAIGHT, [0.5, 4]);

    // then
    expect(after).not.toEqual(before);
  });
});

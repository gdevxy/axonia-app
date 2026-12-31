import { describe, expect, it } from "vitest";

import {
  type NamedSpot,
  namesWithRoom,
} from "@/features/expertise/ui/map/knot-names";

const name = (
  x: number,
  depth: number,
  over: Partial<NamedSpot> = {},
): NamedSpot => ({
  spot: { x, y: 100, depth },
  reach: 10,
  width: 60,
  height: 20,
  leads: false,
  over: 0,
  lit: false,
  flips: false,
  ...over,
});

describe("namesWithRoom", () => {
  it("shows names that stand clear of each other", () => {
    expect(namesWithRoom([name(0, 1), name(200, 1)])).toStrictEqual([
      true,
      true,
    ]);
  });

  it("gives the room to the nearer of two that would touch", () => {
    expect(namesWithRoom([name(0, 0.4), name(20, 0.9)])).toStrictEqual([
      false,
      true,
    ]);
  });

  it("gives it to a subject before a nearer tag, and to a lit name before both", () => {
    // given
    const subject = name(0, 0.2, { leads: true, over: 2 });
    const near = name(10, 1);
    const lit = name(20, -0.9, { lit: true, over: 3 });

    // then
    expect(namesWithRoom([subject, near])).toStrictEqual([true, false]);
    expect(namesWithRoom([subject, near, lit])).toStrictEqual([
      false,
      false,
      true,
    ]);
  });

  it("names nothing on the far side unless it is lit", () => {
    expect(
      namesWithRoom([name(0, -0.5), name(200, -0.5, { lit: true })]),
    ).toStrictEqual([false, true]);
  });

  it("hides a name another knot stands on, but not one it stands before", () => {
    // given
    const back = name(0, 0.5, { over: 1 });
    const front = name(40, 0.9, { over: 2 });

    // then
    expect(namesWithRoom([back, front])).toStrictEqual([false, true]);
    expect(
      namesWithRoom([name(0, 0.9, { over: 2 }), name(40, 0.05, { over: 1 })]),
    ).toStrictEqual([true, false]);
  });

  it("counts a flipped name on the side it stands", () => {
    expect(
      namesWithRoom([name(100, 1), name(200, 0.9, { flips: true })]),
    ).toStrictEqual([true, false]);
    expect(
      namesWithRoom([name(100, 1, { flips: true }), name(100, 0.9)]),
    ).toStrictEqual([true, true]);
  });
});

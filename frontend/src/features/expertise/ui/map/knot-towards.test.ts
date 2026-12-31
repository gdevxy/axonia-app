import { describe, expect, it } from "vitest";

import { knotTowards } from "@/features/expertise/ui/map/knot-towards";

const spot = (x: number, y: number, depth = 1) => ({ x, y, depth });
const SPOTS = [
  spot(0, 0),
  spot(50, 5),
  spot(200, 0),
  spot(0, 80),
  spot(-60, 0),
  spot(0, -40),
];

describe("knotTowards", () => {
  it.each([
    ["ArrowRight", 1],
    ["ArrowDown", 3],
    ["ArrowLeft", 4],
    ["ArrowUp", 5],
    ["Home", 0],
    ["End", 5],
  ])("leads %s to the nearest knot that way", (key, expected) => {
    expect(knotTowards(key, 0, SPOTS)).toBe(expected);
  });

  it("stays where nothing lies that way", () => {
    expect(knotTowards("ArrowRight", 2, SPOTS)).toBe(2);
  });

  it("goes past a knot at the back to one in front", () => {
    expect(
      knotTowards("ArrowRight", 0, [
        spot(0, 0),
        spot(40, 0, -1),
        spot(90, 0, 1),
      ]),
    ).toBe(2);
  });

  it("leads nowhere by any other key", () => {
    expect(knotTowards("Enter", 0, SPOTS)).toBeNull();
  });
});

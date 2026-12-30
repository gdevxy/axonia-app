import { describe, expect, it } from "vitest";

import {
  FIBRE_BOX,
  programmeFibres,
} from "@/features/events/ui/programme-fibres";

function pointsOf(fibre: string) {
  return fibre
    .slice(1)
    .split("L")
    .map((point) => point.split(" ").map(Number));
}

describe("programmeFibres", () => {
  it("ties every fibre to the middle of both nodes", () => {
    for (const points of programmeFibres(7).map(pointsOf)) {
      expect(points[0]).toEqual([FIBRE_BOX.width / 2, 0]);
      expect(points.at(-1)).toEqual([FIBRE_BOX.width / 2, FIBRE_BOX.height]);
    }
  });

  it("keeps every fibre inside its box", () => {
    const across = [1, 2, 3, 40, 990001]
      .flatMap(programmeFibres)
      .flatMap(pointsOf)
      .map(([x]) => x ?? -1);
    expect(Math.min(...across)).toBeGreaterThan(0);
    expect(Math.max(...across)).toBeLessThan(FIBRE_BOX.width);
  });

  it("draws the same section the same way, and another one differently", () => {
    expect(programmeFibres(3)).toEqual(programmeFibres(3));
    expect(programmeFibres(3)).not.toEqual(programmeFibres(4));
  });
});

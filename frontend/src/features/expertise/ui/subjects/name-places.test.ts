import { describe, expect, it } from "vitest";

import { spreadApart } from "@/features/expertise/ui/subjects/name-places";

describe("names at the ends of their strands", () => {
  it("stay where they are while none touches the next", () => {
    expect(spreadApart([10, 60, 110], [30, 30, 30])).toEqual([10, 60, 110]);
  });

  it("move apart evenly around their middle once they would overlap", () => {
    // when
    const tops = spreadApart([10, 20, 30], [30, 30, 30]);

    // then
    expect(tops).toEqual([-10, 20, 50]);
  });

  it("never lie on each other", () => {
    // given
    const heights = [40, 20, 40, 20];

    // when
    const tops = spreadApart([0, 5, 90, 92], heights);

    // then
    tops.slice(1).forEach((top, index) => {
      expect(top).toBeGreaterThanOrEqual(tops[index]! + heights[index]!);
    });
  });
});

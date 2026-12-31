import { describe, expect, it } from "vitest";

import { ballGraphOf } from "@/features/expertise/ui/map/ball-graph";
import { layOut } from "@/features/expertise/ui/map/ball-layout";
import { smallGraph, topic } from "@/features/expertise/ui/map/map-fixture";

const apart = (a: readonly number[], b: readonly number[]) =>
  Math.hypot(...a.map((value, axis) => value - b[axis]!));

describe("layOut", () => {
  it("lays the same graph out the same way every time", () => {
    expect(layOut(smallGraph())).toStrictEqual(layOut(smallGraph()));
  });

  it("keeps every knot on the ball, and inside the plane", () => {
    // when
    const actual = layOut(smallGraph());

    // then
    for (const { ball, flat } of actual) {
      expect(Math.hypot(...ball)).toBeCloseTo(1, 6);
      expect(Math.max(...flat.map(Math.abs))).toBeLessThanOrEqual(1);
    }
  });

  it("uses the whole plane, both ways", () => {
    // when
    const actual = layOut(smallGraph()).map(({ flat }) => flat);

    // then
    for (const axis of [0, 1] as const) {
      const values = actual.map((flat) => flat[axis]);
      expect(Math.min(...values)).toBeCloseTo(-1, 6);
      expect(Math.max(...values)).toBeCloseTo(1, 6);
    }
  });

  it("lays tags known by the same people closer than tags that share nobody", () => {
    // given
    const topics = ["a", "b", "c", "d", "e", "f", "g", "h"].map((tag) =>
      topic(tag),
    );
    const links = [{ a: "a", b: "e", weight: 40 }];

    // when
    const tied = layOut(ballGraphOf(topics, links, []));
    const loose = layOut(ballGraphOf(topics, [], []));

    // then
    expect(apart(tied[0]!.ball, tied[4]!.ball)).toBeLessThan(
      apart(loose[0]!.ball, loose[4]!.ball),
    );
  });

  it("puts a lone tag in the middle of the plane", () => {
    expect(layOut(ballGraphOf([topic("a")], [], []))[0]!.flat).toStrictEqual([
      0, 0,
    ]);
  });

  it("keeps two hundred tags from lying on top of each other", () => {
    // given
    const topics = Array.from({ length: 200 }, (_, i) => topic(`t${i}`));

    // when
    const actual = layOut(ballGraphOf(topics, [], []));

    // then
    const nearest = actual.map((one, i) =>
      Math.min(
        ...actual
          .filter((_, j) => j !== i)
          .map((other) => apart(one.ball, other.ball)),
      ),
    );
    expect(Math.min(...nearest)).toBeGreaterThan(0.03);
  });

  it("goes all round the ball, however well tied the tags are", () => {
    // given
    const topics = Array.from({ length: 80 }, (_, i) => topic(`t${i}`));
    const links = topics.flatMap((_, i) =>
      topics
        .slice(i + 1)
        .filter((__, j) => (i * 7 + j * 13) % 5 === 0)
        .map(({ canonicalTag }) => ({
          a: `t${i}`,
          b: canonicalTag,
          weight: 9,
        })),
    );

    // when
    const actual = layOut(ballGraphOf(topics, links, []));

    // then
    for (const axis of [0, 1, 2] as const) {
      const values = actual.map(({ ball }) => ball[axis]);
      expect(Math.min(...values)).toBeLessThan(-0.7);
      expect(Math.max(...values)).toBeGreaterThan(0.7);
    }
  });
});

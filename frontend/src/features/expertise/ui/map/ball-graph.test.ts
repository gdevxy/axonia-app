import { describe, expect, it } from "vitest";

import { around, ballGraphOf } from "@/features/expertise/ui/map/ball-graph";
import { smallGraph, topic } from "@/features/expertise/ui/map/map-fixture";

const tiesByName = ({ knots, ties }: ReturnType<typeof smallGraph>) =>
  new Map(
    ties.map(({ from, to, fibres }) => [
      `${knots[from]!.name} ${knots[to]!.name}`,
      fibres,
    ]),
  );

describe("ballGraphOf", () => {
  it("has a knot for each subject and each tag, the tag in its subject's colour", () => {
    // when
    const actual = smallGraph().knots;

    // then
    expect(actual.map(({ id }) => id)).toStrictEqual([
      "subject:Streaming",
      "subject:Architecture",
      "tag:kafka",
      "tag:flink",
      "tag:outbox",
      "tag:git",
    ]);
    expect(actual[0]).toMatchObject({
      count: 2,
      strand: { index: 0, count: 2 },
    });
    expect(actual[4]).toMatchObject({
      group: 1,
      strand: { index: 1, count: 2 },
    });
  });

  it("knows a tag nobody practises, one that takes questions, and one in no subject", () => {
    // when
    const [, , , flink, , git] = smallGraph().knots;

    // then
    expect(flink).toMatchObject({ takesQuestions: true, practised: true });
    expect(git).toMatchObject({ practised: false, group: null, strand: null });
  });

  it("ties a subject to its tags, tags to tags, and subjects whose tags are tied", () => {
    // when
    const actual = tiesByName(smallGraph());

    // then
    expect(new Set(actual.keys())).toStrictEqual(
      new Set([
        "Architecture outbox",
        "Streaming Architecture",
        "Streaming flink",
        "Streaming kafka",
        "flink kafka",
        "kafka outbox",
      ]),
    );
    expect(actual.get("flink kafka")).toBeGreaterThan(
      actual.get("kafka outbox")!,
    );
  });

  it("gives a detected group no knot of its own", () => {
    // given
    const detected = {
      id: null,
      tags: ["a", "b"],
      anchor: "a",
      name: "around a",
      kind: "neighbourhood" as const,
      strand: { index: 0, count: 1 },
    };

    // when
    const actual = ballGraphOf([topic("a"), topic("b")], [], [detected]);

    // then
    expect(actual.knots.map(({ id }) => id)).toStrictEqual(["tag:a", "tag:b"]);
    expect(actual.knots[0]!.strand).toStrictEqual(detected.strand);
    expect(actual.ties).toStrictEqual([]);
  });

  it("leaves out a link to a tag that is not on the map", () => {
    expect(
      ballGraphOf([topic("a")], [{ a: "a", b: "gone", weight: 3 }], []).ties,
    ).toStrictEqual([]);
  });

  it("keeps the strongest links and a bounded number of threads on a crowded map", () => {
    // given
    const topics = Array.from({ length: 60 }, (_, i) => topic(`t${i}`));
    const links = topics.flatMap((a, i) =>
      topics.slice(i + 1).map((b, j) => ({
        a: a.canonicalTag,
        b: b.canonicalTag,
        weight: 1 + ((i + j) % 40),
      })),
    );

    // when
    const { ties } = ballGraphOf(topics, links, []);

    // then
    expect(ties).toHaveLength(900);
    expect(ties.reduce((sum, { fibres }) => sum + fibres, 0)).toBeLessThan(
      5600,
    );
    expect(Math.min(...ties.map(({ fibres }) => fibres))).toBeGreaterThan(1);
  });
});

describe("around", () => {
  it("is the knot itself and all it is tied to, from either end", () => {
    // when
    const actual = around(smallGraph(), 2);

    // then
    expect(actual).toStrictEqual(new Set([2, 0, 3, 4]));
  });
});

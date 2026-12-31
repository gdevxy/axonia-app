import { describe, expect, it } from "vitest";

import type {
  MapContribution,
  TopicNode,
} from "@/features/expertise/domain/expertise";
import {
  hash,
  placeContributions,
} from "@/features/expertise/ui/contribution-placement";

const topic = (canonicalTag: string) => ({ canonicalTag }) as TopicNode;

function contribution(signalId: number, tag = "kafka"): MapContribution {
  return {
    signalId,
    canonicalTag: tag,
    userId: "u1",
    evidence: {
      signalType: "PRESENTED",
      sourceType: "SLOT",
      sourceId: signalId,
      label: null,
      communitySlug: "backend-guild",
      occurredAt: "2026-09-01T10:00:00Z",
      sessionId: null,
      typeId: null,
      typeLabel: null,
      typeIcon: null,
      typeAccentColor: null,
    },
  };
}

describe("placeContributions", () => {
  it("drops a contribution whose tag is not on the map", () => {
    expect(
      placeContributions([contribution(1, "rust")], [topic("kafka")], []),
    ).toEqual([]);
  });

  it("carries the place of the group its tag belongs to", () => {
    // given
    const groups = [{ tags: ["redis"] }, { tags: ["flink", "kafka"] }];

    // when
    const actual = placeContributions(
      [contribution(1)],
      [topic("kafka")],
      groups,
    );

    // then
    expect(actual[0]?.slot).toBe(1);
  });

  // In the first group's colour it would read as part of the subject the leader named.
  it("gives a tag in no group a colour of its own, apart from every group", () => {
    // given
    const groups = [{ tags: ["redis"] }, { tags: ["postgres"] }];

    // when
    const actual = placeContributions(
      [contribution(1)],
      [topic("kafka")],
      groups,
    );

    // then
    expect(actual[0]?.slot).toBe(2);
  });

  it("carries the occurrence as epoch milliseconds", () => {
    expect(
      placeContributions([contribution(1)], [topic("kafka")], [])[0]
        ?.occurredAt,
    ).toBe(Date.parse("2026-09-01T10:00:00Z"));
  });
});

describe("hash", () => {
  it("spreads neighbouring ids over the whole range, the same on every load", () => {
    // when
    const actual = Array.from({ length: 200 }, (_, id) => hash(id));

    // then
    expect(actual).toStrictEqual(actual.map((_, id) => hash(id)));
    expect(new Set(actual).size).toBe(200);
    expect(Math.min(...actual)).toBeLessThan(0.05);
    expect(Math.max(...actual)).toBeGreaterThan(0.95);
    expect(Math.max(...actual)).toBeLessThan(1);
  });
});

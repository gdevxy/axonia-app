import { describe, expect, it } from "vitest";

import type {
  MapContribution,
  MapPerson,
} from "@/features/expertise/domain/expertise";
import {
  contributionsOn,
  peopleOn,
  resourcesOn,
  sessionsByYear,
} from "@/features/expertise/domain/subject-content";
import type { ThreadedSession } from "@/features/strands/domain/strands";

const PEOPLE: MapPerson[] = [
  { userId: "b", displayName: "Bruno", avatarUrl: null },
  { userId: "a", displayName: "Ada", avatarUrl: null },
];

function given(
  over: Partial<MapContribution["evidence"]>,
  userId = "a",
  canonicalTag = "kafka",
): MapContribution {
  return {
    canonicalTag,
    userId,
    signalId: 1,
    reach: 1,
    evidence: {
      signalType: "PRESENTED",
      sourceType: "SLOT",
      sourceId: 1,
      label: "Kafka without tears",
      sessionId: 7,
      communitySlug: "guild",
      occurredAt: "2026-03-01T10:00:00Z",
      typeId: null,
      typeLabel: "Talk",
      typeIcon: null,
      typeAccentColor: null,
      ...over,
    },
  };
}

const session = (
  id: number,
  at: string,
  count: number,
  state: ThreadedSession["state"] = "HELD",
): ThreadedSession => ({
  id,
  title: null,
  at,
  seriesTimeZone: null,
  state,
  talks: count === 0 ? [] : [{ strand: 2, count }],
});

describe("the talks of a subject", () => {
  it("are grouped by year with the newest first, and name everyone who gave them once", () => {
    // given
    const sessions = [
      session(6, "2025-05-01T10:00:00Z", 1),
      session(7, "2026-03-01T10:00:00Z", 2),
      session(8, "2026-04-01T10:00:00Z", 0),
      session(9, "2026-09-01T10:00:00Z", 1, "PLANNED"),
    ];
    const items = [given({}, "a"), given({}, "b"), given({}, "a", "events")];

    // when
    const years = sessionsByYear(2, sessions, items, PEOPLE);

    // then
    expect(years.map(({ year }) => year)).toEqual(["2026", "2025"]);
    expect(years[0]?.sessions).toMatchObject([
      { id: 9, state: "PLANNED", talks: [] },
      {
        id: 7,
        column: 1,
        count: 2,
        talks: [{ title: "Kafka without tears", speakers: ["Ada", "Bruno"] }],
      },
    ]);
  });
});

describe("the people and resources of a subject", () => {
  it("keeps only what carries one of its tags", () => {
    const items = [given({}), given({}, "a", "react")];
    expect(
      contributionsOn(["kafka"], { items, people: PEOPLE, truncated: false }),
    ).toHaveLength(1);
  });

  it("lists people by name and never by how much they gave", () => {
    // given
    const items = [
      given({ sourceId: 1 }, "b"),
      given({ sourceId: 2 }, "b"),
      given({ sourceId: 3 }, "a"),
    ];

    // when
    const people = peopleOn(["kafka"], items, PEOPLE, []);

    // then
    expect(people.map(({ name, talks }) => [name, talks])).toEqual([
      ["Ada", 1],
      ["Bruno", 2],
    ]);
  });

  it("includes whoever takes questions without having spoken", () => {
    // given
    const open = [
      {
        canonicalTag: "kafka",
        latestDeclaredAt: "2026-01-01T00:00:00Z",
        people: [
          {
            userId: "c",
            displayName: "Chiara",
            avatarUrl: null,
            declaredAt: "2026-01-01T00:00:00Z",
          },
        ],
      },
    ];

    // then
    expect(peopleOn(["kafka"], [], PEOPLE, open)).toMatchObject([
      { name: "Chiara", talks: 0, takesQuestions: true, tag: "kafka" },
    ]);
  });

  it("lists each resource once, newest first", () => {
    // given
    const artifact = (sourceId: number, occurredAt: string) =>
      given({
        sourceType: "ARTIFACT",
        sourceId,
        occurredAt,
        label: `Slides ${sourceId}`,
      });

    // when
    const resources = resourcesOn(
      [
        artifact(1, "2025-01-01T00:00:00Z"),
        artifact(2, "2026-01-01T00:00:00Z"),
        artifact(2, "2026-01-01T00:00:00Z"),
      ],
      PEOPLE,
    );

    // then
    expect(resources.map(({ title }) => title)).toEqual([
      "Slides 2",
      "Slides 1",
    ]);
  });
});

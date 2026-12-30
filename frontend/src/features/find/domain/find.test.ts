import { describe, expect, it } from "vitest";

import type { MapContributions } from "@/features/expertise/domain/expertise";
import {
  matches,
  personHits,
  subjectHits,
  talkHits,
} from "@/features/find/domain/find";
import type { GuildStrands } from "@/features/strands/domain/strands";

const GUILD: GuildStrands = {
  named: true,
  strands: [
    { key: "area:1", name: "Testing", talks: 4, lastAt: null },
    { key: "tag:react", name: "react", talks: 2, lastAt: null },
  ],
  sessions: [
    {
      id: 5,
      title: "Testing day",
      at: "2025-02-01T10:00:00Z",
      state: "HELD",
      seriesTimeZone: null,
      talks: [],
    },
  ],
  matching: { subjects: [], aliases: {} },
};

const GIVEN = {
  truncated: false,
  people: [{ userId: "a", displayName: "Zoé Keller", avatarUrl: null }],
  items: [
    ["contract-testing", 1, "Contracts between teams", "2026-01-01T10:00:00Z"],
    ["contract-testing", 2, "Contracts, one year on", "2026-06-01T10:00:00Z"],
  ].map(([canonicalTag, sourceId, label, occurredAt]) => ({
    canonicalTag,
    userId: "a",
    evidence: {
      sourceType: "SLOT",
      sourceId,
      label,
      sessionId: 7,
      occurredAt,
    },
  })),
} as unknown as MapContributions;

describe("matching", () => {
  it.each([
    ["zoe", true],
    ["KELLER zo", true],
    ["zoe meier", false],
  ])(
    "answers %s with %s, whatever the accents, case and order",
    (text, hit) => {
      expect(matches(text, ["Zoé Keller"])).toBe(hit);
    },
  );
});

describe("what is found", () => {
  it("lists subjects before the tags that are none, and none twice", () => {
    expect(
      subjectHits("guild", "e", GUILD, ["React", "e2e"]).map(
        ({ title }) => title,
      ),
    ).toEqual(["Testing", "react", "e2e"]);
  });

  it("finds a talk by its speaker, newest first", () => {
    expect(
      talkHits("guild", "zoe", GIVEN, GUILD).map(({ title }) => title),
    ).toEqual(["Contracts, one year on", "Contracts between teams"]);
  });

  it("finds a session by its own title when none of its talks matches", () => {
    expect(talkHits("guild", "testing day", GIVEN, GUILD)).toMatchObject([
      { title: "Testing day", to: "/communities/guild/sessions/5" },
    ]);
  });

  it("leads from a person to what they know, and from anybody else to the members", () => {
    // when
    const hits = personHits(
      "guild",
      [
        { userId: "a", displayName: "Zoé Keller" },
        { userId: "b", displayName: "Zora Lind" },
      ],
      GIVEN,
    );

    // then
    expect(hits.map(({ detail, to }) => [detail, to])).toEqual([
      [
        "Knows contract-testing",
        "/communities/guild/expertise?view=search&term=contract-testing",
      ],
      ["Member", "/communities/guild/people"],
    ]);
  });
});

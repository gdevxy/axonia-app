import { describe, expect, it } from "vitest";

import type { Membership } from "@/features/community/domain/membership";
import {
  byLetter,
  guildPeople,
  type GuildPerson,
  newFaces,
  searchPeople,
  subjectsByPerson,
} from "@/features/community/domain/people";
import type {
  MapContributions,
  SourceType,
} from "@/features/expertise/domain/expertise";
import type { User } from "@/features/identity/domain/user";

function person(overrides: Partial<GuildPerson> = {}): GuildPerson {
  return {
    userId: "ada",
    name: "Ada Moreau",
    avatarUrl: null,
    status: "PRESENT",
    unit: "Checkout",
    role: "MEMBER",
    joinedAt: "2026-01-01T00:00:00Z",
    subjects: [],
    openOn: [],
    ...overrides,
  };
}

const member = (userId: string): Membership => ({
  id: 1,
  communityId: 1,
  userId,
  role: "MEMBER",
  joinedAt: "2026-01-01T00:00:00Z",
  updatedAt: "2026-01-01T00:00:00Z",
});

function contributed(
  userId: string,
  canonicalTag: string,
  sourceType: SourceType = "SLOT",
) {
  return { userId, canonicalTag, evidence: { sourceType } };
}

const contributions = (...items: object[]) =>
  ({ people: [], items, truncated: false }) as unknown as MapContributions;

const names = (people: readonly GuildPerson[]) =>
  people.map(({ name }) => name);

describe("subjectsByPerson", () => {
  const strandOf = new Map([
    ["testing", 1],
    ["react", 0],
  ]);

  it("names each subject a person gave a talk on once, in the guild's order", () => {
    // when
    const found = subjectsByPerson(
      contributions(
        contributed("ada", "testing"),
        contributed("ada", "react"),
        contributed("ada", "testing"),
      ),
      strandOf,
    );

    // then
    expect(found.get("ada")).toEqual([0, 1]);
  });

  it("leaves out what was no talk and what belongs to no subject", () => {
    // when
    const found = subjectsByPerson(
      contributions(
        contributed("ada", "testing", "ARTIFACT"),
        contributed("bo", "knitting"),
      ),
      strandOf,
    );

    // then
    expect(found.size).toBe(0);
  });
});

describe("guildPeople", () => {
  it("joins the roster with names, subjects and what people take questions on", () => {
    // given
    const users = {
      ada: {
        displayName: "Ada Moreau",
        team: "Checkout",
        department: "Engineering",
        memberStatus: "PRESENT",
      } as User,
    };
    const areas = ["kafka", "react"].map((canonicalTag) => ({
      canonicalTag,
      latestDeclaredAt: "2026-01-01T00:00:00Z",
      people: [
        { userId: "ada", displayName: "Ada", avatarUrl: null, declaredAt: "x" },
      ],
    }));

    // when
    const [ada] = guildPeople(
      [member("ada")],
      users,
      new Map([["ada", [2]]]),
      areas,
    );

    // then
    expect(ada).toMatchObject({
      name: "Ada Moreau",
      unit: "Checkout, Engineering",
      subjects: [2],
      openOn: ["kafka", "react"],
    });
  });

  it("keeps a member the directory no longer knows, as a deleted member", () => {
    // when
    const [gone] = guildPeople([member("gone")], {}, new Map(), []);

    // then
    expect(gone).toMatchObject({ name: "Deleted member", status: "ERASED" });
  });
});

describe("newFaces", () => {
  it("lists whoever joined since the day given, newest first", () => {
    // given
    const people = [
      person({ name: "Old", joinedAt: "2026-01-01T00:00:00Z" }),
      person({ name: "Recent", joinedAt: "2026-03-01T00:00:00Z" }),
      person({ name: "Newest", joinedAt: "2026-03-09T00:00:00Z" }),
    ];

    // when
    const found = newFaces(people, "2026-02-15T00:00:00Z");

    // then
    expect(names(found)).toEqual(["Newest", "Recent"]);
  });
});

describe("searchPeople", () => {
  const people = [
    person({ name: "Ada Moreau", subjects: [1] }),
    person({ name: "Bo Lind", unit: "Search", openOn: ["kafka"] }),
  ];

  it.each([
    ["mor", ["Ada Moreau"]],
    ["search", ["Bo Lind"]],
    ["testing", ["Ada Moreau"]],
    ["kafka", ["Bo Lind"]],
    ["bo kafka", ["Bo Lind"]],
    ["ada kafka", []],
    ["  ", ["Ada Moreau", "Bo Lind"]],
  ])("finds by name, team, subject and open area: %j", (query, expected) => {
    // when
    const found = searchPeople(people, query, ["React", "Testing"]);

    // then
    expect(names(found)).toEqual(expected);
  });
});

describe("byLetter", () => {
  it("groups by first letter without its accent, and everything else together", () => {
    // when
    const groups = byLetter([
      person({ name: "Élodie" }),
      person({ name: "erik" }),
      person({ name: "42" }),
    ]);

    // then
    expect(groups.map(({ letter, people }) => [letter, names(people)])).toEqual(
      [
        ["E", ["Élodie", "erik"]],
        ["#", ["42"]],
      ],
    );
  });
});

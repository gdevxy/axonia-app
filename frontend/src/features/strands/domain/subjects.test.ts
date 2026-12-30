import { describe, expect, it } from "vitest";

import type { GuildStrands, Strand } from "@/features/strands/domain/strands";
import {
  namedSubjectCount,
  strandByTag,
  strandMatcher,
  subjectPath,
  tagsOfStrand,
} from "@/features/strands/domain/subjects";

const strand = (key: string): Strand => ({
  key,
  name: key,
  talks: 1,
  lastAt: null,
});

/** Two subjects with a strand, the rest, and a third subject the guild has no strand for. */
const GUILD: GuildStrands = {
  named: true,
  strands: [strand("area:1"), strand("area:2"), strand("rest")],
  sessions: [],
  matching: {
    subjects: [["kafka"], ["react", "testing"], ["java", "maven"]],
    aliases: { "apache-kafka": "kafka", reactjs: "react" },
  },
};

describe("the tags of a subject", () => {
  it.each([
    [0, ["kafka"]],
    [1, ["react", "testing"]],
    [2, []],
    [9, []],
  ])("are read for strand %i", (index, tags) => {
    expect(tagsOfStrand(GUILD, index)).toEqual(tags);
  });
});

describe("a subject's address", () => {
  it("survives a tag that holds a slash", () => {
    expect(subjectPath("guild", "tag:ci/cd")).toBe(
      "/communities/guild/expertise/subjects/tag%3Aci%2Fcd",
    );
  });
});

describe("tying tags to strands", () => {
  it("finds the strand of every tag that has one", () => {
    expect([...strandByTag(GUILD)]).toEqual([
      ["kafka", 0],
      ["react", 1],
      ["testing", 1],
    ]);
  });

  it.each([
    ["most of its tags are about", ["kafka", "react", "testing"], 1],
    ["comes first when as many tags name another", ["testing", "kafka"], 0],
    ["a merged spelling stands for", ["Apache Kafka"], 0],
    [
      "is named by more tags than two spellings of one",
      ["apache-kafka", "kafka", "react"],
      0,
    ],
    ["nothing else is known of", ["constructor"], null],
    ["has no strand of its own", ["java", "maven", "kafka"], null],
  ])("picks the subject that %s", (_, tags, index) => {
    expect(strandMatcher(GUILD)(tags)).toBe(index);
  });

  it("does not count what belongs to no subject", () => {
    expect(namedSubjectCount(GUILD.strands)).toBe(2);
  });
});

import { describe, expect, it } from "vitest";

import {
  boardOf,
  isFound,
  mergeNames,
  subjectOf,
  tagsOnBoard,
} from "@/features/expertise/ui/curation/curation-board";

const VOCABULARY = [
  { canonicalTag: "kafka", variants: [], peopleCount: 4 },
  { canonicalTag: "ddd", variants: ["ddd", "domain-driven"], peopleCount: 5 },
  { canonicalTag: "git", variants: [], peopleCount: 1 },
];
const STREAMING = { id: 3, name: "Streaming", tags: ["kafka", "cobol"] };

describe("curation board", () => {
  it("shows every tag once, in its subject or in none", () => {
    // when
    const actual = boardOf(VOCABULARY, [STREAMING]);

    // then
    expect(tagsOnBoard(actual).map(({ name }) => name)).toEqual([
      "kafka",
      "cobol",
      "ddd",
      "git",
    ]);
    expect(actual.loose.map(({ name }) => name)).toEqual(["ddd", "git"]);
  });

  it("names what was merged into a tag, but not the tag itself", () => {
    // when
    const actual = boardOf(VOCABULARY, []);

    // then
    expect(actual.loose[1]).toEqual({
      name: "ddd",
      aliases: ["domain-driven"],
      people: 5,
    });
  });

  it("knows the subject of a tag", () => {
    // given
    const board = boardOf(VOCABULARY, [STREAMING]);

    // then
    expect(subjectOf(board, "kafka")).toBe(3);
    expect(subjectOf(board, "git")).toBeNull();
  });

  it("offers the name most people can be asked about first", () => {
    // when
    const actual = mergeNames(boardOf(VOCABULARY, []).loose);

    // then
    expect(actual).toEqual(["ddd", "kafka", "git"]);
  });

  it.each([
    ["", true],
    ["DD", true],
    ["driven", true],
    ["kafka", false],
  ])("finds a tag by any of its names: %s", (term, expected) => {
    // given
    const tag = { name: "ddd", aliases: ["domain-driven"], people: 5 };

    // then
    expect(isFound(tag, term)).toBe(expected);
  });
});

import { expect, test } from "vitest";

import type {
  TopicLink,
  TopicNode,
} from "@/features/expertise/domain/expertise";
import type { NamedArea } from "@/features/expertise/domain/named-area";
import {
  groupNames,
  groupsFor,
} from "@/features/expertise/ui/named-area-grouping";
import {
  detectNeighbourhoods,
  neighbourhoodNames,
} from "@/features/expertise/ui/topic-neighbourhoods";

function nodes(tags: string[]): TopicNode[] {
  return tags.map((canonicalTag) => ({
    canonicalTag,
    practitionerCount: 1,
    signalCount: 1,
    topHolderShare: 1,
    topHolderName: "Someone",
    presentedCount: 1,
    contributedCount: 0,
    offeredCount: 0,
    lastActivityAt: "2026-08-01T00:00:00Z",
    openToQuestionsCount: 0,
  }));
}

function clique(tags: string[]): TopicLink[] {
  return tags.flatMap((a, i) =>
    tags.slice(i + 1).map((b) => ({ a, b, weight: 1 })),
  );
}

function cluster(prefix: string): string[] {
  return [1, 2, 3, 4, 5, 6].map((n) => `${prefix}${n}`);
}

const A = cluster("a");
const B = cluster("b");
const C = cluster("c");
const TOPICS = nodes([...A, ...B, ...C]);
const LINKS = [...clique(A), ...clique(B), ...clique(C)];

function named(name: string, tags: string[], id = 1): NamedArea {
  return { id, name, tags };
}

test("with no subject named, every detected group has a colour of its own", () => {
  // given
  const detected = detectNeighbourhoods(TOPICS, LINKS);

  // when
  const actual = groupsFor(TOPICS, LINKS, []);

  // then
  expect(detected).toHaveLength(3);
  expect(actual).toStrictEqual(
    detected.map((n, index) => ({
      ...n,
      id: null,
      name: neighbourhoodNames(n).list,
      kind: "neighbourhood",
      strand: { index, count: 3 },
    })),
  );
});

test("a named subject comes first, and what is detected beside it stays quiet", () => {
  // when
  const actual = groupsFor(TOPICS, LINKS, [named("Streaming", A, 7)]);

  // then
  expect(actual.map((g) => [g.kind, g.id, g.strand])).toStrictEqual([
    ["named", 7, { index: 0, count: 1 }],
    ["neighbourhood", null, null],
    ["neighbourhood", null, null],
  ]);
  expect(actual[0]).toMatchObject({ name: "Streaming", tags: A });
});

/** The place in the community's own list is what colours a subject on every other page. */
test("a subject keeps its colour when one before it has no tag on the map", () => {
  // when
  const [actual] = groupsFor(TOPICS, LINKS, [
    named("Gone", ["rust"], 1),
    named("Streaming", A, 2),
  ]);

  // then
  expect(actual!.strand).toStrictEqual({ index: 1, count: 2 });
});

/** The floor is the community's vocabulary, not what naming leaves of it. */
test("naming the largest group keeps every other one, even when what is left is under the vocabulary floor", () => {
  // given
  const small = C.slice(0, 5);
  const topics = nodes([...A, ...B, ...small]);
  const links = [A, B, small].flatMap(clique);

  // when
  const actual = groupsFor(topics, links, [named("Streaming", A)]);

  // then
  expect(actual.map((g) => g.anchor)).toStrictEqual(["a1", "b1", "c1"]);
});

test("a community under the vocabulary floor draws its subjects and detects nothing", () => {
  // given
  const topics = nodes([...A, ...B.slice(0, 5)]);
  const links = clique(A);

  // when
  const actual = groupsFor(topics, links, [named("Named", A.slice(0, 2))]);

  // then
  expect(actual.map((g) => g.name)).toStrictEqual(["Named"]);
});

test("detection runs over the remainder, so no tag sits in two groups", () => {
  const groups = groupsFor(TOPICS, LINKS, [named("Streaming", A)]);
  const everyTag = groups.flatMap((g) => g.tags);

  expect(everyTag).toHaveLength(new Set(everyTag).size);
  expect(new Set(everyTag)).toStrictEqual(new Set([...A, ...B, ...C]));
});

test("a link into a named area does not pull the remainder together", () => {
  const hub = ["hub"];
  const topics = nodes([...hub, ...B, ...C]);
  const spokes = [...B, ...C].map((tag) => ({ a: "hub", b: tag, weight: 9 }));
  const links = [...clique(B), ...clique(C), ...spokes];

  const groups = groupsFor(topics, links, [named("Platform", hub)]);

  expect(groups.map((g) => g.tags.length)).toStrictEqual([1, 6, 6]);
});

test("a named area of one tag is still drawn, where a neighbourhood of one is not", () => {
  const groups = groupsFor(TOPICS, LINKS, [named("Queues", ["c1"])]);

  expect(groups.find((g) => g.kind === "named")).toMatchObject({
    name: "Queues",
    kind: "named",
    tags: ["c1"],
    anchor: "c1",
  });
});

test("a remainder that is one blob leaves the named areas standing alone", () => {
  const groups = groupsFor(TOPICS, LINKS, [
    named("Streaming", A, 1),
    named("Testing", B, 2),
  ]);

  expect(groups.map((g) => [g.name, g.kind])).toStrictEqual([
    ["Streaming", "named"],
    ["Testing", "named"],
  ]);
});

test("a named area keeps only the tags the map draws, and goes when it has none", () => {
  const groups = groupsFor(TOPICS, LINKS, [
    named("Gone", ["rust", "zig"], 1),
    named("Partly", ["a1", "rust"], 2),
  ]);

  expect(groups.filter((g) => g.kind === "named")).toStrictEqual([
    {
      id: 2,
      tags: ["a1"],
      anchor: "a1",
      name: "Partly",
      kind: "named",
      strand: { index: 1, count: 2 },
    },
  ]);
});

test("a named area is anchored on its most linked member, as a neighbourhood is", () => {
  const links = [
    { a: "x", b: "y", weight: 1 },
    { a: "y", b: "z", weight: 1 },
  ];

  const [group] = groupsFor(nodes(["x", "y", "z"]), links, [
    named("Chain", ["x", "y", "z"]),
  ]);

  expect(group!.anchor).toBe("y");
});

test("a named area is called by its own name at every length", () => {
  const names = groupNames({
    tags: ["kafka", "flink", "debezium"],
    anchor: "kafka",
    name: "Data in Motion",
    kind: "named",
    id: 1,
  });

  expect(names).toStrictEqual({
    short: "Data in Motion",
    list: "Data in Motion",
    accessible: "Data in Motion, subject with 3 tags",
  });
});

test("a named area of one agrees its count", () => {
  expect(
    groupNames({
      id: 1,
      tags: ["kafka"],
      anchor: "kafka",
      name: "Q",
      kind: "named",
    }).accessible,
  ).toBe("Q, subject with 1 tag");
});

test("a neighbourhood keeps the names detection gives it", () => {
  const group = { tags: ["kafka", "flink"], anchor: "kafka" };

  expect(
    groupNames({
      ...group,
      id: null,
      name: "around kafka",
      kind: "neighbourhood",
    }),
  ).toStrictEqual(neighbourhoodNames(group));
});

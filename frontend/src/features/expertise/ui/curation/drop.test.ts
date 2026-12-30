import type { CollisionDetection } from "@dnd-kit/core";
import { describe, expect, it } from "vitest";

import {
  dropOn,
  NO_SUBJECT,
  subjectDropId,
  tagBeforeSubject,
  tagDropId,
} from "@/features/expertise/ui/curation/drop";

describe("dropOn", () => {
  it.each([
    [null, null],
    [tagDropId("c:sharp"), { kind: "merge", into: "c:sharp" }],
    [subjectDropId(3), { kind: "put", subject: 3 }],
    [NO_SUBJECT, { kind: "put", subject: null }],
  ])("reads %s", (over, expected) => {
    // when
    const actual = dropOn(over);

    // then
    expect(actual).toEqual(expected);
  });
});

function under(active: string, ids: readonly string[]) {
  const rect = {
    top: 0,
    left: 0,
    right: 10,
    bottom: 10,
    width: 10,
    height: 10,
  };
  const actual = tagBeforeSubject({
    active: { id: active },
    pointerCoordinates: { x: 5, y: 5 },
    droppableRects: new Map(ids.map((id) => [id, rect])),
    droppableContainers: ids.map((id) => ({ id })),
  } as unknown as Parameters<CollisionDetection>[0]);
  return actual.map(({ id }) => id);
}

describe("tagBeforeSubject", () => {
  it("means the tag where a pointer is over a tag in a subject", () => {
    expect(under("tag:git", ["subject:3", "tag:kafka"])).toEqual(["tag:kafka"]);
  });

  it("means the subject where a tag is still over itself", () => {
    expect(under("tag:git", ["subject:3", "tag:git"])).toEqual(["subject:3"]);
  });
});

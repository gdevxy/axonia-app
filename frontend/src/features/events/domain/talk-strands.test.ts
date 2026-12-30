import { describe, expect, it } from "vitest";

import { strandBySlot, talksOf } from "@/features/events/domain/talk-strands";
import { aScheduledSession, aSection, aSlot } from "@/test/session-fixture";

const ofTags = (tags: readonly string[]) => {
  if (tags.includes("react")) return 0;
  return tags.includes("testing") ? 1 : null;
};

function talks(...slots: Parameters<typeof aSlot>[0][]) {
  return talksOf({ sections: [aSection({ slots: slots.map(aSlot) })] });
}

describe("talksOf", () => {
  it("reads the talks of every section in running order", () => {
    // given
    const session = aScheduledSession({
      sections: [
        aSection({ id: 1, slots: [aSlot({ id: 11 })] }),
        aSection({ id: 2, slots: [aSlot({ id: 21 }), aSlot({ id: 22 })] }),
      ],
    });

    // when
    const read = talksOf(session);

    // then
    expect(read.map(({ slot, section }) => [section.id, slot.id])).toEqual([
      [1, 11],
      [2, 21],
      [2, 22],
    ]);
  });
});

describe("strandBySlot", () => {
  it("puts a talk on the strand of its own tags", () => {
    // when
    const strands = strandBySlot(
      talks({ id: 1, tags: ["react"] }, { id: 2, tags: ["testing"] }),
      [0, 1],
      ofTags,
    );

    // then
    expect([...strands]).toEqual([
      [1, 0],
      [2, 1],
    ]);
  });

  it("gives a talk without tags the one strand nobody else claimed", () => {
    // when
    const strands = strandBySlot(
      talks({ id: 1, tags: ["react"] }, { id: 2, tags: [] }),
      [0, 4],
      ofTags,
    );

    // then
    expect(strands.get(2)).toBe(4);
  });

  it("leaves a talk out when several strands could be its own", () => {
    // when
    const strands = strandBySlot(talks({ id: 1, tags: [] }), [2, 3], ofTags);

    // then
    expect(strands.size).toBe(0);
  });

  it("never colours a free place nobody named", () => {
    // when
    const strands = strandBySlot(
      talks({ id: 1, title: null, presenterUserIds: [] }),
      [2],
      ofTags,
    );

    // then
    expect(strands.size).toBe(0);
  });
});

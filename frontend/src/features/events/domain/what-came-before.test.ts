import { describe, expect, it } from "vitest";

import { whatCameBefore } from "@/features/events/domain/what-came-before";
import type {
  GuildStrands,
  ThreadedSession,
} from "@/features/strands/domain/strands";

function session(id: number, strands: number[]): ThreadedSession {
  return {
    id,
    title: `Session ${id}`,
    at: `2026-0${id}-01T10:00:00Z`,
    seriesTimeZone: null,
    state: "HELD",
    talks: strands.map((strand) => ({ strand, count: 1 })),
  };
}

describe("whatCameBefore", () => {
  const guild: GuildStrands = {
    named: false,
    strands: ["tag:react", "tag:kafka", "tag:css", "rest"].map((key) => ({
      key,
      name: key,
      talks: 1,
      lastAt: null,
    })),
    sessions: [
      session(1, [0, 1, 3]),
      session(2, [1, 3]),
      session(3, [0, 1, 2, 3]),
    ],
    matching: { subjects: [], aliases: {} },
  };

  it("finds the last session on each subject, and none for talks without one", () => {
    expect(whatCameBefore(guild, 3)).toEqual([
      {
        strand: 0,
        sessionId: 1,
        at: "2026-01-01T10:00:00Z",
        seriesTimeZone: null,
      },
      {
        strand: 1,
        sessionId: 2,
        at: "2026-02-01T10:00:00Z",
        seriesTimeZone: null,
      },
    ]);
  });

  it("says nothing for the first session of a guild", () => {
    expect(whatCameBefore(guild, 1)).toEqual([]);
  });

  it("says nothing for a session the strands do not hold", () => {
    expect(whatCameBefore(guild, 9)).toEqual([]);
  });
});

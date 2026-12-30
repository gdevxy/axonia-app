import { describe, expect, it } from "vitest";

import {
  currentColumn,
  type GuildStrands,
  isQuiet,
  nerveOf,
  type Strand,
  type ThreadedSession,
} from "@/features/strands/domain/strands";

const strand = (name: string, lastAt: string | null = null): Strand => ({
  key: `tag:${name}`,
  name,
  talks: 1,
  lastAt,
});

const session = (
  id: number,
  state: ThreadedSession["state"],
  talks: ThreadedSession["talks"] = [],
): ThreadedSession => ({
  id,
  title: null,
  at: "2026-11-01T09:00:00Z",
  seriesTimeZone: null,
  state,
  talks,
});

describe("currentColumn", () => {
  it("is the first session still ahead", () => {
    expect(
      currentColumn([
        session(1, "HELD"),
        session(2, "AWAITING"),
        session(3, "PLANNED"),
        session(4, "PLANNED"),
      ]),
    ).toBe(2);
  });

  it("is the last session when nothing is planned", () => {
    expect(currentColumn([session(1, "HELD"), session(2, "HELD")])).toBe(1);
    expect(currentColumn([])).toBe(0);
  });
});

describe("nerveOf", () => {
  const guild: GuildStrands = {
    named: true,
    strands: [strand("Testing"), strand("Design")],
    sessions: [
      session(1, "HELD", [{ strand: 1, count: 2 }]),
      session(2, "PLANNED", [
        { strand: 0, count: 1 },
        { strand: 9, count: 1 },
      ]),
    ],
    matching: { subjects: [], aliases: {} },
  };

  it("makes a column of every session and drops a talk of no known strand", () => {
    expect(nerveOf(guild)).toEqual({
      strands: ["Testing", "Design"],
      columns: [
        [0, 2],
        [1, 0],
      ],
      now: 1,
    });
  });

  it("is none for a guild that never met or has no subject", () => {
    expect(nerveOf({ ...guild, sessions: [] })).toBeNull();
    expect(nerveOf({ ...guild, strands: [] })).toBeNull();
  });
});

describe("isQuiet", () => {
  const now = new Date("2026-12-29T09:00:00Z");

  it.each([
    ["last month", "2026-11-29T09:00:00Z", false],
    ["in spring", "2026-04-01T09:00:00Z", true],
    ["never", null, false],
  ])("for a subject talked about %s", (_, lastAt, quiet) => {
    expect(isQuiet(strand("Testing", lastAt), now)).toBe(quiet);
  });
});

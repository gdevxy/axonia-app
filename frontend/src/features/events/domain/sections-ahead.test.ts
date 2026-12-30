import { expect, it } from "vitest";

import type { ScheduleEntry } from "@/features/events/domain/schedule";
import { sectionsAhead } from "@/features/events/domain/sections-ahead";

const NOW = new Date("2026-05-01T10:00:00Z");

function entry(
  id: number,
  scheduledAt: string,
  over: Partial<ScheduleEntry> = {},
): ScheduleEntry {
  return {
    sessionId: id,
    status: "SCHEDULED",
    virtual: false,
    displayTitle: `Session ${id}`,
    scheduledAt,
    sections: [{ id: id * 10, sessionId: id, slots: [] }],
    ...over,
  } as unknown as ScheduleEntry;
}

it("offers the sections of sessions still ahead, soonest first", () => {
  // given
  const entries = [
    entry(3, "2026-06-01T10:00:00Z"),
    entry(2, "2026-05-10T10:00:00Z"),
    entry(1, "2026-04-01T10:00:00Z"),
    entry(4, "2026-05-20T10:00:00Z", { status: "CANCELLED" }),
  ];

  // when
  const places = sectionsAhead(entries, NOW);

  // then
  expect(places.map(({ sessionName }) => sessionName)).toEqual([
    "Session 2",
    "Session 3",
  ]);
});

it("offers nothing on an occurrence that is only projected", () => {
  // given
  const ghost = entry(9, "2026-05-10T10:00:00Z", {
    sessionId: null,
    virtual: true,
    sections: [
      { id: null, sessionId: null, slots: [] },
    ] as unknown as ScheduleEntry["sections"],
  });

  // then
  expect(sectionsAhead([ghost], NOW)).toEqual([]);
});

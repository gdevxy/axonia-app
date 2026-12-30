import { renderHook } from "@testing-library/react";
import { expect, it, vi } from "vitest";

import { strandRgb } from "@/components/nerve/spectrum";
import type { ScheduleEntry } from "@/features/events/domain/schedule";
import { useMonthThreads } from "@/features/events/ui/month-threads";
import {
  entryKnot,
  useTimelineThreads,
} from "@/features/events/ui/timeline/timeline-threads";

vi.mock("@/features/strands/api/use-strands-of-session", () => ({
  useStrandsOfSession: () => (sessionId: number | null) =>
    ({
      1: [
        { index: 0, count: 3 },
        { index: 2, count: 3 },
      ],
      2: [{ index: 1, count: 3 }],
    })[sessionId ?? 0] ?? [],
}));

const entry = (more: Partial<ScheduleEntry>) =>
  ({
    sessionId: null,
    seriesId: null,
    occurrenceDate: null,
    scheduledAt: null,
    ...more,
  }) as ScheduleEntry;

it("names a date of a series that has no session yet by its day", () => {
  // when / then
  expect(entryKnot(entry({ sessionId: 4 }))).toBe("session-4");
  expect(entryKnot(entry({ seriesId: 3, occurrenceDate: "2026-12-30" }))).toBe(
    "occurrence-3-2026-12-30",
  );
  expect(entryKnot(entry({ scheduledAt: "2026-12-30T10:00:00Z" }))).toBe(
    "occurrence-none-2026-12-30T10:00:00Z",
  );
  expect(entryKnot(entry({}))).toBe("occurrence-none-");
});

it("runs each session's subjects on to the next stop, over today", () => {
  // given
  const held = [entry({ sessionId: 1 })];
  const ahead = [entry({ sessionId: 2 }), entry({ sessionId: 9 })];

  // when
  const { result } = renderHook(() => useTimelineThreads("guild", held, ahead));

  // then
  expect(result.current.map(({ id }) => id)).toEqual([
    "session-1-today-0",
    "session-1-today-2",
    "today-session-2-1",
    "session-2-session-9-1",
  ]);
  expect(result.current[2]?.rgb).toEqual(strandRgb(1, 3, false));
});

it("runs a quiet thread where neither stop has a subject", () => {
  // when
  const { result } = renderHook(() =>
    useTimelineThreads("guild", [], [entry({ sessionId: 9 })]),
  );

  // then
  expect(result.current.map(({ id }) => id)).toEqual(["today-session-9-none"]);
});

it("runs across a week and comes down to the next", () => {
  // given
  const cells = Array.from({ length: 14 }, (_, day) => ({
    isoDate: `day-${day}`,
    inMonth: true,
  }));
  const byDate = new Map([
    ["day-1", [entry({ sessionId: 1 })]],
    ["day-4", [entry({ sessionId: 2 })]],
    ["day-9", [entry({ sessionId: 9 })]],
  ]);

  // when
  const { result } = renderHook(() => useMonthThreads("guild", cells, byDate));

  // then
  const { threads, strandOf } = result.current;
  expect(threads.map(({ from, to }) => [from, to])).toEqual([
    [
      { knot: "session-1", side: "right" },
      { knot: "session-2", side: "left" },
    ],
    [
      { knot: "session-2", side: "bottom" },
      { knot: "session-9", side: "top" },
    ],
  ]);
  expect(strandOf(entry({ sessionId: 1 }))).toEqual({ index: 0, count: 3 });
  expect(strandOf(entry({}))).toBeNull();
});

import { describe, expect, it } from "vitest";

import {
  columnOfStop,
  currentStop,
  placeOfSession,
  stopsOf,
  swipeDirection,
  yearMarks,
} from "@/features/community/domain/time-travel";
import type { ThreadedSession } from "@/features/strands/domain/strands";
import { aScheduleEntry } from "@/test/session-fixture";

function session(
  id: number,
  at: string,
  state: ThreadedSession["state"] = "HELD",
): ThreadedSession {
  return {
    id,
    title: `Session ${id}`,
    at,
    seriesTimeZone: null,
    state,
    talks: [],
  };
}

const ghost = (scheduledAt: string | null) =>
  aScheduleEntry({ virtual: true, sessionId: null, scheduledAt });

const HELD = session(1, "2026-01-10T10:00:00Z");
const PLANNED = session(2, "2026-03-10T10:00:00Z", "PLANNED");

const idsOf = (stops: readonly { id: number | null }[]) =>
  stops.map(({ id }) => id);

describe("stopsOf", () => {
  it("puts the next projected date before a session planned later", () => {
    expect(
      idsOf(stopsOf([HELD, PLANNED], [ghost("2026-02-10T10:00:00Z")])),
    ).toEqual([1, null, 2]);
  });

  it("leaves a projected date out when a session is planned before it", () => {
    expect(
      idsOf(stopsOf([HELD, PLANNED], [ghost("2026-04-10T10:00:00Z")])),
    ).toEqual([1, 2]);
  });

  it("ends the line with the projected date when nothing is planned", () => {
    expect(idsOf(stopsOf([HELD], [ghost("2026-02-10T10:00:00Z")]))).toEqual([
      1,
      null,
    ]);
  });

  it("adds nothing for the date the last session already stands on", () => {
    expect(idsOf(stopsOf([HELD], [ghost(HELD.at)]))).toEqual([1]);
  });

  it("adds nothing for a schedule without a dated projection", () => {
    expect(idsOf(stopsOf([HELD], [ghost(null), aScheduleEntry()]))).toEqual([
      1,
    ]);
  });
});

describe("currentStop", () => {
  it("is the first session still ahead", () => {
    expect(currentStop(stopsOf([HELD, PLANNED], []))).toBe(1);
  });

  it("is the last session when none is ahead", () => {
    expect(currentStop(stopsOf([HELD, { ...HELD, id: 5 }], []))).toBe(1);
  });

  it("is the start of an empty line", () => {
    expect(currentStop([])).toBe(0);
  });
});

describe("placeOfSession", () => {
  const stops = stopsOf([HELD, PLANNED], []);

  it("stands at the session that was asked for", () => {
    expect(placeOfSession(stops, 1)).toBe(0);
  });

  it("stands at what comes next for a session that is not on the line", () => {
    expect(placeOfSession(stops, 99)).toBe(1);
    expect(placeOfSession(stops, null)).toBe(1);
  });
});

describe("columnOfStop", () => {
  it("skips a projected date, which the nerve does not draw", () => {
    // given
    const stops = stopsOf([HELD, PLANNED], [ghost("2026-02-10T10:00:00Z")]);

    // then
    expect(stops.map((_, place) => columnOfStop(stops, place))).toEqual([
      0, 1, 1,
    ]);
  });
});

describe("yearMarks", () => {
  it("marks where each year starts along the line", () => {
    // given
    const stops = stopsOf(
      [
        session(1, "2025-02-01T10:00:00Z"),
        session(2, "2025-09-01T10:00:00Z"),
        session(3, "2026-02-01T10:00:00Z"),
        session(4, "2026-03-01T10:00:00Z"),
      ],
      [],
    );

    // then
    expect(yearMarks(stops)).toEqual([
      { year: 2025, at: 0 },
      { year: 2026, at: 0.5 },
    ]);
  });

  it("counts midnight on New Year's Day in Zurich as the new year", () => {
    // given
    const newYear = {
      ...session(1, "2025-12-31T23:00:00Z"),
      seriesTimeZone: "Europe/Zurich",
    };

    // then
    expect(yearMarks(stopsOf([newYear], []))).toEqual([{ year: 2026, at: 0 }]);
  });

  it("drops a year that would print over the next one", () => {
    // given
    const sessions = Array.from({ length: 40 }, (_, place) =>
      session(place + 1, `${place === 0 ? 2025 : 2026}-02-01T10:00:00Z`),
    );

    // then
    expect(yearMarks(stopsOf(sessions, []))).toEqual([
      { year: 2026, at: 1 / 40 },
    ]);
  });
});

describe("swipeDirection", () => {
  it.each([
    [-90, 10, 1],
    [90, 10, -1],
    [-30, 0, null],
    [-90, 80, null],
  ])("reads %i across and %i down as %s", (x, y, way) => {
    expect(swipeDirection(x, y)).toBe(way);
  });
});

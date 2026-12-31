import { describe, expect, it } from "vitest";

import {
  columnOfStop,
  currentStop,
  placeOfSession,
  stopsOf,
  swipeDirection,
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

import { describe, expect, it } from "vitest";

import type { Stop } from "@/features/community/domain/time-travel";
import {
  isInWindow,
  type TimeMark,
  timeMarks,
  windowAround,
} from "@/features/community/domain/time-window";

const DAY_MS = 24 * 60 * 60 * 1000;

const stopAt = (at: string, seriesTimeZone: string | null = null): Stop => ({
  id: 1,
  title: null,
  at,
  seriesTimeZone,
  state: "HELD",
  talks: [],
  projected: null,
});

const every = (days: number, count: number): Stop[] =>
  Array.from({ length: count }, (_, place) =>
    stopAt(
      new Date(Date.UTC(2023, 0, 11, 10) + place * days * DAY_MS).toISOString(),
    ),
  );

const monthly = (count: number, year = 2025, month = 0): Stop[] =>
  Array.from({ length: count }, (_, place) =>
    stopAt(new Date(Date.UTC(year, month + place, 11, 10)).toISOString()),
  );

describe("windowAround", () => {
  it("shows the last year of a guild that stands at its newest session", () => {
    expect(windowAround(every(7, 200), 199)).toEqual({ from: 147, to: 199 });
  });

  it("shows the first year at the oldest session", () => {
    expect(windowAround(every(7, 200), 0)).toEqual({ from: 0, to: 52 });
  });

  it("puts a session in the middle of its year otherwise", () => {
    expect(windowAround(every(7, 200), 100)).toEqual({ from: 74, to: 126 });
  });

  it("keeps twelve sessions in sight where a year holds fewer", () => {
    expect(windowAround(every(90, 40), 39)).toEqual({ from: 28, to: 39 });
    expect(windowAround(every(90, 40), 0)).toEqual({ from: 0, to: 11 });
    const { from, to } = windowAround(every(90, 40), 20);
    expect(to - from).toBe(11);
    expect(isInWindow({ from, to }, 20)).toBe(true);
  });

  it("shows everything there is of a young guild", () => {
    expect(windowAround(every(90, 5), 2)).toEqual({ from: 0, to: 4 });
    expect(windowAround(every(7, 1), 0)).toEqual({ from: 0, to: 0 });
  });

  it("holds the place even where the sessions are out of order", () => {
    const stops = [...every(7, 60), stopAt("2020-01-01T10:00:00Z")];
    expect(isInWindow(windowAround(stops, 60), 60)).toBe(true);
    expect(isInWindow(windowAround(stops, 30), 30)).toBe(true);
  });
});

const labelOf = ({ month, year }: TimeMark) =>
  year === null ? month : `${month} ${String(year)}`;

describe("timeMarks", () => {
  it("names every other month of a monthly year, and the year where it turns", () => {
    expect(timeMarks(monthly(13, 2026)).map(labelOf)).toEqual([
      "Jan 2026",
      "Mar",
      "May",
      "Jul",
      "Sept",
      "Nov",
      "Jan 2027",
    ]);
  });

  it("stands each mark beneath the first session of its month", () => {
    expect(
      timeMarks([
        stopAt("2025-02-01T10:00:00Z"),
        stopAt("2025-02-15T10:00:00Z"),
        stopAt("2026-02-01T10:00:00Z"),
        stopAt("2026-03-01T10:00:00Z"),
      ]),
    ).toEqual([
      { month: "Feb", year: 2025, at: 0.125 },
      { month: "Feb", year: 2026, at: 0.625 },
      { month: "Mar", year: null, at: 0.875 },
    ]);
  });

  it("counts midnight on New Year's Day in Zurich as the new year", () => {
    expect(
      timeMarks([stopAt("2025-12-31T23:00:00Z", "Europe/Zurich")]),
    ).toEqual([{ month: "Jan", year: 2026, at: 0.5 }]);
  });

  it("drops a year that would print over the next one", () => {
    const [mark] = timeMarks(monthly(13, 2025, 11));
    expect(mark).toMatchObject({ month: "Jan", year: 2026 });
  });
});

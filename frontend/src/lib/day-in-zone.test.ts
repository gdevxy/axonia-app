import { describe, expect, it } from "vitest";

import { dayInZone, yearInZone } from "@/lib/day-in-zone";

const DAY = { day: "numeric", month: "long" } as const;

describe("dayInZone", () => {
  it("reads midnight in Zurich as the day it is there", () => {
    expect(
      dayInZone("2026-11-03T23:00:00Z", "Europe/Zurich", "en-GB", DAY),
    ).toBe("4 November");
  });

  it("reads an instant without a zone on the reader's own clock", () => {
    // The suite is pinned to Los Angeles.
    expect(dayInZone("2026-11-04T02:00:00Z", null, "en-GB", DAY)).toBe(
      "3 November",
    );
  });
});

describe("yearInZone", () => {
  it("is already the next year in Zurich before midnight in UTC", () => {
    expect(yearInZone("2026-12-31T23:00:00Z", "Europe/Zurich")).toBe(2027);
  });
});

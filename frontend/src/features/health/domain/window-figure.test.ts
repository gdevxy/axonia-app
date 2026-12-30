import { describe, expect, it } from "vitest";

import type { HealthSnapshot } from "@/features/health/domain/health";
import { snapshotFixture } from "@/features/health/domain/snapshot-fixture";
import { gapsOf, windowFigure } from "@/features/health/domain/window-figure";

function figureOf(
  nextSessionAt: string | null,
  overrides: Partial<HealthSnapshot> = {},
) {
  const snapshot = snapshotFixture(overrides);
  return windowFigure({
    ...snapshot,
    cadence: { ...snapshot.cadence, nextSessionAt },
  });
}

describe("windowFigure", () => {
  it("splits the window into twelve stretches with their counts", () => {
    // when
    const { buckets } = figureOf(null);

    // then
    expect(buckets).toHaveLength(12);
    expect(buckets[1]).toMatchObject({
      talks: 5,
      people: 8,
      attended: 9,
      joins: 0,
    });
  });

  it("draws the talks under the session they were given at", () => {
    // given - 45 days of 90 is the middle, 11.25 days one eighth
    const heldSessionDates = ["2026-09-25T12:00:00Z"];

    // when
    const { buckets, occasions } = figureOf(null, { heldSessionDates });

    // then
    expect(occasions).toEqual([{ at: 0.5, sessions: 1 }]);
    expect(buckets[6]?.talksAt).toBe(0.5);
    expect(buckets[0]?.talksAt).toBeCloseTo(0.5 / 12);
  });

  it("leaves out a date from outside the window", () => {
    // when
    const { occasions } = figureOf(null, {
      heldSessionDates: ["2025-01-01T12:00:00Z", "2026-12-24T12:00:00Z"],
    });

    // then
    expect(occasions).toEqual([]);
  });

  it("makes one occasion of sessions held within a day of each other", () => {
    // when
    const figure = figureOf(null, {
      heldSessionDates: [
        "2026-09-25T12:00:00Z",
        "2026-09-25T12:00:00Z",
        "2026-09-25T18:00:00Z",
        "2026-10-02T12:00:00Z",
      ],
    });

    // then
    expect(figure.occasions.map(({ sessions }) => sessions)).toEqual([3, 1]);
    expect(gapsOf(figure).map(({ days }) => days)).toEqual([7]);
  });

  it("keeps the next session at its distance while that fits", () => {
    // when - 9 days ahead of a 90 day window
    const { today, next } = figureOf("2026-11-18T12:00:00Z");

    // then
    expect(today).toBeCloseTo(1 / 1.1);
    expect(next?.at).toBeCloseTo(1);
    expect(next?.beyond).toBe(false);
  });

  it("holds a far session at the edge and says it lies beyond", () => {
    // when
    const { today, next } = figureOf("2027-06-01T12:00:00Z");

    // then
    expect(today).toBeCloseTo(1 / 1.22);
    expect(next?.at).toBeCloseTo(1);
    expect(next?.beyond).toBe(true);
  });

  it("has nothing ahead when no session is scheduled", () => {
    // when
    const { next } = figureOf(null);

    // then
    expect(next).toBeNull();
  });
});

describe("gapsOf", () => {
  it("reads the days between consecutive sessions", () => {
    // when
    const gaps = gapsOf(figureOf(null));

    // then
    expect(gaps.map((gap) => gap.days)).toEqual([32, 32]);
  });
});

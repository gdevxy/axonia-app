import { describe, expect, it } from "vitest";

import {
  dayLabel,
  distanceAndDay,
  distanceLabel,
  hoursLabel,
  occurrenceWhen,
} from "@/features/events/ui/session-when";
import {
  aScheduledSession,
  aScheduleEntry,
  aSection,
  aSlot,
} from "@/test/session-fixture";

const BEFORE = new Date("2026-08-12T18:00:00Z");

describe("hoursLabel", () => {
  it("spans the booked length on the community's clock", () => {
    expect(hoursLabel(aScheduledSession(), BEFORE)).toBe("20:00 to 21:00");
  });

  it("spans what a held session ran, not what it was booked for", () => {
    // given
    const session = aScheduledSession({
      status: "HELD",
      sections: [aSection({ durationMinutes: null, slots: [aSlot()] })],
    });

    // then
    expect(hoursLabel(session, new Date("2026-08-20T18:00:00Z"))).toBe(
      "20:00 to 20:20",
    );
  });

  it("states the start alone when nothing says how long", () => {
    expect(
      hoursLabel(aScheduledSession({ durationMinutes: null }), BEFORE),
    ).toBe("20:00");
  });

  it("invents no hour for a session without one", () => {
    expect(hoursLabel(aScheduledSession({ hasTime: false }), BEFORE)).toBe(
      "time to be confirmed",
    );
  });
});

describe("dayLabel", () => {
  it("names the year only when it is another one", () => {
    expect(dayLabel(aScheduledSession(), BEFORE)).not.toContain("2026");
    expect(
      dayLabel(aScheduledSession(), new Date("2027-01-05T10:00:00Z")),
    ).toContain("2026");
  });
});

describe("distanceLabel", () => {
  it("tells how long ago a held session was", () => {
    // when
    const label = distanceLabel(
      aScheduledSession({ status: "HELD" }),
      new Date("2026-08-18T18:00:00Z"),
    );

    // then
    expect(label).toContain("3 days ago");
  });

  it("counts the days to a session ahead", () => {
    expect(distanceLabel(aScheduledSession(), BEFORE)).toMatch(/3 days/);
  });
});

describe("distanceAndDay", () => {
  it("adds the day to a distance counted in days", () => {
    expect(distanceAndDay(aScheduledSession(), BEFORE)).toBe(
      `In 3 days, ${dayLabel(aScheduledSession(), BEFORE)}`,
    );
  });

  it("leaves the day unsaid when it is today", () => {
    expect(
      distanceAndDay(aScheduledSession(), new Date("2026-08-15T08:00:00Z")),
    ).toBe("Later today");
  });
});

describe("occurrenceWhen", () => {
  it("reads the day and the hour on the clock of the series", () => {
    expect(occurrenceWhen(aScheduleEntry()).split(", ").at(-1)).toBe("20:00");
  });

  it("says when no hour was chosen", () => {
    expect(occurrenceWhen(aScheduleEntry({ hasTime: false }))).toMatch(
      /, time to be confirmed$/,
    );
  });
});

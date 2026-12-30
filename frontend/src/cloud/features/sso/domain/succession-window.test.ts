import { afterAll, beforeAll, describe, expect, it } from "vitest";

import type { ConnectionSuccession } from "@/cloud/features/sso/domain/connection-succession";
import {
  endOfDayUtc,
  residualIsStillRunning,
  windowDay,
} from "@/cloud/features/sso/domain/succession-window";

/**
 * Driven from a zone **east** of UTC, which the rest of the suite cannot do.
 *
 * `vite.config.ts` pins `TZ` to `America/Los_Angeles` for the whole run, deliberately and for a
 * different regression: a date-only ISO parses as UTC midnight, so rendering the day before only
 * surfaces west of UTC. The defect here is the mirror image - the last instant of a day renders as
 * the next one east of UTC - so a suite pinned west of it is blind to it however many drives are
 * written. This file therefore moves the zone itself and puts it back, and the assertions below are
 * on the rendered day rather than on the formatter's options: an administrator in Zurich reads a
 * date, not an `Intl` option bag.
 */
const PINNED = process.env.TZ;

beforeAll(() => {
  process.env.TZ = "Europe/Zurich";
});

afterAll(() => {
  process.env.TZ = PINNED;
});

describe("a succession window's end", () => {
  it("reads back as the day it was picked, east of UTC", () => {
    expect(windowDay(endOfDayUtc("2026-12-01"))).toBe("1 December 2026");
  });

  // The whole point of moving the zone: the same value under the viewer's own zone is the next day.
  it("would be the day after if it were read in the viewer's zone", () => {
    const viewersZone = new Intl.DateTimeFormat("en-GB", { dateStyle: "long" });

    expect(viewersZone.format(new Date(endOfDayUtc("2026-12-01")))).toBe(
      "2 December 2026",
    );
  });

  it("takes the day as the last instant of itself", () => {
    expect(endOfDayUtc("2027-08-01")).toBe("2027-08-01T23:59:59Z");
  });

  it("prints an instant nothing can read as it came", () => {
    expect(windowDay("whenever")).toBe("whenever");
  });
});

const NOW = new Date("2026-10-20T12:00:00Z");

function succession(over: Partial<ConnectionSuccession>): ConnectionSuccession {
  return {
    predecessorConnectionId: null,
    predecessorDisplayName: null,
    closesAt: "2026-12-01T23:59:59Z",
    closedAt: "2026-10-12T12:00:00Z",
    open: false,
    rewrites: {},
    matchedCount: 3,
    matchesPurged: false,
    ...over,
  };
}

describe("what a close could not reach", () => {
  it("is still running while a declared domain has stopped routing", () => {
    expect(
      residualIsStillRunning(
        succession({}),
        ["new.ch", "stopped.ch"],
        ["new.ch"],
        NOW,
      ),
    ).toBe(true);
  });

  it("is nothing where every declared domain routes", () => {
    expect(
      residualIsStillRunning(succession({}), ["new.ch"], ["new.ch"], NOW),
    ).toBe(false);
  });

  // An open window is not a residual. Every provider is matching, which is what the customer asked
  // for, and saying a lapsed domain "goes on matching" would describe the feature as a defect.
  it("is nothing while the window is still open", () => {
    expect(
      residualIsStillRunning(
        succession({ closedAt: null, open: true }),
        ["new.ch", "stopped.ch"],
        ["new.ch"],
        NOW,
      ),
    ).toBe(false);
  });

  it("is over once the end the window was given has passed", () => {
    expect(
      residualIsStillRunning(
        succession({ closesAt: "2026-10-01T23:59:59Z" }),
        ["new.ch", "stopped.ch"],
        ["new.ch"],
        NOW,
      ),
    ).toBe(false);
  });

  it("cannot be dated on a window that never carried an end", () => {
    expect(
      residualIsStillRunning(
        succession({ closesAt: null }),
        ["new.ch", "stopped.ch"],
        ["new.ch"],
        NOW,
      ),
    ).toBe(false);
  });
});

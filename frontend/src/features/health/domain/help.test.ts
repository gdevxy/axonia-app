import { describe, expect, it } from "vitest";

import type { HelpRights, OpenWork } from "@/features/health/domain/help";
import {
  payoffHelp,
  rhythmHelp,
  stageHelp,
} from "@/features/health/domain/help";

const BASE = "/communities/ring";
const NEXT = "2026-12-04T17:00:00Z";

function work(overrides: Partial<OpenWork> = {}): OpenWork {
  return { upcoming: null, unclosed: [], withoutResources: [], ...overrides };
}

const ALL: HelpRights = { takePart: true, schedule: true, close: true };
const NONE: HelpRights = { takePart: false, schedule: false, close: false };

describe("stageHelp", () => {
  it("sends to the next session while it has a free place", () => {
    // given
    const upcoming = { id: 7, at: NEXT, freePlaces: 1 };

    // when
    const help = stageHelp(BASE, work({ upcoming }), ALL);

    // then
    expect(help).toEqual({
      text: "The session on 4 Dec has 1 free place.",
      action: {
        label: "Fill a free place",
        to: "/communities/ring/sessions/7",
      },
    });
  });

  it.each([null, { id: 7, at: NEXT, freePlaces: 0 }])(
    "asks for a talk when no place is free",
    (upcoming) => {
      // when
      const help = stageHelp(BASE, work({ upcoming }), ALL);

      // then
      expect(help?.action?.to).toBe("/communities/ring/backlog");
    },
  );
});

describe("rhythmHelp", () => {
  it("closes the latest unclosed session before anything else", () => {
    // given
    const unclosed = [
      { id: 5, at: "2026-10-28T17:00:00Z" },
      { id: 4, at: "2026-09-26T17:00:00Z" },
    ];

    // when
    const help = rhythmHelp(BASE, work({ unclosed }), null, ALL);

    // then
    expect(help).toEqual({
      text: "2 past sessions are not closed yet.",
      action: { label: "Close 28 Oct", to: "/communities/ring/sessions/5" },
    });
  });

  it("schedules a session when nothing is ahead", () => {
    // when
    const help = rhythmHelp(BASE, work(), null, ALL);

    // then
    expect(help?.action?.to).toBe("/communities/ring/schedule");
  });

  it("asks for nothing when everything is closed and a session is ahead", () => {
    // when
    const help = rhythmHelp(BASE, work(), NEXT, ALL);

    // then
    expect(help).toBeNull();
  });
});

describe("payoffHelp", () => {
  it("sends to the latest session that left nothing in the Library", () => {
    // given
    const withoutResources = [{ id: 4, at: "2026-09-26T17:00:00Z" }];

    // when
    const help = payoffHelp(BASE, work({ withoutResources }), ALL);

    // then
    expect(help).toEqual({
      text: "1 recent session has talks and nothing in the Library.",
      action: { label: "Add to 26 Sep", to: "/communities/ring/sessions/4" },
    });
  });

  it("asks for nothing when every session left something", () => {
    // when
    const help = payoffHelp(BASE, work(), ALL);

    // then
    expect(help).toBeNull();
  });
});

describe("without the right to act", () => {
  const unclosed = [{ id: 5, at: "2026-10-28T17:00:00Z" }];
  const upcoming = { id: 7, at: NEXT, freePlaces: 1 };

  it.each([
    [
      "a free place",
      stageHelp(BASE, work({ upcoming }), NONE),
      "The session on 4 Dec has 1 free place.",
    ],
    [
      "an unclosed session",
      rhythmHelp(BASE, work({ unclosed }), null, { ...ALL, close: false }),
      "1 past session is not closed yet.",
    ],
    [
      "an empty calendar",
      rhythmHelp(BASE, work(), null, { ...ALL, schedule: false }),
      "Nothing is ahead. One date keeps the rhythm.",
    ],
    [
      "a session that left nothing",
      payoffHelp(BASE, work({ withoutResources: unclosed }), NONE),
      "1 recent session has talks and nothing in the Library.",
    ],
  ])("states %s and offers nothing", (_, help, text) => {
    expect(help).toEqual({ text, action: null });
  });

  it("invites nobody who cannot ask for a talk", () => {
    expect(stageHelp(BASE, work(), NONE)).toBeNull();
  });
});

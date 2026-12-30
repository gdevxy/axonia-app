import { describe, expect, it } from "vitest";

import { FOLLOWED_SUBJECT, FOLLOWED_TALKS, monthAt, STORY } from "./story-data";

describe("the invented guild", () => {
  it("really had a talk on the followed subject in each session that is named", () => {
    // when
    const given = STORY.columns.flatMap((weights, session) =>
      (weights[FOLLOWED_SUBJECT] ?? 0) > 0 ? [session] : [],
    );

    // then
    expect(FOLLOWED_TALKS.map(({ session }) => session)).toEqual(given);
  });

  it.each([
    [-1, "January"],
    [0, "January"],
    [0.5, "July"],
    [1, "December"],
  ])("reaches a month at a share of %s of the year", (share, month) => {
    expect(monthAt(share)).toBe(month);
  });
});

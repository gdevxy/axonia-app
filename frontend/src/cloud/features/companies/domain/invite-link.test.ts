import { describe, expect, it } from "vitest";

import { daysLeft, liveLink } from "./invite-link";

const NOW = new Date("2027-01-10T12:00:00Z");
const until = (expiresAt: string) => ({ code: "abc", expiresAt });

describe("the days an invite link has left", () => {
  it.each([
    ["2027-01-17T12:00:00Z", 7],
    ["2027-01-13T11:00:00Z", 3],
    ["2027-01-10T13:00:00Z", 1],
    ["2027-01-17T12:00:05Z", 7],
  ])("counts the running day until %s", (expiresAt, expected) => {
    // when
    const actual = daysLeft(until(expiresAt), NOW);

    // then
    expect(actual).toBe(expected);
  });

  it("counts those of a new link when there is none", () => {
    // when
    const actual = daysLeft(null, NOW);

    // then
    expect(actual).toBe(7);
  });
});

describe("a live link", () => {
  it("is none once it has expired", () => {
    // when
    const actual = liveLink(until("2027-01-10T11:59:00Z"), NOW);

    // then
    expect(actual).toBeNull();
  });

  it("is the link while it works", () => {
    // given
    const link = until("2027-01-11T12:00:00Z");

    // when
    const actual = liveLink(link, NOW);

    // then
    expect(actual).toBe(link);
  });
});

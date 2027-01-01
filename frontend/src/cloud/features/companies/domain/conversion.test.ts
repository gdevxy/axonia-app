import { describe, expect, it } from "vitest";

import {
  arrivedLast,
  type Candidate,
  isNew,
  matching,
  requestOf,
  rosterOf,
  withChangedMembers,
  withMarkToggled,
} from "./conversion";

const person = (userId: string, displayName = userId): Candidate => ({
  userId,
  displayName,
  avatarUrl: null,
  joinedAt: "2026-10-04T10:00:00Z",
  owner: false,
});
const [amara, jonas, late] = [person("amara"), person("jonas"), person("late")];

describe("the roster of a conversion", () => {
  it("names everybody shown and only the marked as removed", () => {
    // given
    const roster = withMarkToggled(rosterOf([amara, jonas]), "jonas");

    // when
    const actual = requestOf(roster);

    // then
    expect(actual).toEqual({ seen: ["amara", "jonas"], removed: ["jonas"] });
  });

  it("takes a mark back", () => {
    // given
    const marked = withMarkToggled(rosterOf([amara]), "amara");

    // when
    const actual = requestOf(withMarkToggled(marked, "amara"));

    // then
    expect(actual.removed).toEqual([]);
  });

  it("keeps the marks when the members changed, and knows who is new", () => {
    // given
    const roster = withMarkToggled(rosterOf([amara, jonas]), "jonas");

    // when
    const actual = withChangedMembers(roster, [late, amara, jonas]);

    // then
    expect(requestOf(actual).removed).toEqual(["jonas"]);
    expect(isNew(actual, "late")).toBe(true);
    expect(isNew(actual, "amara")).toBe(false);
    expect(arrivedLast(actual)).toEqual([late]);
  });

  it("names nobody as removed who has left since", () => {
    // given
    const roster = withMarkToggled(rosterOf([amara, jonas]), "jonas");

    // when
    const actual = requestOf(withChangedMembers(roster, [amara]));

    // then
    expect(actual).toEqual({ seen: ["amara"], removed: [] });
  });

  it("keeps somebody new after a second change", () => {
    // given
    const once = withChangedMembers(rosterOf([amara]), [late, amara]);

    // when
    const actual = withChangedMembers(once, [jonas, late, amara]);

    // then
    expect(isNew(actual, "late")).toBe(true);
    expect(arrivedLast(actual)).toEqual([jonas]);
  });

  it("finds people by a part of their name", () => {
    // when
    const actual = matching(
      [person("1", "Amara Chen"), person("2", "Jonas Lind")],
      " CHEN ",
    );

    // then
    expect(actual.map(({ userId }) => userId)).toEqual(["1"]);
  });
});

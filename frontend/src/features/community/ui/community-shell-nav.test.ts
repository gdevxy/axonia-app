import { describe, expect, it } from "vitest";

import {
  communityPlaces,
  communityTabs,
  placeOf,
  subPlaces,
  withCapture,
} from "@/features/community/ui/community-shell-nav";

const BASE = "/communities/guild";
const NOBODY = { health: false, curation: false, mentoring: false };
const LEADER = { health: true, curation: true, mentoring: true };
const labels = (items: ReadonlyArray<object>) =>
  items.map((item) => ("label" in item ? item.label : undefined));

describe("the places of a community", () => {
  it("ends with Health for whoever may read it", () => {
    expect(labels(communityPlaces(BASE, NOBODY))).toEqual([
      "Home",
      "Sessions",
      "Subjects",
      "Library",
      "Ideas",
      "People",
    ]);
    expect(labels(communityPlaces(BASE, LEADER)).at(-1)).toBe("Health");
  });

  it.each([
    ["schedule", "Sessions"],
    ["sessions/41", "Sessions"],
    ["series/7/occurrences/2026-08-13", "Sessions"],
    ["learning", "Subjects"],
    ["expertise/curation", "Subjects"],
    ["settings/members", "People"],
    ["mentoring", "People"],
  ])("files %s under %s", (path, place) => {
    expect(
      placeOf(communityPlaces(BASE, LEADER), `${BASE}/${path}`)?.label,
    ).toBe(place);
  });

  it.each(["", "/edit", "/me/impact", "/library-types"])(
    "files %s under no place",
    (path) => {
      expect(
        placeOf(communityPlaces(BASE, LEADER), `${BASE}${path}`),
      ).toBeUndefined();
    },
  );
});

describe("the tabs at the foot of a phone", () => {
  it("hold Capture in the middle", () => {
    // given
    const tabs = communityTabs(communityPlaces(BASE, NOBODY), BASE);

    // when
    const actual = withCapture(tabs, "capture");

    // then
    expect(actual.map(({ kind }) => kind)).toEqual([
      "link",
      "link",
      "link",
      "action",
      "link",
      "menu",
    ]);
  });

  it("light More while a place behind it is open", () => {
    // given
    const places = communityPlaces(BASE, LEADER);

    // when
    const more = (path: string) => communityTabs(places, path).at(-1);

    // then
    expect(labels(communityTabs(places, BASE))).toEqual([
      "Home",
      "Sessions",
      "Subjects",
      "Library",
      "More",
    ]);
    expect(more(`${BASE}/health`)).toMatchObject({ isActive: true });
    expect(more(`${BASE}/library`)).toMatchObject({ isActive: false });
  });
});

describe("the pages that share a place", () => {
  const at = (path: string, search = "") => ({
    pathname: `${BASE}/${path}`,
    search,
  });
  const open = (path: string, search = "") =>
    subPlaces(BASE, LEADER, at(path, search))
      .filter(({ current }) => current)
      .map(({ label }) => label);

  it("offers a leader every page and a member only their own", () => {
    expect(labels(subPlaces(BASE, LEADER, at("expertise")))).toEqual([
      "Subjects",
      "Who knows",
      "Map",
      "Want to learn",
      "Curation",
    ]);
    expect(labels(subPlaces(BASE, NOBODY, at("learning")))).toEqual([
      "Subjects",
      "Who knows",
      "Map",
      "Want to learn",
    ]);
  });

  it.each([
    ["expertise", "", "Subjects"],
    ["expertise", "?view=search", "Who knows"],
    ["expertise", "?term=kafka", "Who knows"],
    ["expertise", "?view=map&term=kafka", "Map"],
    ["expertise/curation", "", "Curation"],
  ])("marks only the open one for %s%s", (path, search, label) => {
    expect(open(path, search)).toEqual([label]);
  });

  it("carries a term from the search to the map", () => {
    // when
    const map = subPlaces(BASE, NOBODY, at("expertise", "?term=load tests"));

    // then
    expect(map.find(({ label }) => label === "Map")?.to).toBe(
      `${BASE}/expertise?view=map&term=load+tests`,
    );
  });

  it("draws no choice of one", () => {
    expect(subPlaces(BASE, NOBODY, at("people"))).toEqual([]);
    expect(labels(subPlaces(BASE, LEADER, at("people")))).toEqual([
      "Members",
      "Mentoring",
    ]);
  });

  it.each(["library", "expertise/subjects/area:3"])(
    "is empty on %s",
    (path) => {
      expect(subPlaces(BASE, LEADER, at(path))).toEqual([]);
    },
  );
});

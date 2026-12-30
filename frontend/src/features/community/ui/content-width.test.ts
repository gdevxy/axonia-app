import { describe, expect, it } from "vitest";

import {
  contentMaxWidthClass,
  contentMeasureClass,
} from "@/features/community/ui/content-width";

const FRAME = "max-w-[79rem]";
const WHOLE_WIDTH = "max-w-[2048px]";

describe("contentMaxWidthClass", () => {
  // The home and the subjects fill the screen with a picture; the schedule needs the room beside
  // its calendar for the panel a chip opens.
  it.each([
    "",
    "schedule",
    "expertise",
    "expertise/",
    "expertise/curation",
    "expertise/subjects/kotlin",
    "learning",
  ])("gives the page at '%s' the whole width", (page) => {
    expect(contentMaxWidthClass(`/communities/backend/${page}`)).toBe(
      WHOLE_WIDTH,
    );
  });

  it.each([
    "library",
    "backlog",
    "people",
    "mentoring",
    "health",
    "sessions/42",
    "series/3/occurrences/2027-01-05",
    "me/mentoring",
    "me/mentoring/11",
    "me/impact",
    "me/expertise",
    "me/saved",
    "settings/members",
    "look-and-feel",
    "edit",
    "a-page-nobody-named",
  ])("stands the %s page in the one frame, at the same left edge", (page) => {
    expect(contentMaxWidthClass(`/communities/backend/${page}`)).toBe(FRAME);
  });
});

describe("contentMeasureClass", () => {
  it("holds a subject and the subjects' search to the frame's width, and lets their pictures fill the screen", () => {
    // given
    const page = "/communities/backend/expertise";

    // then
    expect(contentMeasureClass(`${page}/subjects/kotlin`)).toBe(
      "mx-auto max-w-[75rem]",
    );
    expect(contentMeasureClass(page, "?view=search")).toBe(
      "mx-auto max-w-[75rem]",
    );
    expect(contentMeasureClass(page, "?view=map")).toBeUndefined();
    expect(contentMeasureClass(page)).toBeUndefined();
  });

  it.each(["learning", "expertise/curation"])(
    "holds the lists of the %s page to the same width",
    (page) => {
      expect(contentMeasureClass(`/communities/backend/${page}`)).toBe(
        "mx-auto max-w-[75rem]",
      );
    },
  );

  it.each(["settings/members", "settings/policy", "look-and-feel", "edit"])(
    "holds the forms of the %s page to the reading width",
    (page) => {
      expect(contentMeasureClass(`/communities/backend/${page}`)).toBe(
        "max-w-3xl",
      );
    },
  );

  it.each(["people", "health", "mentoring", "me/mentoring/11", "backlog"])(
    "lets the %s page fill its frame",
    (page) => {
      expect(
        contentMeasureClass(`/communities/backend/${page}`),
      ).toBeUndefined();
    },
  );
});

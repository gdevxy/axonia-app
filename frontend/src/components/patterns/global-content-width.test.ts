import { describe, expect, it } from "vitest";

import { globalContentMaxWidthClass } from "@/components/patterns/global-content-width";

describe("globalContentMaxWidthClass", () => {
  it.each([
    ["/me/mentoring/11", "max-w-[79rem]"],
    ["/me/mentoring", "max-w-[79rem]"],
    ["/me/impact", "max-w-[79rem]"],
    ["/me/expertise", "max-w-[79rem]"],
    ["/me/saved", "max-w-[79rem]"],
    ["/communities", "max-w-none"],
    ["/communities/", "max-w-none"],
    ["/communities/new", "max-w-3xl"],
  ])("gives %s the width %s", (pathname, expected) => {
    // when
    const actual = globalContentMaxWidthClass(pathname);

    // then
    expect(actual).toBe(expected);
  });
});

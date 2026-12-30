import { describe, expect, it } from "vitest";

import { EFFECTIVE_DATES, effectiveDateOf } from "./effective-dates";

describe("effectiveDateOf", () => {
  it("answers each document's own date", () => {
    // when
    const actual = effectiveDateOf("terms");

    // then
    expect(actual).toBe(EFFECTIVE_DATES.terms);
  });

  it("refuses a document that carries no date, so a new one cannot print nothing", () => {
    // when
    const actual = () => effectiveDateOf("cookies");

    // then
    expect(actual).toThrow(/cookies/);
  });
});

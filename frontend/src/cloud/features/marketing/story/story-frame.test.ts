import { describe, expect, it } from "vitest";

import { framingAt, FULL_YEAR } from "./story-frame";
import type { ChapterName } from "./story-place";

const DESK = { width: 1440, height: 900 };
const PHONE = { width: 412, height: 915 };

const at = (
  chapter: ChapterName,
  progress: number,
  viewport = DESK,
  risen = 0,
) => framingAt({ chapter, progress, risen }, viewport);

describe("the picture behind the story", () => {
  it("unravels the ring while the opening is scrolled", () => {
    expect(at("ring", 0).loose).toBe(0);
    expect(at("ring", 1).loose).toBeCloseTo(0.85);
  });

  it("gathers the loose threads into the session", () => {
    expect(at("session", 0).loose).toBe(1);
    expect(at("session", 1).loose).toBe(0);
  });

  it("grows one subject from a part of the year to the end of the year", () => {
    // when
    const first = at("subject", 0).grown ?? 0;
    const half = at("subject", 0.5).grown ?? 0;

    // then
    expect(first).toBeGreaterThan(20);
    expect(first).toBeLessThan(FULL_YEAR / 2);
    expect(half).toBeGreaterThan(first);
    expect(at("subject", 1).grown).toBe(FULL_YEAR);
  });

  it("closes the ring around the last words, which it follows out of the window", () => {
    // when
    const closed = at("start", 1);
    const leaving = at("start", 1, DESK, 0.25);

    // then
    expect(at("start", 0).loose).toBeCloseTo(0.9);
    expect(closed.loose).toBe(0);
    expect((leaving.shiftY ?? 0) - (closed.shiftY ?? 0)).toBeCloseTo(0.5);
  });

  it("already holds the threads apart behind the plain facts", () => {
    expect(at("facts", 0.7)).toEqual(at("start", 0));
  });

  it("keeps the growing end of the subject in sight on a phone", () => {
    expect(at("subject", 1, PHONE).shiftX).toBeLessThan(
      at("subject", 0, PHONE).shiftX ?? 0,
    );
    expect(at("subject", 1).shiftX).toBe(at("subject", 0).shiftX);
  });

  it("stands beside the words on a desk and above them on a phone", () => {
    expect(at("ring", 0).shiftX).toBeGreaterThan(0);
    expect(at("ring", 0, PHONE).shiftX).toBe(0);
    expect(at("ring", 0, PHONE).shiftY).toBeGreaterThan(0);
    expect(at("loose", 0, PHONE).shiftX).toBe(0);
    expect(at("ring", 0, { width: 768, height: 1024 }).shiftX).toBe(0);
  });
});

import { describe, expect, it } from "vitest";

import { FOCAL } from "@/components/nerve/focal";
import {
  RING_REACH,
  ringBeside,
  ringInRoom,
  wordsEnd,
} from "@/components/nerve/ring-pose";

const WINDOWS = [1024, 1440, 1920].flatMap((width) =>
  [700, 900, 1200, 1500].map((height) => ({ width, height })),
);

describe("ringBeside", () => {
  it.each(WINDOWS)(
    "keeps the ring off the words and inside a window of $width by $height",
    (viewport) => {
      // when
      const { eyeZ, shiftX } = ringBeside(viewport);

      // then
      const centre = ((shiftX + 1) / 2) * viewport.width;
      const reach = (RING_REACH * FOCAL * viewport.height) / 2 / eyeZ;
      expect(centre - reach).toBeGreaterThanOrEqual(
        wordsEnd(viewport.width) - 0.5,
      );
      expect(centre + reach).toBeLessThanOrEqual(viewport.width + 0.5);
    },
  );
});

describe("wordsEnd", () => {
  it.each([
    [1024, 472],
    [1100, 505],
    [1180, 539],
    [1280, 582],
    [1440, 651],
  ])(
    "leaves the words of a window %i wide the room the lobby's browser test measures, %i",
    (width, end) => {
      // when
      const actual = wordsEnd(width);

      // then
      expect(Math.floor(actual)).toBe(end);
    },
  );
});

describe("ringInRoom", () => {
  it.each([
    { width: 412, height: 892, top: 360, bottom: 610 },
    { width: 360, height: 640, top: 380, bottom: 560 },
    { width: 320, height: 1200, top: 300, bottom: 700 },
  ])(
    "keeps the ring inside its room in a window of $width by $height",
    ({ top, bottom, ...viewport }) => {
      // when
      const { eyeZ, shiftX, shiftY } = ringInRoom(viewport, { top, bottom });

      // then
      const centre = ((1 - shiftY) / 2) * viewport.height;
      const reach = (RING_REACH * FOCAL * viewport.height) / 2 / eyeZ;
      expect(shiftX).toBe(0);
      expect(centre - reach).toBeGreaterThanOrEqual(top - 0.5);
      expect(centre + reach).toBeLessThanOrEqual(bottom + 0.5);
      expect(reach * 2).toBeLessThanOrEqual(viewport.width + 0.5);
    },
  );
});

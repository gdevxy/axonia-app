import { describe, expect, it } from "vitest";

import { FOCAL } from "@/components/nerve/focal";
import { RING_REACH, ringBeside, wordsEnd } from "@/components/nerve/ring-pose";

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

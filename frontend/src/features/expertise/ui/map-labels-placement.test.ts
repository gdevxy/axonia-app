import { describe, expect, it } from "vitest";

import type { MapLabel } from "@/features/expertise/ui/map-labels";
import { placeLabels } from "@/features/expertise/ui/map-labels-placement";
import type { Spot } from "@/features/expertise/ui/stream-layout";

const size = { width: 800, height: 600 };

function straight(x: number, y: number): Spot {
  return { left: x / size.width, top: y / size.height };
}

/**
 * jsdom measures every box as zero, so the room a headline claims is only visible through where it fits. A missing
 * entry for the kind is `undefined` arithmetic: every box NaN, and every such headline silently dropped. The figures
 * are the boxes `MapLabelLayer` draws, measured in a browser: a named area's plate is 22px tall with 9px of padding
 * and rule either side of its text, a neighbourhood's capitals a bare 16px line.
 */
describe.each([
  { kind: "named", text: "Streaming", halfWidth: 9 * 3.25 + 9, halfHeight: 11 },
  {
    kind: "neighbourhood",
    text: "AROUND KAFKA",
    halfWidth: 12 * 4.2,
    halfHeight: 8,
  },
] as const)(
  "the room a $kind headline claims",
  ({ kind, text, halfWidth, halfHeight }) => {
    const label: MapLabel = {
      key: `${kind}:kafka`,
      text,
      kind,
      weight: 1,
      at: [{ x: 0, y: 0, tags: ["kafka"] }],
    };

    function fitsAt(x: number, y: number): boolean {
      return placeLabels([label], () => straight(x, y), size).length === 1;
    }

    // Plus a 4px gutter either way.
    it("claims its measured width across", () => {
      expect(fitsAt(halfWidth + 4.01, 300)).toBe(true);
      expect(fitsAt(halfWidth + 3.99, 300)).toBe(false);
    });

    // No lift: the lift is for an area's name over its own marks.
    it("claims its measured height, standing on its seat", () => {
      expect(fitsAt(400, halfHeight + 4.01)).toBe(true);
      expect(fitsAt(400, halfHeight + 3.99)).toBe(false);
    });
  },
);

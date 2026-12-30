import { describe, expect, it } from "vitest";

import { strandColor, strandRgb } from "@/components/nerve/spectrum";

describe("a strand's colour", () => {
  it("runs from cyan to amber over the strands", () => {
    // when
    const [first, last] = [strandRgb(0, 8, true), strandRgb(7, 8, true)];

    // then
    expect(first[2]).toBeGreaterThan(first[0]);
    expect(last[0]).toBeGreaterThan(last[2]);
  });

  it("differs between neighbours", () => {
    const colors = Array.from({ length: 16 }, (_, i) =>
      strandColor(i, 16, false),
    );
    expect(new Set(colors).size).toBe(16);
  });

  it("is darker on paper than on black", () => {
    const light = (dark: boolean) =>
      strandRgb(3, 8, dark).reduce((sum, channel) => sum + channel, 0);
    expect(light(false)).toBeLessThan(light(true));
  });

  it("has an answer for a lone strand", () => {
    expect(strandColor(0, 1, true)).toMatch(/^rgb\(\d+ \d+ \d+\)$/);
  });
});

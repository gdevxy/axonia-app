import { describe, expect, it } from "vitest";

import {
  COVER,
  coverThreads,
} from "@/components/patterns/thread-cover/cover-threads";

const numbersOf = (d: string) => (d.match(/-?[\d.]+/g) ?? []).map(Number);

describe("coverThreads", () => {
  it("draws the same threads for the same community on every visit", () => {
    expect(coverThreads("frontend")).toEqual(coverThreads("frontend"));
  });

  it("draws no two communities alike", () => {
    // given
    const names = Array.from({ length: 200 }, (_, i) => `community-${i}`);

    // when
    const covers = new Set(
      names.map((name) => JSON.stringify(coverThreads(name))),
    );

    // then
    expect(covers.size).toBe(200);
  });

  it("runs a few strands across the whole cover and keeps them inside it", () => {
    for (const name of ["a", "platform", "Qualität", "x".repeat(300)]) {
      // when
      const strands = coverThreads(name);

      // then
      expect(strands.length).toBeGreaterThanOrEqual(2);
      expect(strands.length).toBeLessThanOrEqual(4);
      for (const { fibres, core } of strands) {
        const numbers = numbersOf(core);
        expect(numbers[0]).toBeLessThanOrEqual(0);
        expect(numbers.at(-2)).toBeGreaterThanOrEqual(COVER.width);
        const heights = numbersOf(fibres).filter((_, i) => i % 2 === 1);
        expect(Math.min(...heights)).toBeGreaterThan(0);
        expect(Math.max(...heights)).toBeLessThan(COVER.height);
      }
    }
  });

  it("stays light enough for a page of a hundred", () => {
    const weight = JSON.stringify(coverThreads("platform")).length;
    expect(weight).toBeLessThan(12_000);
  });
});

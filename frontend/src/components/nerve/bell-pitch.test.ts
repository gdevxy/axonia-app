import { expect, it } from "vitest";

import { pitchAfter } from "@/components/nerve/bell-pitch";

it.each([Infinity, 5, 1])(
  "answers taps %d seconds apart with the lowest note",
  (gap) => {
    expect(pitchAfter(gap)).toBeCloseTo(196);
  },
);

it.each([1 / 8, 1 / 30, 0])(
  "answers taps %d seconds apart with the highest note",
  (gap) => {
    expect(pitchAfter(gap)).toBeCloseTo(1568);
  },
);

it("rises an octave at twice the pace", () => {
  expect(pitchAfter(1 / 2)).toBeCloseTo(392);
  expect(pitchAfter(1 / 4)).toBeCloseTo(784);
});

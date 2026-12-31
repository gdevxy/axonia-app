import { describe, expect, it, vi } from "vitest";

import type { Curve } from "@/components/woven/thread";
import { ThreadPainter } from "@/components/woven/thread-painter";

const CURVE = {
  points: [0, 0, 10, 0, 20, 0, 30, 0],
  ends: [4, 4],
} satisfies Curve;
const PLACED = [
  {
    thread: {
      id: "vote",
      from: { knot: "a", side: "right" },
      to: { knot: "b", side: "left" },
      rgb: [1, 0, 0],
      fibres: 2,
    },
    curve: CURVE,
  },
] as never;

function dotsOf(still: boolean): number {
  const arc = vi.fn();
  const context = {
    arc,
    beginPath: vi.fn(),
    fill: vi.fn(),
    lineTo: vi.fn(),
    moveTo: vi.fn(),
    stroke: vi.fn(),
  } as unknown as CanvasRenderingContext2D;
  const sut = new ThreadPainter(context);
  sut.paint(PLACED, { dark: true, still }, 0);
  const before = arc.mock.calls.length;
  sut.send("vote", false, 0);
  sut.paint(PLACED, { dark: true, still }, 0);
  return arc.mock.calls.length - 2 * before;
}

describe("ThreadPainter", () => {
  it("runs a light along the thread it was sent on", () => {
    expect(dotsOf(false)).toBeGreaterThan(0);
  });

  it("leaves no light standing where nothing moves", () => {
    expect(dotsOf(true)).toBe(0);
  });
});

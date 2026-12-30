import { describe, expect, it } from "vitest";

import {
  glide,
  type NerveView,
  poseFor,
  project,
  settled,
  strandY,
  stretchOf,
  viewProjection,
} from "@/components/nerve/camera";
import { weave } from "@/components/nerve/nerve-data";
import { COLUMN_STEP } from "@/components/nerve/shaders";

const DESK = { width: 1440, height: 900 };
const PHONE = { width: 412, height: 915 };
const woven = weave(
  {
    strands: ["Testing", "Design", "Tooling"],
    columns: Array.from({ length: 12 }, () => [1, 1, 1]),
    now: 11,
  },
  COLUMN_STEP,
);

describe("the camera", () => {
  it("stands at the column a page asks for", () => {
    // when
    const pose = poseFor({ kind: "near", column: 4 }, woven, DESK);

    // then
    expect(pose.focusX).toBe(4 * COLUMN_STEP);
    expect(pose.fan).toBe(0);
  });

  it.each<NerveView>([
    { kind: "ring" },
    { kind: "loose" },
    { kind: "hint" },
    { kind: "whole" },
    { kind: "strand", strand: 1 },
  ])("has a finite pose for $kind at both widths", (view) => {
    for (const viewport of [DESK, PHONE]) {
      const pose = poseFor(view, woven, viewport);
      expect(Object.values(pose).every(Number.isFinite)).toBe(true);
    }
  });

  it("shows every strand fully grown, and a ring that tilts, unless told otherwise", () => {
    // when
    const pose = poseFor({ kind: "ring" }, woven, DESK);

    // then
    expect(pose.grown).toBeGreaterThan(woven.now * COLUMN_STEP);
    expect(pose.tilt).toBe(1);
  });

  it("looks closer at one strand than at all of them", () => {
    // when
    const whole = poseFor({ kind: "whole" }, woven, DESK);
    const strand = poseFor({ kind: "strand", strand: 0 }, woven, DESK);

    // then
    expect(strand.eyeZ).toBeLessThan(whole.eyeZ);
    expect(strand.selected).toBe(1);
    expect(strand.targetY).toBeGreaterThan(0);
  });

  it.each([
    { width: "wide", viewport: DESK, room: { top: 400, bottom: 640 } },
    { width: "narrow", viewport: PHONE, room: { top: 300, bottom: 500 } },
  ])("keeps every strand inside the room of a $width page", (page) => {
    // given
    const { viewport, room } = page;
    const pose = poseFor({ kind: "whole", room }, woven, viewport);
    const matrix = viewProjection(
      [0, 0, pose.eyeZ],
      [0, 0, 0],
      viewport.width / viewport.height,
    );

    // when
    const ys = [0, 1, 2].map(
      (strand) =>
        project(
          { matrix, pose, viewport },
          0,
          strandY(woven, viewport, strand, 60),
        ).y,
    );

    // then
    expect(Math.min(...ys)).toBeGreaterThan(room.top);
    expect(Math.max(...ys)).toBeLessThan(room.bottom);
    expect((ys[0]! + ys[2]!) / 2).toBeCloseTo((room.top + room.bottom) / 2);
  });

  it("orders the strands from top to bottom, all from one point", () => {
    // when
    const at = (x: number) =>
      [0, 1, 2].map((strand) => strandY(woven, DESK, strand, x));

    // then
    const [first, second, third] = at(60);
    expect(first).toBeGreaterThan(second!);
    expect(second).toBeGreaterThan(third!);
    expect(at(-1).every((y) => Math.abs(y) < 1e-9)).toBe(true);
  });

  it("glides towards a view and settles there", () => {
    // given
    const from = poseFor({ kind: "ring" }, woven, DESK);
    const to = poseFor({ kind: "whole" }, woven, DESK);

    // when
    const half = glide(from, to, 0.5);

    // then
    expect(half.eyeZ).toBeCloseTo((from.eyeZ + to.eyeZ) / 2);
    expect(settled(half, to)).toBe(false);
    expect(settled(glide(from, to, 1), to)).toBe(true);
  });

  it("spreads the columns only when the whole nerve is in view", () => {
    // then
    expect(
      stretchOf(poseFor({ kind: "near", column: 0 }, woven, DESK), woven),
    ).toBe(1);
    expect(stretchOf(poseFor({ kind: "whole" }, woven, DESK), woven)).toBe(
      woven.spread,
    );
  });

  it("puts what it looks at in the middle, moved by its shift", () => {
    // given
    const pose = {
      ...poseFor({ kind: "whole" }, woven, DESK),
      shiftX: 0,
      shiftY: 0,
    };
    const matrix = viewProjection([10, 0, 50], [10, 0, 0], 1440 / 900);

    // when
    const middle = project({ matrix, pose, viewport: DESK }, 10, 0);
    const right = project({ matrix, pose, viewport: DESK }, 20, 0);
    const shifted = project(
      { matrix, pose: { ...pose, shiftX: 0.5 }, viewport: DESK },
      10,
      0,
    );

    // then
    expect(middle.x).toBeCloseTo(720);
    expect(middle.y).toBeCloseTo(450);
    expect(right.x).toBeGreaterThan(middle.x);
    expect(shifted.x).toBeCloseTo(1080);
  });
});

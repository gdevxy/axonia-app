import { describe, expect, it } from "vitest";

import {
  poseFor,
  type Projection,
  type Viewport,
  viewProjection,
} from "@/components/nerve/camera";
import { labelColumn } from "@/components/nerve/label-column";
import { labelTops } from "@/components/nerve/label-places";
import { weave } from "@/components/nerve/nerve-data";
import { COLUMN_STEP } from "@/components/nerve/shaders";

const DESK = { width: 1440, height: 900 };
const PHONE = { width: 412, height: 915 };
const HEIGHT = 36;

function woven(count: number) {
  const row = Array.from({ length: count }, () => 1);
  return weave(
    {
      strands: row.map((_, strand) => `Strand ${strand}`),
      columns: Array.from({ length: 12 }, () => row),
      now: 11,
    },
    COLUMN_STEP,
  );
}

function columnOf(count: number, viewport: Viewport) {
  const strands = woven(count);
  const pose = poseFor({ kind: "whole" }, strands, viewport);
  const projection: Projection = {
    pose,
    viewport,
    matrix: viewProjection(
      [pose.focusX + pose.eyeX, pose.eyeY, pose.eyeZ],
      [pose.focusX, pose.targetY, 0],
      viewport.width / viewport.height,
    ),
  };
  return labelColumn(projection, strands, count);
}

describe("labelTops", () => {
  it.each([3, 9, 16])(
    "keeps %i names in the strands' order, apart and above the floor",
    (count) => {
      // given
      const heights = Array.from({ length: count }, () => HEIGHT);

      // when
      const tops = labelTops(columnOf(count, DESK).ends, heights, 824);

      // then
      tops.slice(1).forEach((top, index) => {
        expect(top).toBeGreaterThanOrEqual((tops[index] ?? 0) + HEIGHT);
      });
      expect((tops.at(-1) ?? 0) + HEIGHT).toBeLessThanOrEqual(824);
    },
  );
});

describe("labelColumn", () => {
  it.each([768, 1024, 1440, 1920])(
    "leaves every name room between the strands' ends and the edge of a %i wide window",
    (width) => {
      // when
      const column = columnOf(4, { width, height: 900 });

      // then
      expect(column.x).toBeGreaterThan(width / 2);
      expect(column.width).toBeGreaterThanOrEqual(240);
      expect(column.x + column.width).toBeLessThan(width);
    },
  );

  it("stands at the start of the strands on a narrow window", () => {
    // when
    const column = columnOf(4, PHONE);

    // then
    expect(column).toMatchObject({ x: 12, width: 388 });
  });
});

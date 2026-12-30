import { describe, expect, it } from "vitest";

import {
  drawnColumn,
  FLOATS_PER_FIBRE,
  foldColumns,
  UNBORN,
  weave,
} from "@/components/nerve/nerve-data";
import {
  COLUMN_STEP,
  MAX_COLUMNS,
  MAX_STRANDS,
} from "@/components/nerve/shaders";

const total = (columns: ReadonlyArray<readonly number[]>) =>
  columns.flat().reduce((sum, count) => sum + count, 0);

describe("drawnColumn", () => {
  it("is the column itself while the nerve fits", () => {
    expect(drawnColumn(MAX_COLUMNS, 7)).toBe(7);
  });

  it("follows the fold once older columns share one", () => {
    expect(drawnColumn(MAX_COLUMNS * 2, 7)).toBe(3);
  });
});

describe("foldColumns", () => {
  it("leaves a nerve alone that fits", () => {
    expect(foldColumns(UNBORN)).toBe(UNBORN);
  });

  it("folds old columns together and loses nothing", () => {
    // given
    const columns = Array.from({ length: MAX_COLUMNS * 2 + 5 }, () => [1, 2]);

    // when
    const folded = foldColumns({
      strands: ["a", "b"],
      columns,
      now: columns.length - 1,
    });

    // then
    expect(folded.columns.length).toBeLessThanOrEqual(MAX_COLUMNS);
    expect(folded.now).toBe(folded.columns.length - 1);
    expect(total(folded.columns)).toBe(total(columns));
  });

  it("keeps no more strands than the picture holds", () => {
    // given
    const strands = Array.from({ length: MAX_STRANDS + 3 }, (_, i) => `${i}`);

    // when
    const folded = foldColumns({
      strands,
      columns: [strands.map(() => 1)],
      now: 0,
    });

    // then
    expect(folded.strands).toHaveLength(MAX_STRANDS);
    expect(folded.columns[0]).toHaveLength(MAX_STRANDS);
  });
});

describe("weave", () => {
  const data = {
    strands: ["busy", "late", "never"],
    columns: [
      [2, 0, 0],
      [3, 0, 0],
      [1, 1, 0],
    ],
    now: 2,
  };

  it("draws the same nerve for the same data", () => {
    expect(weave(data, COLUMN_STEP).fibres).toEqual(
      weave(data, COLUMN_STEP).fibres,
    );
  });

  it("knows where each strand begins", () => {
    expect(weave(data, COLUMN_STEP).births.slice(0, 3)).toEqual([0, 2, 3]);
  });

  it("gives a busy strand more fibres, and one that never ran none", () => {
    // when
    const { fibres, fibreCount } = weave(data, COLUMN_STEP);

    // then
    const count = [0, 0, 0];
    for (let at = 0; at < fibreCount; at++) {
      count[fibres[at * FLOATS_PER_FIBRE]!]! += 1;
    }
    expect(count[0]).toBeGreaterThan(count[1]!);
    expect(count[1]).toBeGreaterThan(0);
    expect(count[2]).toBe(0);
  });

  it("marks the columns a strand meets", () => {
    // when
    const { texels } = weave(data, COLUMN_STEP);

    // then
    const meets = (strand: number, column: number) =>
      texels[(strand * MAX_COLUMNS + column) * 2];
    expect(meets(1, 0)).toBe(0);
    expect(meets(1, 2)).toBe(1);
  });

  it("draws nothing from no strands without failing", () => {
    // when
    const empty = weave({ strands: [], columns: [], now: 0 }, COLUMN_STEP);

    // then
    expect(empty.fibreCount).toBe(0);
    expect(empty.strandCount).toBe(1);
  });
});

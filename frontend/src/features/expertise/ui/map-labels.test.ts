import { describe, expect, it } from "vitest";

import { streamLabels } from "@/features/expertise/ui/map-labels";
import { placeLabels } from "@/features/expertise/ui/map-labels-placement";
import type { DrawnGroup } from "@/features/expertise/ui/named-area-grouping";
import {
  type Spot,
  stack,
  streamPointOf,
} from "@/features/expertise/ui/stream-layout";

const size = { width: 800, height: 600 };

const around = (...tags: string[]): DrawnGroup => ({
  id: null,
  tags,
  anchor: tags[0]!,
  name: `around ${tags[0]!}`,
  kind: "neighbourhood",
  strand: null,
});

const subject = (name: string, ...tags: string[]): DrawnGroup => ({
  ...around(...tags),
  id: 1,
  name,
  kind: "named",
});

type Band = [tag: string, slot: number, values: number[]];

const stackOf = (...bands: Band[]) =>
  stack(
    {
      bins: 3,
      from: 1,
      to: 5,
      bands: bands.map(([tag, slot, values]) => ({ tag, slot, values })),
    },
    size,
  );

const KAFKA: Band = ["kafka", 0, [3, 2, 1]];
const FLINK: Band = ["flink", 0, [1, 2, 3]];
const RUST: Band = ["rust", 1, [2, 2, 2]];
const GROUPS = [around("kafka", "flink"), around("rust")];

const textsOf = (labels: readonly { text: string }[]) =>
  labels.map(({ text }) => text);

describe("streamLabels", () => {
  it("names each band and headlines the run they share", () => {
    // when
    const actual = streamLabels(stackOf(KAFKA, FLINK), GROUPS, size);

    // then
    expect(textsOf(actual)).toStrictEqual(["AROUND KAFKA", "flink", "kafka"]);
    expect(actual[0]!.at[0]!.tags).toStrictEqual(["kafka", "flink"]);
  });

  /** Its headline would only repeat the name under it. */
  it("does not headline a detected group of one", () => {
    // when
    const actual = streamLabels(stackOf(KAFKA, FLINK, RUST), GROUPS, size);

    // then
    expect(textsOf(actual)).toContain("rust");
    expect(textsOf(actual)).not.toContain("AROUND RUST");
  });

  it("headlines a subject by its own name, even over one band", () => {
    // given
    const groups = [
      subject("Data in Motion", "kafka", "flink"),
      subject("Systems", "rust"),
    ];

    // when
    const actual = streamLabels(stackOf(KAFKA, FLINK, RUST), groups, size);

    // then
    expect(
      textsOf(actual.filter(({ kind }) => kind === "named")).sort((a, b) =>
        a.localeCompare(b),
      ),
    ).toStrictEqual(["Data in Motion", "Systems"]);
  });

  it("ranks a subject before a detected group however much thicker, and both before a tag", () => {
    // given
    const groups = [around("kafka", "flink"), subject("Systems", "rust")];

    // when
    const actual = streamLabels(stackOf(KAFKA, FLINK, RUST), groups, size);

    // then
    expect(actual.map(({ kind }) => kind)).toStrictEqual([
      "named",
      "neighbourhood",
      "area",
      "area",
      "area",
    ]);
  });

  it("headlines no band that belongs to no group", () => {
    // when
    const actual = streamLabels(stackOf(["css", 2, [2, 2, 2]]), GROUPS, size);

    // then
    expect(textsOf(actual)).toStrictEqual(["css"]);
  });

  it("leaves a band too thin to hold a word unnamed", () => {
    // when
    const actual = streamLabels(
      stackOf(KAFKA, FLINK, ["css", 1, [0, 0, 0]]),
      GROUPS,
      size,
    );

    // then
    expect(textsOf(actual)).not.toContain("css");
  });

  it("has nothing to name when nothing has been shared", () => {
    expect(streamLabels([], GROUPS, size)).toStrictEqual([]);
  });

  /** A history is often thickest at its newest edge, where a word centred on it runs out of the box. */
  it("falls back to the next thickest point when the thickest has no room for the name", () => {
    // given
    const rising = stackOf(
      ["kafka", 0, [1, 20, 40]],
      ["flink", 0, [1, 20, 40]],
    );

    // when
    const actual = placeLabels(
      streamLabels(rising, GROUPS, size),
      streamPointOf(size, { zoom: 1, pan: { x: 0, y: 0 } }),
      size,
    );

    // then
    expect(textsOf(actual.map(({ label }) => label))).toContain("AROUND KAFKA");
  });
});

describe("placeLabels", () => {
  const labels = streamLabels(stackOf(KAFKA, FLINK), GROUPS, size);
  const middle: Spot = { left: 0.5, top: 0.5 };

  it("drops a name the camera is not pointed at", () => {
    expect(placeLabels(labels, () => null, size)).toStrictEqual([]);
  });

  it("drops a name that would run off the edge of the drawing", () => {
    expect(
      placeLabels(labels, () => ({ left: 0.999, top: 0.5 }), size),
    ).toStrictEqual([]);
  });

  it("drops a name that has nowhere clear to stand, rather than moving it", () => {
    // when
    const actual = placeLabels(labels, () => middle, size);

    // then
    expect(actual.map(({ label }) => label.kind)).toStrictEqual([
      "neighbourhood",
    ]);
  });

  it("takes the next seat a headline offered when the first is out of the frame", () => {
    // given
    const [headline] = labels;
    const [first, second] = headline!.at;
    const pointOf = (x: number) => (x === first!.x ? null : middle);

    // when
    const [actual] = placeLabels([headline!], pointOf, size);

    // then
    expect(actual!.seat).toBe(second);
  });

  /** A tag's name stands clear of the marks piled on the band itself. */
  it("lifts a tag's name off the band it names", () => {
    // when
    const [actual] = placeLabels(
      labels.filter(({ kind }) => kind === "area"),
      () => middle,
      size,
    );

    // then
    expect(actual!.y).toBeLessThan(300);
  });
});

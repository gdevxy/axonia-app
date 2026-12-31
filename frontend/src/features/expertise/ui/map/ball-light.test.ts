import { describe, expect, it } from "vitest";

import {
  easeTones,
  EVERYTHING,
  fibreTones,
  litKnots,
  tieTones,
} from "@/features/expertise/ui/map/ball-light";
import { smallGraph } from "@/features/expertise/ui/map/map-fixture";

const graph = smallGraph();
const [KAFKA, FLINK, OUTBOX] = [2, 3, 4];

describe("litKnots", () => {
  it("is nobody in particular while the picture is about everything", () => {
    expect(litKnots(graph, EVERYTHING)).toBeNull();
  });

  it("is a knot with its neighbours, or exactly the set asked for", () => {
    // given
    const places = new Set([FLINK]);

    // then
    expect(litKnots(graph, { on: "knot", place: FLINK })).toStrictEqual(
      new Set([FLINK, KAFKA, 0]),
    );
    expect(litKnots(graph, { on: "set", places })).toBe(places);
  });
});

describe("tieTones", () => {
  const strongest = (tones: number[]) =>
    graph.ties
      .filter((_, tie) => tones[tie] === Math.max(...tones))
      .map(({ from, to }) => [from, to]);

  it("draws every tie alike while the picture is about everything", () => {
    expect(new Set(tieTones(graph, EVERYTHING)).size).toBe(1);
  });

  it("lifts the ties of the chosen knot", () => {
    // when
    const actual = strongest(tieTones(graph, { on: "knot", place: OUTBOX }));

    // then
    expect(actual).toHaveLength(2);
    expect(actual.every((ends) => ends.includes(OUTBOX))).toBe(true);
  });

  it("lifts only the ties between two knots of a set", () => {
    // when
    const actual = strongest(
      tieTones(graph, { on: "set", places: new Set([KAFKA, FLINK]) }),
    );

    // then
    expect(actual).toStrictEqual([[FLINK, KAFKA]]);
  });

  it("dims each thread of a crowded picture, but never those of what is picked", () => {
    // given
    const crowded = {
      knots: [],
      ties: Array.from({ length: 400 }, (_, i) => ({
        from: i,
        to: i + 1,
        fibres: 9,
      })),
    };

    // then
    expect(tieTones(crowded, EVERYTHING)[0]).toBeLessThan(0.6);
    expect(tieTones(crowded, { on: "knot", place: 0 })[0]).toBeGreaterThan(1);
  });
});

describe("easeTones", () => {
  it("goes a step at a time until it is there", () => {
    // given
    const tones = new Float32Array([1, 0]);

    // when
    const moves = easeTones(tones, [1, 1], false);

    // then
    expect(moves).toBe(true);
    expect(tones[1]).toBeGreaterThan(0);
    expect(tones[1]).toBeLessThan(1);
    for (let frame = 0; frame < 60; frame++) easeTones(tones, [1, 1], false);
    expect([...tones]).toStrictEqual([1, 1]);
    expect(easeTones(tones, [1, 1], false)).toBe(false);
  });

  it("is there at once where nothing may move", () => {
    // given
    const tones = new Float32Array([0]);

    // then
    expect(easeTones(tones, [1], true)).toBe(false);
    expect(tones[0]).toBe(1);
  });
});

describe("fibreTones", () => {
  it("gives a thread its tie's strength, and sets the ones round the ball back with the rest", () => {
    // given
    const knot = { on: "knot", place: KAFKA } as const;

    // when
    const plain = fibreTones([0, null], [1], EVERYTHING);
    const picked = fibreTones([0, null], [1.5], knot);

    // then
    expect(plain).toStrictEqual([1, 1]);
    expect(picked[0]).toBe(1.5);
    expect(picked[1]).toBeGreaterThan(0);
    expect(picked[1]).toBeLessThan(1);
  });
});

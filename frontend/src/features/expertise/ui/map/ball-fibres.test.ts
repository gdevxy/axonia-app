import { describe, expect, it } from "vitest";

import {
  FLOATS_PER_FIBRE,
  spin,
} from "@/features/expertise/ui/map/ball-fibres";
import { layOut } from "@/features/expertise/ui/map/ball-layout";
import { smallGraph } from "@/features/expertise/ui/map/map-fixture";

const SPARK = 18;

describe("spin", () => {
  const graph = smallGraph();
  const colours = graph.knots.map((_, i) => [i / 10, 0, 1] as const);
  const { count, data, tieOf } = spin(graph, layOut(graph), colours);

  it("spins every tie into as many threads as it has fibres, and winds some round the ball", () => {
    // then
    expect(data).toHaveLength(count * FLOATS_PER_FIBRE);
    graph.ties.forEach(({ fibres }, tie) =>
      expect(tieOf.filter((of) => of === tie)).toHaveLength(fibres),
    );
    expect(tieOf.filter((of) => of === null)).toHaveLength(64);
  });

  it("runs a light along one thread of each tie", () => {
    // when
    const lights = tieOf.flatMap((tie, fibre) =>
      data[fibre * FLOATS_PER_FIBRE + SPARK]! >= 0 ? [tie] : [],
    );

    // then
    expect(lights).toStrictEqual(graph.ties.map((_, tie) => tie));
  });

  it("goes from one knot's place and colour to the other's", () => {
    // given
    const { from, to } = graph.ties[0]!;
    const places = layOut(graph);

    // when
    const actual = [...data.slice(0, 16)];

    // then
    const expected = [
      ...places[from]!.ball,
      ...places[to]!.ball,
      ...places[from]!.flat,
      ...places[to]!.flat,
      ...colours[from]!,
      ...colours[to]!,
    ];
    actual.forEach((value, i) => expect(value).toBeCloseTo(expected[i]!, 6));
  });

  it("spins nothing out of an empty map", () => {
    expect(spin({ knots: [], ties: [] }, [], []).count).toBe(0);
  });
});

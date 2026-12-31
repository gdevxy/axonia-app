import type { Rgb } from "@/components/nerve/spectrum";
import type { BallGraph } from "@/features/expertise/ui/map/ball-graph";
import type { Place, Vec3 } from "@/features/expertise/ui/map/ball-layout";
import { seededRandom, seedOf } from "@/lib/seeded-random";

/** From and to on the ball, both on the plane, colour at each end, then lift, sway, spark and wrap. */
export const FLOATS_PER_FIBRE = 20;

export interface Fibres {
  readonly count: number;
  readonly data: Float32Array<ArrayBuffer>;
  /** The tie each fibre belongs to; the threads round the ball itself belong to none. */
  readonly tieOf: readonly (number | null)[];
}

const WRAPPING = 64;
const LIFT = { least: -0.04, spread: 0.2 } as const;
const NO_SPARK = -1;

/** One fibre in each tie carries the light that runs along it. */
export function spin(
  { knots, ties }: BallGraph,
  places: readonly Place[],
  colours: readonly Rgb[],
): Fibres {
  const values: number[] = [];
  const tieOf: (number | null)[] = [];
  ties.forEach(({ from, to, fibres }, tie) => {
    const random = seededRandom(seedOf(`${knots[from]!.id} ${knots[to]!.id}`));
    for (let fibre = 0; fibre < fibres; fibre++) {
      const lift = LIFT.least + random() * LIFT.spread;
      const spark = fibre === 0 ? random() : NO_SPARK;
      values.push(
        ...places[from]!.ball,
        ...places[to]!.ball,
        ...places[from]!.flat,
        ...places[to]!.flat,
        ...colours[from]!,
        ...colours[to]!,
        lift,
        random() * 6.28,
        spark,
        0,
      );
      tieOf.push(tie);
    }
  });
  for (const thread of wrapping(colours)) {
    values.push(...thread);
    tieOf.push(null);
  }
  return {
    count: tieOf.length,
    data: new Float32Array(values),
    tieOf,
  };
}

/** Threads wound round the ball, so it reads as one body from every side. */
function wrapping(colours: readonly Rgb[]): number[][] {
  if (colours.length === 0) return [];
  const random = seededRandom(WRAPPING);
  const direction = (): Vec3 => {
    const y = random() * 2 - 1;
    const around = random() * 2 * Math.PI;
    const radius = Math.sqrt(1 - y * y);
    return [Math.cos(around) * radius, y, Math.sin(around) * radius];
  };
  return Array.from({ length: WRAPPING }, () => {
    const colour = colours[Math.floor(random() * colours.length)]!;
    return [
      ...direction(),
      ...direction(),
      0,
      0,
      0,
      0,
      ...colour,
      ...colour,
      random() * 0.08 - 0.05,
      random() * 6.28,
      NO_SPARK,
      1,
    ];
  });
}

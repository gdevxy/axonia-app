import { seededRandom, seedOf } from "@/lib/seeded-random";

/** The box the threads are drawn in; a cover of another shape crops it. */
export const COVER = { width: 160, height: 100 } as const;

export interface CoverStrand {
  /** The strand's middle, for the light it gives off. */
  readonly core: string;
  /** Every fibre of the strand, as one path. */
  readonly fibres: string;
}

const FIBRES = 11;
const STEPS = 11;
const OUTSIDE = 10;
const MARGIN = 14;
const ROOT = 1.6;

interface Course {
  readonly root: number;
  readonly end: number;
  readonly leaves: number;
  readonly sway: number;
  readonly girth: number;
  readonly turns: number;
  readonly phase: number;
}

const smooth = (from: number, to: number, x: number) => {
  const t = Math.min(1, Math.max(0, (x - from) / (to - from)));
  return t * t * (3 - 2 * t);
};

const steps = Array.from({ length: STEPS }, (_, step) => step / (STEPS - 1));

function middleOf({ root, end, leaves, sway, phase }: Course, at: number) {
  const swing = sway * Math.sin(at * 5 + phase) * smooth(0, 0.4, at);
  return root + (end - root) * smooth(leaves, leaves + 0.55, at) + swing;
}

const STRIDE = (COVER.width + 2 * OUTSIDE) / (STEPS - 1);

/** One line through its points, each passed in the direction from the one before to the one after. */
function lineThrough(heightAt: (at: number) => number): string {
  const inside = (y: number) => Math.min(COVER.height - 1, Math.max(1, y));
  const heights = steps.map((at) => inside(heightAt(at)));
  const curves = heights.slice(1).map((y, place) => {
    const x = (place + 1) * STRIDE - OUTSIDE;
    const rise = (heights.at(place + 2) ?? y) - (heights.at(place) ?? y);
    const before = inside(y - rise / 6);
    return `${(x - STRIDE / 3).toFixed(0)} ${before.toFixed(1)} ${x.toFixed(0)} ${y.toFixed(1)}`;
  });
  return `M${-OUTSIDE} ${(heights[0] ?? 0).toFixed(1)}S${curves.join(" ")}`;
}

function strandOf(course: Course, random: () => number): CoverStrand {
  const middle = (at: number) => middleOf(course, at);
  const girth = (at: number) =>
    ROOT + (course.girth - ROOT) * smooth(course.leaves, 0.75, at);
  const fibres = Array.from({ length: FIBRES }, () => {
    const lag = random() * Math.PI * 2;
    const hold = 0.35 + random() * 0.65;
    const turns = course.turns * (0.85 + random() * 0.3);
    return lineThrough(
      (at) =>
        middle(at) + girth(at) * hold * Math.sin(at * turns * Math.PI + lag),
    );
  });
  return { core: lineThrough(middle), fibres: fibres.join("") };
}

/** A community's own threads: a few strands that leave one root, shaped by its name alone. */
export function coverThreads(name: string): readonly CoverStrand[] {
  const random = seededRandom(seedOf(name));
  const between = (from: number, to: number) => from + random() * (to - from);
  const count = 2 + Math.floor(random() * 3);
  const root = between(30, 70);
  const lane = (COVER.height - 2 * MARGIN) / count;
  return Array.from({ length: count }, (_, place) =>
    strandOf(
      {
        root,
        end: MARGIN + lane * (place + between(0.3, 0.7)),
        leaves: between(0, 0.3),
        sway: between(1, 6),
        girth: between(lane * 0.22, lane * 0.42),
        turns: between(2, 4.5),
        phase: random() * Math.PI * 2,
      },
      random,
    ),
  );
}

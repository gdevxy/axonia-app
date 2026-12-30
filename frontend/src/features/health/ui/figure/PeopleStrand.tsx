import { useId } from "react";

import type { Bucket } from "@/features/health/domain/window-figure";
import { monotonePath } from "@/features/health/ui/monotone-path";

const WIDTH = 1200;
const HEIGHT = 200;
const CREST = 14;
const FIBRES = 16;

/** Where one fibre of the bundle runs at one moment, 0 on the spine and 1 on the outline. */
function reachOf(fibre: number, moment: number): number {
  const lane = (fibre + 0.5) / FIBRES;
  const sway = Math.sin(fibre * 2.4 + moment * 0.95) * 0.11;
  return Math.max(0.02, Math.min(0.97, lane + sway));
}

/**
 * How many people were involved, as a bundle that swells: its outline is the reading, and the
 * fibres inside it only fill it. The first and last stretch run level out to the window's edges.
 */
export function PeopleStrand({
  buckets,
}: Readonly<{ buckets: readonly Bucket[] }>) {
  const id = useId();
  const top = Math.max(1, ...buckets.map((bucket) => bucket.people));
  const lift = (people: number) => (people / top) * (HEIGHT - CREST);
  const first = buckets.at(0)?.people ?? 0;
  const last = buckets.at(-1)?.people ?? 0;
  const moments = [
    { x: 0, people: first },
    ...buckets.map((bucket, index) => ({
      x: ((index + 0.5) / buckets.length) * WIDTH,
      people: bucket.people,
    })),
    { x: WIDTH, people: last },
  ];
  const along = (reach: (moment: number) => number) =>
    monotonePath(
      moments.map(({ x, people }, moment) => ({
        x,
        y: HEIGHT - lift(people) * reach(moment),
      })),
    );
  const outline = along(() => 1);

  return (
    <svg
      aria-hidden
      viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
      preserveAspectRatio="none"
      className="absolute inset-0 size-full overflow-visible"
    >
      <defs>
        <linearGradient id={id} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="var(--data-area)" />
          <stop offset="1" stopColor="var(--data-area)" stopOpacity="0.15" />
        </linearGradient>
      </defs>
      <path
        d={`${outline} L${WIDTH},${HEIGHT} L0,${HEIGHT} Z`}
        data-mark="area"
        fill={`url(#${id})`}
      />
      <path
        d={outline}
        fill="none"
        strokeWidth="9"
        className="stroke-data-1 opacity-30 blur-[7px]"
        vectorEffect="non-scaling-stroke"
      />
      {Array.from({ length: FIBRES }, (_, fibre) => (
        <path
          key={fibre}
          d={along((moment) => reachOf(fibre, moment))}
          fill="none"
          strokeWidth="1"
          className="stroke-data-1"
          opacity={0.22 + (fibre / FIBRES) * 0.4}
          vectorEffect="non-scaling-stroke"
        />
      ))}
      <path
        d={outline}
        data-mark="people"
        fill="none"
        strokeWidth="2.5"
        strokeLinejoin="round"
        className="stroke-data-2"
        vectorEffect="non-scaling-stroke"
      />
    </svg>
  );
}

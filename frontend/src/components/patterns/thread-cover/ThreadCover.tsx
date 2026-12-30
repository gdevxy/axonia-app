import { useMemo } from "react";

import {
  COVER,
  coverThreads,
} from "@/components/patterns/thread-cover/cover-threads";
import { cn } from "@/lib/cn";

/** One hue in a few depths, so the strands stay apart without a second colour. */
const INKS = [
  "var(--primary)",
  "color-mix(in oklab, var(--primary) 58%, var(--foreground))",
  "color-mix(in oklab, var(--primary) 70%, var(--background))",
  "color-mix(in oklab, var(--primary) 80%, var(--foreground))",
];

/** A still bundle of threads in the accent around it, the picture of something that has none. */
export function ThreadCover({
  name,
  className,
}: Readonly<{
  /** What the threads take their shape from: the same name is always the same picture. */
  name: string;
  className?: string | undefined;
}>) {
  const strands = useMemo(() => coverThreads(name), [name]);
  return (
    <span
      aria-hidden
      className={cn(
        "absolute inset-0 bg-[linear-gradient(120deg,color-mix(in_srgb,var(--primary)_22%,var(--background)),color-mix(in_srgb,var(--primary)_7%,var(--background))_70%)]",
        className,
      )}
    >
      <svg
        viewBox={`0 0 ${COVER.width} ${COVER.height}`}
        preserveAspectRatio="xMidYMid slice"
        className="size-full fill-none"
      >
        {strands.map(({ core, fibres }, place) => (
          <g
            key={core}
            stroke={INKS.at(place)}
            vectorEffect="non-scaling-stroke"
          >
            <path d={core} strokeWidth={16} strokeOpacity={0.07} />
            <path d={core} strokeWidth={8} strokeOpacity={0.09} />
            <path
              d={fibres}
              vectorEffect="non-scaling-stroke"
              strokeWidth={0.9}
              strokeOpacity={0.75}
            />
          </g>
        ))}
      </svg>
    </span>
  );
}

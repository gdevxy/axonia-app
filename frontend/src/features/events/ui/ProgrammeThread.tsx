import { type CSSProperties, useId, useMemo } from "react";

import {
  FIBRE_BOX,
  programmeFibres,
} from "@/features/events/ui/programme-fibres";

/** The bundle that leaves a section in its own colour and reaches the next one in that one's. */
export function ProgrammeThread({
  sectionId,
  from,
  to,
  spent = 0,
}: Readonly<{
  sectionId: number;
  from: string;
  to: string;
  /** How much of it the session has already run through, from 0 to 1. */
  spent?: number;
}>) {
  const gradient = useId();
  const fibres = useMemo(() => programmeFibres(sectionId), [sectionId]);
  return (
    <svg
      aria-hidden
      data-part="band"
      data-from={from}
      viewBox={`0 0 ${FIBRE_BOX.width} ${FIBRE_BOX.height}`}
      preserveAspectRatio="none"
      className="absolute inset-0 size-full [mask-image:linear-gradient(to_bottom,rgb(0_0_0/0.3)_var(--spent),black_var(--spent))]"
      style={{ "--spent": `${(spent * 100).toFixed(1)}%` } as CSSProperties}
    >
      <linearGradient
        id={gradient}
        gradientUnits="userSpaceOnUse"
        x1="0"
        y1="0"
        x2="0"
        y2={FIBRE_BOX.height}
      >
        <stop offset="0.35" stopColor={from} />
        <stop offset="1" stopColor={to} />
      </linearGradient>
      <g fill="none" stroke={`url(#${gradient})`}>
        <path
          d={`M${FIBRE_BOX.width / 2} 0L${FIBRE_BOX.width / 2 + 0.01} ${FIBRE_BOX.height}`}
          strokeWidth="3"
          vectorEffect="non-scaling-stroke"
        />
        {fibres.map((fibre) => (
          <path
            key={fibre}
            d={fibre}
            strokeWidth="1.25"
            strokeOpacity="0.55"
            vectorEffect="non-scaling-stroke"
          />
        ))}
      </g>
    </svg>
  );
}

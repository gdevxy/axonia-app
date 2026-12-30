import type { CSSProperties } from "react";

import { type Rgb, strandColor, strandRgb } from "@/components/nerve/spectrum";
import { useIsDarkTheme } from "@/theme/use-is-dark-theme";

/** A subject's place among the subjects, which is all its colour comes from. */
export interface StrandPlace {
  readonly index: number;
  readonly count: number;
}

export interface StrandPaint {
  /** For a thread. */
  readonly rgb: Rgb;
  /** For an element and everything in it that reads `--strand`. */
  readonly style: CSSProperties;
}

const QUIET: Record<"dark" | "light", Rgb> = {
  dark: [0.52, 0.46, 0.64],
  light: [0.52, 0.47, 0.59],
};

function paintOf(strand: StrandPlace | null, dark: boolean): StrandPaint {
  if (strand === null)
    return {
      rgb: QUIET[dark ? "dark" : "light"],
      style: { "--strand": "var(--control-edge)" } as CSSProperties,
    };
  const { index, count } = strand;
  return {
    rgb: strandRgb(index, count, dark),
    style: { "--strand": strandColor(index, count, dark) } as CSSProperties,
  };
}

/** Gives a strand its paint in the theme on screen; what belongs to no strand stays quiet. */
export function useStrandPaint(): (strand: StrandPlace | null) => StrandPaint {
  const dark = useIsDarkTheme();
  return (strand) => paintOf(strand, dark);
}

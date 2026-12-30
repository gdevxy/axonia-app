import type { ReactNode } from "react";

import { cn } from "@/lib/cn";

import type { ChapterName } from "../story/story-place";

type Placement = "beside" | "under" | "above" | "inside";

/** Where the words stand while the picture has the rest of the window. */
const STAGED: Record<Placement, string> = {
  beside: "justify-end pb-[11svh] lg:justify-center lg:pb-0",
  under:
    "justify-start pt-[54svh] [@media(max-height:35rem)]:justify-end [@media(max-height:35rem)]:pt-0 [@media(max-height:35rem)]:pb-6 lg:justify-center lg:pt-0",
  above: "justify-start pt-[13svh]",
  inside: "items-center justify-center text-center",
};

const MEASURE: Record<Placement, string> = {
  beside:
    "relative isolate max-w-[41rem] max-sm:before:absolute max-sm:before:-inset-x-5 max-sm:before:-top-24 max-sm:before:bottom-0 max-sm:before:-z-10 max-sm:before:bg-[linear-gradient(180deg,transparent,color-mix(in_srgb,var(--background)_88%,transparent)_6rem)]",
  under: "max-w-[min(41rem,100%)] lg:max-w-[min(41rem,52vw)]",
  above: "max-w-[62rem]",
  inside: "max-w-[17rem] sm:max-w-[27rem]",
};

/** The chapters that arrive over the last window of the one before, which still holds its words. */
const OVERLAPPING = new Set<ChapterName>([
  "loose",
  "session",
  "subject",
  "year",
]);

export interface ChapterStage {
  /** Whether the page is told over the moving picture, or read from top to bottom. */
  readonly staged: boolean;
  readonly current: ChapterName;
}

/** The scrolled length of a chapter. Only its words take the pointer: it lies over the one before. */
const stretchOf = (name: ChapterName, travel: string) =>
  cn("pointer-events-none", OVERLAPPING.has(name) && "-mt-[100svh]", travel);

/** One step of the story: words that hold still while the picture behind them moves on. */
export function Chapter({
  name,
  stage,
  placement,
  travel = "min-h-[220svh]",
  still = "py-14 sm:py-20",
  children,
  figure,
  waits = false,
}: Readonly<{
  name: ChapterName;
  stage: ChapterStage;
  placement: Placement;
  /** How long the reader scrolls through it. */
  travel?: string;
  /** Its height as part of a page without a picture. */
  still?: string;
  children: ReactNode;
  /** What stands on the picture itself. */
  figure?: ReactNode;
  /** Shows the words only once the picture has made room for them. */
  waits?: boolean;
}>) {
  const { staged, current } = stage;
  return (
    <section
      data-chapter={name}
      className={cn(staged && stretchOf(name, travel))}
    >
      <div
        className={cn(
          "flex flex-col px-5 sm:px-[5vw]",
          staged ? cn("sticky top-0 min-h-svh", STAGED[placement]) : still,
        )}
      >
        <div
          data-on={!staged || current === name}
          className={cn(
            "opacity-0 transition-[opacity,translate] duration-150 ease-out data-[on=true]:pointer-events-auto data-[on=true]:opacity-100 data-[on=true]:delay-100 data-[on=true]:duration-400 motion-safe:translate-y-6 motion-safe:data-[on=true]:translate-y-0",
            MEASURE[placement],
          )}
        >
          <div
            className={cn(
              staged &&
                waits &&
                "opacity-[clamp(0,calc((var(--progress,0)-0.32)*6),1)] focus-within:opacity-100",
            )}
          >
            {children}
          </div>
        </div>
        {figure}
      </div>
    </section>
  );
}

const HEADING = "font-display font-semibold tracking-[-0.04em] text-balance";

export const TITLE = cn(
  HEADING,
  "text-[clamp(2.75rem,6.3vw,6.125rem)] leading-[1.02]",
);
export const SUBTITLE = cn(
  HEADING,
  "text-[clamp(2.25rem,4.9vw,4.75rem)] leading-[1.02]",
);
export const SENTENCE =
  "text-muted-foreground mt-5 max-w-[38ch] text-[clamp(1.0625rem,1.45vw,1.3125rem)] leading-[1.5]";

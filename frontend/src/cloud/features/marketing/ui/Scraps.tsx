import type { CSSProperties } from "react";

import { cn } from "@/lib/cn";

import type { ChapterName } from "../story/story-place";

interface Scrap {
  readonly what: string;
  readonly lost: string;
  readonly kept: string;
  /** Where it drifts before it is gathered: the share of the free room beside and above it, and its lean. */
  readonly drift: readonly [x: number, y: number, turn: string];
}

const SCRAPS: readonly Scrap[] = [
  {
    what: "Recording",
    lost: "in a chat",
    kept: "52 minutes",
    drift: [-0.8, -0.95, "-5deg"],
  },
  {
    what: "Slides",
    lost: "on a laptop",
    kept: "one click away",
    drift: [0.9, -0.6, "4deg"],
  },
  {
    what: "The decision",
    lost: "in one head",
    kept: "written down",
    drift: [-0.95, 0.45, "3deg"],
  },
  {
    what: "The open question",
    lost: "with nobody",
    kept: "a talk in January",
    drift: [0.6, 0.95, "-4deg"],
  },
];

/** What a session leaves behind, scattered at first and then gathered into one place. */
export function Scraps({ chapter }: Readonly<{ chapter: ChapterName }>) {
  const shown = chapter === "loose" || chapter === "session";
  const gathering = chapter === "session";
  return (
    <div
      aria-hidden
      data-gathering={gathering}
      style={
        {
          "--gathered": gathering
            ? "clamp(0, (var(--progress, 0) - 0.05) * 2.2, 1)"
            : "0",
        } as CSSProperties
      }
      className={cn(
        "group [container-type:size] pointer-events-none fixed inset-x-4 top-[4.75rem] bottom-[calc(46svh+1.25rem)] grid place-items-center transition-opacity duration-300 [--list:19rem] md:[--list:21rem] lg:top-[14svh] lg:right-[3vw] lg:bottom-[12svh] lg:left-[60vw] [@media(max-height:35rem)]:hidden",
        shown ? "opacity-100" : "opacity-0",
      )}
    >
      <div className="relative w-[min(var(--list),100cqw)]">
        <div className="bg-surface/90 absolute -inset-3 rounded-lg opacity-[var(--gathered)] shadow-lg transition-opacity duration-300 md:-inset-x-5" />
        <ul className="relative">
          {SCRAPS.map(({ what, lost, kept, drift: [x, y, turn] }) => (
            <li
              key={what}
              style={
                {
                  "--x": x,
                  "--y": y,
                  "--turn": turn,
                  transform:
                    "translate(calc((1 - var(--gathered)) * var(--x) * (100cqw - 100%) / 2), calc((1 - var(--gathered)) * var(--y) * max(0px, 100cqh - 14rem) / 2)) rotate(calc((1 - var(--gathered)) * var(--turn)))",
                } as CSSProperties
              }
              className="py-1.5 transition-transform duration-500 ease-out md:py-2"
            >
              <span className="bg-surface/90 flex w-full items-baseline justify-between gap-3 rounded-full px-4 py-2 text-sm font-semibold whitespace-nowrap md:gap-4 md:text-base">
                {what}
                <span className="text-muted-foreground text-xs font-normal md:text-sm">
                  <span className="group-data-[gathering=true]:hidden">
                    {lost}
                  </span>
                  <span className="hidden group-data-[gathering=true]:inline">
                    {kept}
                  </span>
                </span>
              </span>
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}

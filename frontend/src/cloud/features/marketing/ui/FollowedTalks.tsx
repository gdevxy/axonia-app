import { useRef } from "react";

import type { Projection } from "@/components/nerve/camera";
import type { Weave } from "@/components/nerve/nerve-data";
import { COLUMN_STEP } from "@/components/nerve/shaders";
import { cn } from "@/lib/cn";

import {
  FOLLOWED_SUBJECT,
  FOLLOWED_TALKS,
  LAST_SESSION,
  monthAt,
} from "../story/story-data";
import { keptInside, pinOn, usePins } from "./use-pins";

const CARD_WIDTH = 208;
const MONTH_WIDTH = 116;
const MONTH_GAP = 16;
const MARGIN = 20;
const MARGIN_SHARE = 0.05;

function placeTalk(
  item: HTMLElement,
  index: number,
  projection: Projection,
  weave: Weave,
): void {
  const column = FOLLOWED_TALKS[index]?.session ?? 0;
  const at = pinOn(projection, weave, { strand: FOLLOWED_SUBJECT, column });
  const { width } = projection.viewport;
  const left = keptInside(
    at.x - CARD_WIDTH / 2,
    CARD_WIDTH,
    width,
    Math.max(MARGIN, width * MARGIN_SHARE),
  );
  const touchesStrand = at.x > left && at.x < left + CARD_WIDTH;
  item.style.transform = `translate(${left}px, ${at.y}px)`;
  item.style.setProperty("--stem", `${at.x - left}px`);
  item.dataset.reached = String(at.reached && touchesStrand);
}

function placeMonth(
  item: HTMLElement,
  _: number,
  projection: Projection,
  weave: Weave,
): void {
  const { grown } = projection.pose;
  const column = Math.min(LAST_SESSION, grown / COLUMN_STEP);
  const at = pinOn(projection, weave, { strand: FOLLOWED_SUBJECT, column });
  const { width } = projection.viewport;
  const left = keptInside(at.x + MONTH_GAP, MONTH_WIDTH, width, MONTH_GAP / 2);
  item.style.transform = `translate(${left}px, ${at.y}px)`;
  item.dataset.reached = String(
    projection.pose.fan > 0.85 && at.grown < 1 && at.x > 0 && at.x < width,
  );
  const month = monthAt(at.grown);
  if (item.textContent !== month) item.textContent = month;
}

const PINNED =
  "fixed top-0 left-0 w-52 opacity-0 transition-opacity duration-300 data-[reached=true]:opacity-100";
const CARD =
  "bg-surface/90 absolute w-52 rounded-md px-4 py-2.5 leading-snug before:absolute before:left-[var(--stem)] before:h-9 before:w-px before:bg-current before:opacity-50";
const SIDES = ["top-9 before:bottom-full", "bottom-9 before:top-full"] as const;

/** The talks of one subject, in the order they were given, each on its place of the strand. */
export function FollowedTalks({
  staged,
  shown,
}: Readonly<{ staged: boolean; shown: boolean }>) {
  const talks = useRef<HTMLOListElement>(null);
  const month = useRef<HTMLDivElement>(null);
  usePins(talks, staged && shown, placeTalk);
  usePins(month, staged && shown, placeMonth);
  return (
    <>
      <ol
        ref={talks}
        className={cn(
          staged
            ? "transition-opacity duration-300"
            : "border-border mt-8 max-w-[44rem] border-t",
          staged && !shown && "opacity-0",
        )}
      >
        {FOLLOWED_TALKS.map((talk, index) => (
          <li
            key={talk.session}
            className={cn(
              staged
                ? cn(PINNED, "max-md:[&:has(+[data-reached=true])]:opacity-0!")
                : "border-border border-b py-3",
            )}
          >
            <div
              className={cn(staged && CARD, staged && (SIDES[index % 2] ?? ""))}
            >
              <span className="block text-sm font-semibold">{talk.title}</span>
              <span className="text-muted-foreground block text-xs">
                {talk.month}
              </span>
            </div>
          </li>
        ))}
      </ol>
      {staged && (
        <div
          ref={month}
          aria-hidden
          className={cn(
            "font-display text-xl font-semibold transition-opacity duration-300",
            !shown && "opacity-0",
          )}
        >
          <span className="fixed top-0 left-0 -mt-4 w-29 opacity-0 transition-opacity duration-300 data-[reached=true]:opacity-100" />
        </div>
      )}
    </>
  );
}

import { useRef } from "react";

import type { Projection } from "@/components/nerve/camera";
import type { Weave } from "@/components/nerve/nerve-data";
import { cn } from "@/lib/cn";

import { LAST_SESSION, SUBJECTS } from "../story/story-data";
import { keptInside, pinOn, usePins } from "./use-pins";

const EDGE = 12;
const BESIDE_END = 34;
const LONGEST_NAME = 140;

function placeName(
  item: HTMLElement,
  index: number,
  projection: Projection,
  weave: Weave,
): void {
  const at = pinOn(projection, weave, { strand: index, column: LAST_SESSION });
  const { width } = projection.viewport;
  item.style.transform = at.narrow
    ? `translate(calc(${width - EDGE}px - 100%), calc(${at.y}px - 135%))`
    : `translate(${keptInside(at.x + BESIDE_END, LONGEST_NAME, width, EDGE)}px, calc(${at.y}px - 50%))`;
  item.dataset.reached = String(at.reached);
}

/** The page below rises over the picture, so the names leave before it reaches them. */
const GONE_WHEN_RISEN = "calc(1 - 12 * var(--risen, 0))";

/** Every subject of the invented guild, each at the end of its strand. */
export function SubjectNames({
  staged,
  shown,
}: Readonly<{ staged: boolean; shown: boolean }>) {
  const list = useRef<HTMLUListElement>(null);
  usePins(list, staged && shown, placeName);
  return (
    <ul
      ref={list}
      style={staged && shown ? { opacity: GONE_WHEN_RISEN } : undefined}
      className={cn(
        "font-display font-semibold",
        staged
          ? "text-sm transition-opacity duration-300 [text-shadow:0_0_3px_var(--background),0_0_8px_var(--background),0_0_14px_var(--background)] md:text-lg"
          : "mt-8 flex flex-wrap gap-x-6 gap-y-2 text-lg",
        staged && !shown && "opacity-0",
      )}
    >
      {SUBJECTS.map((subject) => (
        <li
          key={subject}
          className={cn(
            staged &&
              "fixed top-0 left-0 whitespace-nowrap opacity-0 transition-opacity duration-500 data-[reached=true]:opacity-100",
          )}
        >
          {subject}
        </li>
      ))}
    </ul>
  );
}

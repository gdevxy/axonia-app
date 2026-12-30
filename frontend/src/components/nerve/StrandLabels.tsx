import { useEffect, useRef } from "react";
import { Link } from "react-router-dom";

import type { Projection } from "@/components/nerve/camera";
import {
  LABEL_ROOM,
  labelColumn,
  measureLabels,
  nameLines,
} from "@/components/nerve/label-column";
import { labelTops } from "@/components/nerve/label-places";
import type { Weave } from "@/components/nerve/nerve-data";
import { strandColor } from "@/components/nerve/spectrum";
import { useNamesMode } from "@/components/nerve/use-names-mode";
import { useNerveStore } from "@/components/nerve/use-nerve";
import { cn } from "@/lib/cn";
import { useIsDarkTheme } from "@/theme/use-is-dark-theme";

export interface StrandLabel {
  readonly name: string;
  /** A few quiet words after the name. */
  readonly detail?: string;
  readonly to: string;
}

const FOOT = 24;
const FANNED_OUT = 0.8;
const LIT = 0.35;

/** Keeps the names at the ends of their strands on every frame, and out of reach once the picture fades. */
function useStrandPlaces(count: number, floor: number) {
  const store = useNerveStore();
  const { mode, onPlaced } = useNamesMode();
  const pictured = mode !== "list";
  const list = useRef<HTMLUListElement>(null);

  useEffect(() => {
    const element = list.current;
    if (!pictured || element === null) return undefined;
    let light = 1;
    let fanned = false;
    const show = () => {
      element.style.opacity = fanned ? String(light) : "0";
      element.style.visibility = light < LIT ? "hidden" : "visible";
    };
    const place = (projection: Projection, weave: Weave) => {
      const items = [...element.children] as HTMLElement[];
      fanned =
        projection.pose.fan > FANNED_OUT && weave.strandCount === items.length;
      const column = labelColumn(projection, weave, items.length);
      const tops = labelTops(
        column.ends,
        measureLabels(element, column),
        Math.min(floor, projection.viewport.height - FOOT),
      );
      items.forEach((item, index) => {
        item.style.transform = `translate(${String(column.x)}px, ${String(tops[index] ?? 0)}px)`;
      });
      if (fanned) onPlaced();
      show();
    };
    const releases = [
      store.onFrame(place),
      store.onDim((next) => {
        light = next;
        show();
      }),
    ];
    return () => releases.forEach((release) => release());
  }, [store, count, floor, pictured, onPlaced]);

  return { list, pictured };
}

const NAME =
  "font-display text-foreground hover:bg-surface-sunken focus-visible:ring-focus-ring pointer-events-auto flex min-h-11 items-center gap-2.5 rounded-full px-3 font-semibold tracking-[-0.015em] outline-none focus-visible:ring-2 md:min-h-9";

/**
 * The strands' names as links, held at the ends of the strands while the whole nerve is in view.
 * Without a picture to stand beside they are a plain row of links in the page.
 */
export function StrandLabels({
  label,
  strands,
  floor = Number.POSITIVE_INFINITY,
  onPoint,
}: Readonly<{
  /** What the list of names is called, for a reader who cannot see the strands. */
  label: string;
  /** One per strand of the nerve on show, in its order. */
  strands: readonly StrandLabel[];
  /** The height in the window no name may stand below. */
  floor?: number;
  /** The strand a pointer or the focus is on, null when it leaves. */
  onPoint?: (strand: number | null) => void;
}>) {
  const dark = useIsDarkTheme();
  const { list, pictured } = useStrandPlaces(strands.length, floor);
  const dense = strands.length > 9;
  return (
    <nav aria-label={label} data-listed={pictured ? undefined : ""}>
      <ul
        key={pictured ? "pictured" : "listed"}
        ref={list}
        style={pictured ? { opacity: 0 } : undefined}
        className={
          pictured
            ? "pointer-events-none fixed inset-0 transition-opacity duration-500"
            : "-mx-3 flex flex-wrap gap-1"
        }
      >
        {strands.map(({ name, detail, to }, index) => (
          <li
            key={`${to}-${name}`}
            className={cn(
              pictured
                ? `absolute top-0 left-0 w-max will-change-transform ${LABEL_ROOM}`
                : "max-w-full",
            )}
          >
            <Link
              to={to}
              reloadDocument={to.startsWith("#")}
              onPointerEnter={() => onPoint?.(index)}
              onPointerLeave={() => onPoint?.(null)}
              onFocus={() => onPoint?.(index)}
              onBlur={() => onPoint?.(null)}
              className={cn(
                NAME,
                "bg-background/75 md:bg-transparent",
                dense ? "min-h-8 text-sm/tight md:min-h-7" : "text-base/tight",
              )}
            >
              <span
                aria-hidden
                style={{ background: strandColor(index, strands.length, dark) }}
                className="h-4 w-1 shrink-0 rounded-full"
              />
              <span
                title={name}
                className={cn(
                  "min-w-0 wrap-anywhere",
                  nameLines(strands.length),
                )}
              >
                {name}
              </span>
              {detail !== undefined && (
                <span className="text-muted-foreground shrink-0 font-sans text-xs font-medium tracking-normal">
                  {detail}
                </span>
              )}
            </Link>
          </li>
        ))}
      </ul>
    </nav>
  );
}

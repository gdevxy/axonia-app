import type { CSSProperties } from "react";

import type { Knot } from "@/features/expertise/ui/map/ball-graph";
import { cn } from "@/lib/cn";
import { plural } from "@/lib/plural";

function widthOf({ kind, count }: Knot): number {
  return kind === "subject"
    ? 46 + Math.min(22, count * 3)
    : 13 + Math.min(19, Math.sqrt(count) * 6);
}

function described({ kind, name, count, takesQuestions }: Knot): string {
  if (kind === "subject")
    return `${name}, subject with ${plural(count, "tag")}`;
  const known =
    count === 0 ? "nobody practises it yet" : plural(count, "person");
  return `${name}, ${known}${takesQuestions ? ", takes questions" : ""}`;
}

/** One subject or tag where its threads meet; a dashed ring says that somebody takes questions on it. */
export function MapKnot({
  knot,
  style,
  chosen,
  stop,
  onChoose,
  onPoint,
  onReach,
  onKey,
}: Readonly<{
  knot: Knot;
  style: CSSProperties;
  chosen: boolean;
  /** The one knot the Tab key stops at; the arrows lead to the others. */
  stop: boolean;
  /** By the hand, whose press may have moved the picture instead, or by a key. */
  onChoose: (byHand: boolean) => void;
  onPoint: (on: boolean) => void;
  /** The keyboard came to it, wherever on the ball it stands. */
  onReach: () => void;
  /** Takes a key, and tells whether it led to another knot. */
  onKey: (key: string) => boolean;
}>) {
  const subject = knot.kind === "subject";
  const width = widthOf(knot);
  return (
    <li className="contents">
      <button
        type="button"
        data-knot={knot.kind}
        aria-label={described(knot)}
        aria-current={chosen}
        tabIndex={stop ? 0 : -1}
        onClick={(event) => onChoose(event.detail > 0)}
        onKeyDown={(event) => {
          if (onKey(event.key)) event.preventDefault();
        }}
        onPointerEnter={() => onPoint(true)}
        onPointerLeave={() => onPoint(false)}
        onFocus={(event) => {
          if (!event.currentTarget.matches(":focus-visible")) return;
          onReach();
          onPoint(true);
        }}
        onBlur={() => onPoint(false)}
        style={{ ...style, width, height: width }}
        className={cn(
          "group/knot focus-visible:ring-focus-ring absolute top-0 left-0 grid cursor-pointer place-items-center rounded-full outline-none before:absolute before:-inset-1.5 before:rounded-full focus-visible:ring-2 focus-visible:ring-offset-2",
          knot.practised &&
            "bg-background border-strand border-[1.5px] shadow-[0_0_1.25rem_color-mix(in_srgb,var(--strand)_45%,transparent)]",
          knot.takesQuestions &&
            "after:border-strand after:absolute after:-inset-[5px] after:rounded-full after:border-[1.5px] after:border-dashed",
          chosen && "bg-strand",
        )}
      >
        {subject && (
          <span
            className={cn(
              "font-display text-lg font-semibold tabular-nums",
              chosen ? "text-background" : "text-strand-ink",
            )}
          >
            {knot.count}
          </span>
        )}
        <span
          data-knot-name
          data-testid="map-label"
          data-shown="false"
          className={cn(
            "text-foreground pointer-events-none absolute whitespace-nowrap opacity-0 transition-opacity duration-300 [-webkit-text-stroke:5px_var(--background)] [paint-order:stroke_fill] data-[shown=true]:pointer-events-auto data-[shown=true]:opacity-100 data-[side=left]:right-full data-[side=left]:mr-2 data-[side=right]:left-full data-[side=right]:ml-2",
            subject
              ? "font-display text-xl font-semibold"
              : "text-sm font-medium",
          )}
        >
          {knot.name}
        </span>
      </button>
    </li>
  );
}

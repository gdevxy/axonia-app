import type { MouseEvent as ReactMouseEvent } from "react";

import { countdownPhase } from "@/features/events/domain/next-countdown";
import { entryDayIso } from "@/features/events/domain/occurrence-day";
import type { ScheduleEntry } from "@/features/events/domain/schedule";
import { JoinControl } from "@/features/events/ui/JoinControl";
import { stillToHappen } from "@/features/events/ui/SessionPlace";
import type { EntryDateParts } from "@/features/events/ui/timeline/timeline";
import { dateParts, entryAtMs } from "@/features/events/ui/timeline/timeline";
import { TimelineCard } from "@/features/events/ui/timeline/TimelineCard";
import type { User } from "@/features/identity/domain/user";
import { cn } from "@/lib/cn";
import { useNow } from "@/lib/use-wake-at";

/** Shared by every timeline row shape so rail offsets stay aligned (and jscpd quiet). */
export const rowGridClass =
  "grid grid-cols-[3.5rem_1.375rem_minmax(0,1fr)] items-start sm:grid-cols-[7.25rem_2.25rem_minmax(0,1fr)]";

/** Where the words of a row begin, for a line that stands outside the grid. */
export const rowTextClass = "pl-[5.875rem] sm:pl-[10.5rem]";

interface Props {
  entry: ScheduleEntry;
  nextUp: boolean;
  label: string;
  href: string;
  todayIso: string;
  users: Record<string, User>;
  /** A right-click on this row, when its owner has something to offer for it. Absent for a
   *  reader with no commands, whose browser menu is then left alone. */
  onContextMenu?: (event: ReactMouseEvent) => void;
}

interface CaptionText {
  full: string;
  short: string;
}

function Caption({ full, short }: Readonly<CaptionText>) {
  return (
    <div className="text-muted-foreground mt-0.5 flex justify-end text-sm whitespace-nowrap">
      <span className="hidden sm:inline">{full}</span>
      <span className="sm:hidden">{short}</span>
    </div>
  );
}

function distanceOf({
  relative,
  relativeShort,
}: EntryDateParts): CaptionText | null {
  if (relative === null) return null;
  return { full: relative, short: relativeShort ?? relative };
}

export function DateCell({
  parts,
  ghost,
  caption = distanceOf(parts),
}: Readonly<{
  parts: EntryDateParts;
  ghost: boolean;
  /** What stands under the date; how far off it is unless told otherwise. */
  caption?: CaptionText | null;
}>) {
  return (
    <>
      <div
        className={cn(
          "font-display font-semibold",
          ghost ? "text-muted-foreground" : "text-foreground",
        )}
      >
        <span className="text-muted-foreground block text-sm font-medium sm:hidden">
          {parts.weekdayShort}
        </span>
        <span className="text-base leading-tight">
          <span className="hidden sm:inline">{parts.weekdayShort} </span>
          {parts.day}
        </span>
      </div>
      {caption !== null && <Caption {...caption} />}
    </>
  );
}

function dotClass(
  ghost: boolean,
  nextUp: boolean,
  variant: "upcoming" | "memory",
): string {
  if (variant === "memory") return "bg-muted-foreground";
  if (ghost) {
    return "border-muted-foreground group-hover:border-primary border-2 bg-background";
  }
  return nextUp
    ? "bg-primary group-hover:ring-primary/20 group-hover:ring-4"
    : "bg-background border-primary group-hover:ring-primary/20 border-2 group-hover:ring-4";
}

export function RailDot({
  ghost,
  nextUp,
  variant = "upcoming",
}: Readonly<{
  ghost: boolean;
  nextUp: boolean;
  variant?: "upcoming" | "memory";
}>) {
  return (
    <span
      className={cn(
        "absolute top-[1.3rem] left-1 size-2.5 rounded-full transition-all duration-200",
        "motion-safe:group-hover:scale-110",
        dotClass(ghost, nextUp, variant),
      )}
    />
  );
}

function NextJoin({ entry }: Readonly<{ entry: ScheduleEntry }>) {
  const now = useNow();
  const kind = countdownPhase(entry, now)?.kind;
  const { joinUrl } = entry.place;
  if (entry.scheduledAt === null || joinUrl === null) return null;
  if (kind !== "last-hour" && kind !== "running") return null;
  return (
    <JoinControl
      joinUrl={joinUrl}
      scheduledAt={entry.scheduledAt}
      hasTime={entry.hasTime}
      stillToHappen={stillToHappen(entry.status)}
      durationMinutes={entry.durationMinutes}
      statesShut
      phaseStatedElsewhere
      className="mt-2"
    />
  );
}

export function TimelineRow({
  entry,
  nextUp,
  label,
  href,
  todayIso,
  users,
  onContextMenu,
}: Readonly<Props>) {
  const iso = entryDayIso(entry);
  return (
    <li
      className={cn(
        // Lift the hovered/focused row above later sibling rows so the presenter
        // hover card is not overpainted by the next entry (ghost cards use
        // opacity < 1, which makes them a stacking context at the same z-level).
        "timeline-row group relative pb-2 focus-within:z-10 hover:z-10",
        rowGridClass,
      )}
      data-at={entryAtMs(entry)}
      {...(onContextMenu === undefined ? {} : { onContextMenu })}
    >
      <div className="pt-3 pr-1.5 text-right">
        {iso !== "" && (
          <DateCell parts={dateParts(iso, todayIso)} ghost={entry.virtual} />
        )}
      </div>
      <div className="relative h-full" aria-hidden="true">
        <RailDot ghost={entry.virtual} nextUp={nextUp} />
      </div>
      <div className="min-w-0">
        <TimelineCard
          entry={entry}
          label={label}
          href={href}
          nextUp={nextUp}
          users={users}
        />
        {nextUp && <NextJoin entry={entry} />}
      </div>
    </li>
  );
}

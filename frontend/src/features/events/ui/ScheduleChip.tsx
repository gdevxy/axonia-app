import type { CSSProperties } from "react";

import {
  type StrandPlace,
  useStrandPaint,
} from "@/components/woven/strand-paint";
import {
  joinPhase,
  nextPhaseChange,
} from "@/features/events/domain/join-window";
import type { ScheduleEntry } from "@/features/events/domain/schedule";
import { timeLabel } from "@/features/events/domain/schedule";
import { cn } from "@/lib/cn";
import { useNow, useWakeAt } from "@/lib/use-wake-at";

/** A real chip links to its session; a live ghost to its preview; else inert. */
export function chipHref(entry: ScheduleEntry, slug: string): string | null {
  if (entry.sessionId !== null) {
    return `/communities/${slug}/sessions/${entry.sessionId}`;
  }
  if (
    entry.virtual &&
    entry.status === "SCHEDULED" &&
    entry.seriesId !== null &&
    entry.occurrenceDate !== null
  ) {
    return `/communities/${slug}/series/${entry.seriesId}/occurrences/${entry.occurrenceDate}`;
  }
  return null;
}

const ACCENT = { "--strand": "var(--primary)" } as CSSProperties;

const LIT =
  "border-strand/50 bg-[linear-gradient(100deg,color-mix(in_srgb,var(--strand)_30%,var(--surface)),color-mix(in_srgb,var(--strand)_10%,var(--surface)))] text-foreground";

function chipClass(entry: ScheduleEntry): string {
  if (entry.virtual)
    return "border-dashed border-strand/60 bg-surface text-muted-foreground";
  if (entry.status === "CANCELLED")
    return "border-transparent text-muted-foreground opacity-50";
  if (entry.status === "SKIPPED")
    return "border-transparent text-muted-foreground line-through opacity-60";
  return LIT;
}

function ChipBody({
  entry,
  label,
  live,
  nextUp,
}: Readonly<{
  entry: ScheduleEntry;
  label: string;
  live: boolean;
  nextUp: boolean;
}>) {
  const time = timeLabel(entry);
  return (
    <>
      {live && (
        <span
          data-testid="chip-live"
          aria-label="Live now"
          className="size-1.5 shrink-0 rounded-full bg-current motion-safe:animate-[signal-pulse_2.2s_ease-out_infinite]"
        />
      )}
      <span className="tall:line-clamp-3 line-clamp-2 min-w-0 font-medium break-words">
        {!live && time !== null && (
          <span
            data-testid="chip-time"
            className="text-muted-foreground tall:block mr-1.5 font-normal tabular-nums"
          >
            {time}
          </span>
        )}
        <span>{label}</span>
      </span>
      {nextUp && (
        <span data-testid="chip-next-up" className="sr-only">
          Up next
        </span>
      )}
    </>
  );
}

/** What a chip that opens a panel says about it: which panel, and whether it is showing. Omitted
 *  entirely for a chip that opens none, so no chip claims to control something that is not there. */
function disclosureProps(
  panelId: string | undefined,
  selected: boolean,
): Record<string, string | boolean> {
  if (panelId === undefined) return {};
  return { "aria-expanded": selected, "aria-controls": panelId };
}

export interface ChipProps {
  entry: ScheduleEntry;
  /** The subject the session is most about, which colours the chip. */
  strand?: StrandPlace | null;
  selected?: boolean;
  nextUp?: boolean;
  /** The id of the panel this chip opens, so the button states what it controls and whether it is
   *  currently showing. Absent for a chip that opens no panel. */
  panelId?: string;
  /** A single click or Enter. Absent for a chip nothing can be done with. */
  onSelect?: () => void;
  /** A double click, which goes through to the session itself. */
  onOpen?: () => void;
}

/** Whether the session is running right now, and the instant that stops being true. A chip with
 *  no start, no chosen hour or no way in has no phase worth following and registers no wake-up. */
function useLivePhase(entry: ScheduleEntry): boolean {
  const followable =
    entry.scheduledAt !== null && entry.hasTime && entry.status === "SCHEDULED";
  const judged = {
    scheduledAt: entry.scheduledAt ?? "",
    durationMinutes: entry.durationMinutes,
    now: useNow(),
  };
  const live = followable && joinPhase(judged) === "live";
  useWakeAt(followable ? nextPhaseChange(judged) : null);
  return live;
}

function chipLook(
  {
    entry,
    selected = false,
    nextUp = false,
  }: Pick<ChipProps, "entry" | "selected" | "nextUp">,
  pressable: boolean,
): string {
  return cn(
    "tall:py-1.5 flex w-full items-center gap-x-1.5 overflow-hidden rounded-xl border px-2 py-0.5 text-left text-sm leading-[1.3]",
    chipClass(entry),
    nextUp &&
      "border-strand shadow-[0_0_1.25rem_color-mix(in_srgb,var(--strand)_45%,transparent)]",
    selected && "ring-primary ring-2",
    pressable && "hover:border-strand cursor-pointer",
  );
}

export function Chip({
  entry,
  strand = null,
  selected = false,
  nextUp = false,
  panelId,
  onSelect,
  onOpen,
}: Readonly<ChipProps>) {
  const label = entry.displayTitle;
  const live = useLivePhase(entry);
  const paint = useStrandPaint();
  const style = strand === null ? ACCENT : paint(strand).style;
  const onPress = onSelect ?? onOpen;
  const className = chipLook(
    { entry, selected, nextUp },
    onPress !== undefined,
  );
  const body = (
    <ChipBody entry={entry} label={label} live={live} nextUp={nextUp} />
  );

  if (onPress === undefined) {
    return (
      <span className={className} style={style} title={label}>
        {body}
      </span>
    );
  }

  return (
    <button
      type="button"
      data-chip
      aria-current={selected}
      {...disclosureProps(panelId, selected)}
      title={label}
      className={className}
      style={style}
      onClick={onPress}
      onDoubleClick={onOpen}
    >
      {body}
    </button>
  );
}

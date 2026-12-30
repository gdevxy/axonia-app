import { Plus } from "lucide-react";
import type { CSSProperties, ReactNode } from "react";

import type { NowMarker } from "@/features/events/domain/now-marker";
import { nowMarkerState } from "@/features/events/domain/now-marker";
import type { RunSheetRow } from "@/features/events/domain/run-sheet";
import { runSheet, sectionAnchorId } from "@/features/events/domain/run-sheet";
import type { Section } from "@/features/events/domain/section";
import { sectionAccentColor } from "@/features/events/domain/section";
import type { Session } from "@/features/events/domain/session";
import { sessionPhase } from "@/features/events/domain/session-phase";
import type { Slot } from "@/features/events/domain/slot";
import { NowMark } from "@/features/events/ui/NowMark";
import { PlannedEndMarker } from "@/features/events/ui/PlannedEndMarker";
import { ProgrammeThread } from "@/features/events/ui/ProgrammeThread";
import { SectionBlock } from "@/features/events/ui/SectionBlock";
import { SectionNode } from "@/features/events/ui/SectionNode";
import type { SessionMode } from "@/features/events/ui/session-mode";
import { useNow, useWakeAt } from "@/lib/use-wake-at";

interface Props {
  slug: string;
  session: Session;
  canManage?: boolean;
  canManageSchedule?: boolean;
  canQueueTopics?: boolean;
  mode?: SessionMode;
  renderSlotActions?: (
    slot: Slot,
    section: Section,
    session: Session,
  ) => ReactNode;
  /** What the end of the thread offers: the next section, while one can be added. */
  foot?: ReactNode;
}

/** How much of a row the session has already spent, from 0 for one still to come to 1 for one
 *  wholly behind the clock. Always 0 when nothing is running: an agenda with no mark on it is
 *  drawn in full. */
function spentOf(marker: NowMarker | null, index: number): number {
  if (marker === null || index > marker.rowIndex) return 0;
  return index < marker.rowIndex ? 1 : marker.fraction;
}

/** Pixels a minute, so a long section looks long. A floor, never a ceiling: content grows it. */
const PER_MINUTE = 3.2;
const FLOOR = 112;
const CEILING = 260;

function minHeight(runMinutes: number): number {
  return Math.round(
    Math.min(CEILING, Math.max(FLOOR, runMinutes * PER_MINUTE)),
  );
}

/** The thread's colour at a row: its section's own, or the warning past the planned end. */
function threadColor(row: RunSheetRow | undefined): string {
  if (row === undefined) return "var(--border-strong)";
  return row.pastPlannedEnd
    ? "var(--warning)"
    : sectionAccentColor(row.section);
}

/** The light that runs down a programme still to come, from its first section to its last. */
function PassingLight({
  sections,
  ahead,
}: Readonly<{ sections: number; ahead: boolean }>) {
  if (!ahead) return null;
  return (
    <li
      role="presentation"
      aria-hidden
      className="programme-light pointer-events-none absolute inset-y-6 left-[3.25rem] w-14 max-sm:left-0 max-sm:w-11"
      style={{ animationDuration: `${3 + sections * 1.8}s` }}
    >
      <span className="bg-foreground absolute top-0 left-1/2 size-1.5 -translate-x-1/2 rounded-full shadow-[0_0_0.75rem_0.25rem_var(--primary)]" />
    </li>
  );
}

export function RunSheet({
  slug,
  session,
  canManage = false,
  canManageSchedule = false,
  canQueueTopics = false,
  mode = "contribute",
  renderSlotActions,
  foot,
}: Readonly<Props>) {
  const sheet = runSheet(session);
  const now = useNow();
  const { marker, wakeAt } = nowMarkerState(session, sheet.rows, now);
  useWakeAt(wakeAt);
  if (sheet.rows.length === 0) {
    return null;
  }
  return (
    <ol
      aria-label="Run sheet"
      className="relative grid grid-cols-[3.25rem_3.5rem_minmax(0,1fr)] max-sm:grid-cols-[2.75rem_minmax(0,1fr)]"
    >
      <PassingLight
        sections={sheet.rows.length}
        ahead={sessionPhase(session, now) === "upcoming" && marker === null}
      />
      {sheet.rows.map((row, index) => (
        <RowGroup
          key={row.section.id}
          row={row}
          next={sheet.rows[index + 1]}
          spent={spentOf(marker, index)}
          now={marker?.rowIndex === index ? marker : null}
          marker={
            sheet.plannedEndAfter === index ? (
              <PlannedEndMarker
                label={sheet.plannedEndLabel ?? ""}
                overrunMinutes={sheet.overrunMinutes}
              />
            ) : null
          }
        >
          <SectionBlock
            slug={slug}
            session={session}
            section={row.section}
            canManage={canManage}
            canManageSchedule={canManageSchedule}
            canQueueTopics={canQueueTopics}
            mode={mode}
            {...(renderSlotActions ? { renderSlotActions } : {})}
          />
        </RowGroup>
      ))}
      {sheet.plannedEndAfter === sheet.rows.length && (
        <PlannedEndMarker
          label={sheet.plannedEndLabel ?? ""}
          overrunMinutes={sheet.overrunMinutes}
        />
      )}
      <ThreadEnd>{foot}</ThreadEnd>
    </ol>
  );
}

/** The end of the thread, where the next section would grow. */
function ThreadEnd({ children }: Readonly<{ children: ReactNode }>) {
  if (!children) return null;
  return (
    <li className="col-span-full grid grid-cols-subgrid">
      <span
        aria-hidden
        className="border-border-strong text-muted-foreground bg-background relative mx-auto mt-1 grid size-9 place-items-center rounded-full border border-dashed sm:col-start-2"
      >
        <Plus size={16} />
      </span>
      <div className="pl-4 max-sm:pl-3">{children}</div>
    </li>
  );
}

/** One section of the programme: the hour it starts at, its node on the thread, and its talks. */
function RowGroup({
  row,
  next,
  spent,
  now,
  marker,
  children,
}: Readonly<{
  row: RunSheetRow;
  next: RunSheetRow | undefined;
  spent: number;
  now: NowMarker | null;
  marker: ReactNode;
  children: ReactNode;
}>) {
  const accent = sectionAccentColor(row.section);
  return (
    <>
      {marker}
      <li
        className="col-span-full grid grid-cols-subgrid"
        style={{ "--accent": accent } as CSSProperties}
      >
        <span className="text-muted-foreground flex items-center text-sm font-semibold tabular-nums max-sm:col-start-2 max-sm:row-start-1 max-sm:pl-3 sm:h-12 sm:justify-end sm:pr-2">
          {row.startLabel}
        </span>
        <div className="relative max-sm:col-start-1 max-sm:row-span-2 max-sm:row-start-1">
          <ProgrammeThread
            sectionId={row.section.id}
            from={threadColor(row)}
            to={threadColor(next)}
            spent={spent}
          />
          <SectionNode section={row.section} accent={accent} />
          {now && <NowMark marker={now} />}
        </div>
        <div
          id={sectionAnchorId(row.section.id)}
          data-part="body"
          className="min-w-0 scroll-mt-24 pb-10 pl-4 max-sm:col-start-2 max-sm:row-start-2 max-sm:pl-3"
          style={{ minHeight: minHeight(row.runMinutes) }}
        >
          {children}
        </div>
      </li>
    </>
  );
}

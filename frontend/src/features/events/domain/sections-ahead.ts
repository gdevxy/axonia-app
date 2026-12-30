import {
  hasPassed,
  type ScheduleEntry,
} from "@/features/events/domain/schedule";
import type { Section } from "@/features/events/domain/section";

/** A section of a session still ahead, where a talk can be put. */
export interface OpenSection {
  readonly sessionId: number;
  readonly sessionName: string;
  readonly at: string;
  readonly seriesTimeZone: string | null;
  readonly section: Section;
}

/** Every section a talk can go to, soonest first. A projected occurrence has no sections of its
 *  own yet, so it holds none. */
export function sectionsAhead(
  entries: readonly ScheduleEntry[],
  now: Date,
): OpenSection[] {
  return entries
    .filter((entry) => entry.status === "SCHEDULED" && !hasPassed(entry, now))
    .flatMap(({ sections, scheduledAt, seriesTimeZone, displayTitle }) =>
      sections.flatMap((section) => {
        const { id, sessionId } = section;
        if (id === null || sessionId === null || scheduledAt === null)
          return [];
        return [
          {
            sessionId,
            sessionName: displayTitle,
            at: scheduledAt,
            seriesTimeZone,
            section: { ...section, id, sessionId },
          },
        ];
      }),
    )
    .sort((a, b) => a.at.localeCompare(b.at));
}

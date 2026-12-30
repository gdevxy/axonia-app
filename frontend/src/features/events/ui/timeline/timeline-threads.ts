import {
  type StrandPlace,
  useStrandPaint,
} from "@/components/woven/strand-paint";
import type { Thread } from "@/components/woven/thread";
import type { ScheduleEntry } from "@/features/events/domain/schedule";
import { useStrandsOfSession } from "@/features/strands/api/use-strands-of-session";

export const TODAY_KNOT = "today";

const FIBRES = 16;
const FEWEST_FIBRES = 6;

export function entryKnot({
  sessionId,
  seriesId,
  occurrenceDate,
  scheduledAt,
}: ScheduleEntry): string {
  return sessionId === null
    ? `occurrence-${seriesId ?? "none"}-${occurrenceDate ?? scheduledAt ?? ""}`
    : `session-${sessionId}`;
}

interface Stop {
  readonly knot: string;
  readonly strands: readonly StrandPlace[];
}

/** What runs from one stop to the next: the subjects of the first, or where it had none, of the second. */
function between(from: Stop, to: Stop): readonly (StrandPlace | null)[] {
  if (from.strands.length > 0) return from.strands;
  return to.strands.length > 0 ? to.strands : [null];
}

/** The bundle that runs down the whole timeline, from the oldest session shown over today to the last one ahead. */
export function useTimelineThreads(
  slug: string,
  held: readonly ScheduleEntry[],
  ahead: readonly ScheduleEntry[],
): readonly Thread[] {
  const strandsOf = useStrandsOfSession(slug);
  const paint = useStrandPaint();
  const stopOf = (entry: ScheduleEntry): Stop => ({
    knot: entryKnot(entry),
    strands: strandsOf(entry.sessionId),
  });
  const stops: readonly Stop[] = [
    ...held.map(stopOf),
    { knot: TODAY_KNOT, strands: [] },
    ...ahead.map(stopOf),
  ];
  return stops.slice(1).flatMap((to, place) => {
    const from = stops[place];
    if (from === undefined) return [];
    const strands = between(from, to);
    return strands.map((strand) => ({
      id: `${from.knot}-${to.knot}-${strand?.index ?? "none"}`,
      from: { knot: from.knot, side: "bottom" as const },
      to: { knot: to.knot, side: "top" as const },
      rgb: paint(strand).rgb,
      fibres: Math.max(FEWEST_FIBRES, Math.round(FIBRES / strands.length)),
      spread: 13,
    }));
  });
}

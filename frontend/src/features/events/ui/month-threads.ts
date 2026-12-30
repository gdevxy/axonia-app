import { useStrandPaint } from "@/components/woven/strand-paint";
import type { Thread } from "@/components/woven/thread";
import type { GridCell } from "@/features/events/domain/month-grid";
import type { ScheduleEntry } from "@/features/events/domain/schedule";
import { entryKnot } from "@/features/events/ui/timeline/timeline-threads";
import { useStrandsOfSession } from "@/features/strands/api/use-strands-of-session";

const DAYS_A_WEEK = 7;

/** Within a week a thread runs across, from one day to a later one; else it comes down to the next. */
function sidesOf(from: number, to: number) {
  const across =
    from !== to &&
    Math.floor(from / DAYS_A_WEEK) === Math.floor(to / DAYS_A_WEEK);
  return across
    ? ({ leaves: "right", lands: "left" } as const)
    : ({ leaves: "bottom", lands: "top" } as const);
}

/** The month's sessions in the colour of what each is most about, and the thread from one to the next. */
export function useMonthThreads(
  slug: string,
  cells: readonly GridCell[],
  byDate: ReadonlyMap<string, readonly ScheduleEntry[]>,
) {
  const strandsOf = useStrandsOfSession(slug);
  const paint = useStrandPaint();
  const strandOf = (entry: ScheduleEntry) =>
    strandsOf(entry.sessionId)[0] ?? null;
  const stops = cells.flatMap(({ isoDate }, day) =>
    (byDate.get(isoDate) ?? []).map((entry) => ({ entry, day })),
  );
  const threads = stops.slice(1).flatMap((to, place): Thread[] => {
    const from = stops[place];
    if (from === undefined) return [];
    const { leaves, lands } = sidesOf(from.day, to.day);
    const start = entryKnot(from.entry);
    const end = entryKnot(to.entry);
    return [
      {
        id: `${start}-${end}`,
        from: { knot: start, side: leaves },
        to: { knot: end, side: lands },
        rgb: paint(strandOf(from.entry) ?? strandOf(to.entry)).rgb,
        fibres: 12,
        spread: 10,
      },
    ];
  });
  return { strandOf, threads };
}

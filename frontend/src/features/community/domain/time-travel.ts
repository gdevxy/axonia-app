import type { ScheduleEntry } from "@/features/events/domain/schedule";
import type { ThreadedSession } from "@/features/strands/domain/strands";
import { yearInZone } from "@/lib/day-in-zone";

/** One place along the guild's time: a session, or the next date of a series nobody opened yet. */
export interface Stop extends Omit<ThreadedSession, "id"> {
  /** Null for a date that has no session of its own yet. */
  readonly id: number | null;
  readonly projected: ScheduleEntry | null;
}

function projectedStop(entry: ScheduleEntry, at: string): Stop {
  return {
    id: null,
    title: entry.displayTitle,
    at,
    seriesTimeZone: entry.seriesTimeZone,
    state: "PLANNED",
    talks: [],
    projected: entry,
  };
}

/** Every session of the guild, with the next projected date among them when it comes before any
 *  session already planned. */
export function stopsOf(
  sessions: readonly ThreadedSession[],
  schedule: readonly ScheduleEntry[],
): Stop[] {
  const stops = sessions.map((session) => ({ ...session, projected: null }));
  const ahead = stops.findIndex(({ state }) => state === "PLANNED");
  const last = stops.at(-1);
  const planned = stops[ahead];
  const next = schedule.find(
    (entry) => entry.virtual && entry.scheduledAt !== null,
  );
  if (next?.scheduledAt == null) return stops;
  if (planned !== undefined && planned.at <= next.scheduledAt) return stops;
  if (last !== undefined && last.at === next.scheduledAt) return stops;
  const place = ahead === -1 ? stops.length : ahead;
  return [
    ...stops.slice(0, place),
    projectedStop(next, next.scheduledAt),
    ...stops.slice(place),
  ];
}

/** The first stop still ahead, or the last one when none is. */
export function currentStop(stops: readonly Stop[]): number {
  const ahead = stops.findIndex(({ state }) => state === "PLANNED");
  return ahead === -1 ? Math.max(0, stops.length - 1) : ahead;
}

/** The place of the session a reader asked for, or of the one that comes next. */
export function placeOfSession(
  stops: readonly Stop[],
  sessionId: number | null,
): number {
  const asked =
    sessionId === null ? -1 : stops.findIndex(({ id }) => id === sessionId);
  return asked === -1 ? currentStop(stops) : asked;
}

/** Which column of the nerve a stop stands at: a projected date has none, so it takes the next. */
export function columnOfStop(stops: readonly Stop[], place: number): number {
  return stops.slice(0, place).filter(({ id }) => id !== null).length;
}

export interface YearMark {
  readonly year: number;
  /** Where the year starts along the line, from 0 to 1. */
  readonly at: number;
}

const CLOSEST_YEARS = 0.13;

/** The years beneath the line, leaving out one that would print over the one before it. */
export function yearMarks(stops: readonly Stop[]): YearMark[] {
  const marks: YearMark[] = [];
  let shown = Number.NaN;
  stops.forEach((stop, place) => {
    const year = yearInZone(stop.at, stop.seriesTimeZone);
    if (year === shown) return;
    shown = year;
    const at = place / stops.length;
    const last = marks.at(-1);
    if (last !== undefined && at - last.at < CLOSEST_YEARS) marks.pop();
    marks.push({ year, at });
  });
  return marks;
}

/** How far a sideways wheel or finger goes before it is one session, in pixels. */
export const WHEEL_STEP = 60;
const SWIPE_STEP = 60;

/** Which way a finger went: a later session when it moved left, null when it was a scroll or a tap. */
export function swipeDirection(
  acrossX: number,
  acrossY: number,
): 1 | -1 | null {
  if (Math.abs(acrossX) < SWIPE_STEP) return null;
  if (Math.abs(acrossX) < Math.abs(acrossY) * 1.5) return null;
  return acrossX < 0 ? 1 : -1;
}

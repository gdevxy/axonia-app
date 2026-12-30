import { entryDayIso } from "@/features/events/domain/occurrence-day";
import { governingZone } from "@/features/events/domain/reschedule-target";
import { runSheet } from "@/features/events/domain/run-sheet";
import type { ScheduleEntry } from "@/features/events/domain/schedule";
import type { Session } from "@/features/events/domain/session";
import {
  sessionPhase,
  sessionStatusChip,
} from "@/features/events/domain/session-phase";
import { instantToZoned } from "@/features/events/domain/zoned-instant";
import { longDayLabel } from "@/features/events/ui/schedule-dates";
import { relativeTime } from "@/lib/period";

const UNKNOWN_HOUR = "time to be confirmed";

/**
 * The window the session occupies, on the clock that governs it. A held session is measured by what
 * its agenda ran; one still ahead by what was booked, since its agenda is not final.
 */
export function hoursLabel(session: Session, now?: Date): string {
  if (!session.hasTime) return UNKNOWN_HOUR;
  const zone = governingZone(session);
  const start = new Date(session.scheduledAt);
  const { totalMinutes } = runSheet(session);
  const minutes =
    sessionPhase(session, now) === "held"
      ? totalMinutes
      : (session.durationMinutes ?? totalMinutes);
  const from = instantToZoned(start.toISOString(), zone).time;
  if (minutes === 0) return from;
  const end = new Date(start.getTime() + minutes * 60_000);
  return `${from} to ${instantToZoned(end.toISOString(), zone).time}`;
}

/** The day a session meets on, written out, on the community's clock and not the reader's. */
export function dayLabel(session: Session, now: Date): string {
  const zone = governingZone(session);
  const { date } = instantToZoned(session.scheduledAt, zone);
  const thisYear = instantToZoned(now.toISOString(), zone).date.slice(0, 4);
  return longDayLabel(date, date.slice(0, 4) !== thisYear);
}

/** How far away a session is, in words. */
export function distanceLabel(session: Session, now: Date): string {
  return sessionPhase(session, now) === "held"
    ? relativeTime(session.scheduledAt, now)
    : sessionStatusChip(session, now).label;
}

/** How far away a session is, then its day, which goes unsaid when that is today. */
export function distanceAndDay(session: Session, now: Date): string {
  const distance = distanceLabel(session, now);
  const zone = governingZone(session);
  const today = instantToZoned(now.toISOString(), zone).date;
  return instantToZoned(session.scheduledAt, zone).date === today
    ? distance
    : `${distance}, ${dayLabel(session, now)}`;
}

/** The hour a series' date starts at, on the clock of the series. */
export function occurrenceHour(entry: ScheduleEntry): string {
  return entry.scheduledAt !== null && entry.hasTime
    ? instantToZoned(entry.scheduledAt, governingZone(entry)).time
    : UNKNOWN_HOUR;
}

/** The day a series' date falls on and its hour. */
export function occurrenceWhen(entry: ScheduleEntry): string {
  return `${longDayLabel(entryDayIso(entry))}, ${occurrenceHour(entry)}`;
}

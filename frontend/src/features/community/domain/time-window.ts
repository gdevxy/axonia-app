import type { Stop } from "@/features/community/domain/time-travel";
import { dayInZone, yearInZone } from "@/lib/day-in-zone";

/** The stretch of the guild's time the line shows, first and last place included. */
export interface TimeWindow {
  readonly from: number;
  readonly to: number;
}

const YEAR_MS = 365 * 24 * 60 * 60 * 1000;
/** A guild that meets seldom sees this many sessions, however many years they take. */
const FEWEST_STOPS = 12;

const between = (low: number, value: number, high: number) =>
  Math.max(low, Math.min(high, value));

/** The year around a place, or the whole year at either end of the guild's time. */
export function windowAround(
  stops: readonly Stop[],
  place: number,
): TimeWindow {
  const times = stops.map(({ at }) => Date.parse(at));
  const [first = 0] = times;
  const last = times.at(-1) ?? first;
  const middle = times[place] ?? last;
  const end = Math.min(last, Math.max(middle + YEAR_MS / 2, first + YEAR_MS));
  const start = end - YEAR_MS;
  const from = Math.min(place, times.filter((time) => time < start).length);
  const to = Math.max(place, times.filter((time) => time <= end).length - 1);
  const missing = FEWEST_STOPS - (to - from + 1);
  if (missing <= 0) return { from, to };
  const latestStart = Math.max(0, stops.length - FEWEST_STOPS);
  const widened = between(0, from - Math.floor(missing / 2), latestStart);
  return {
    from: widened,
    to: Math.min(stops.length, widened + FEWEST_STOPS) - 1,
  };
}

export const isInWindow = ({ from, to }: TimeWindow, place: number) =>
  place >= from && place <= to;

export interface TimeMark {
  readonly month: string;
  /** Named only where a year starts. */
  readonly year: number | null;
  /** Where it stands along the line, from 0 to 1. */
  readonly at: number;
}

const CLOSEST_MARKS = 0.13;

const monthOf = ({ at, seriesTimeZone }: Stop) =>
  dayInZone(at, seriesTimeZone, "en-GB", { month: "short" });

/** The months beneath the line. One that would print over another gives way, a month before a year. */
export function timeMarks(stops: readonly Stop[]): TimeMark[] {
  const years: TimeMark[] = [];
  const months: TimeMark[] = [];
  let shownYear = Number.NaN;
  let shownMonth = "";
  stops.forEach((stop, place) => {
    const year = yearInZone(stop.at, stop.seriesTimeZone);
    const month = monthOf(stop);
    const at = (place + 0.5) / stops.length;
    if (year !== shownYear) {
      const last = years.at(-1);
      if (last !== undefined && at - last.at < CLOSEST_MARKS) years.pop();
      years.push({ month, year, at });
    } else if (month !== shownMonth) months.push({ month, year: null, at });
    shownYear = year;
    shownMonth = month;
  });
  const marks = [...years];
  for (const month of months)
    if (marks.every(({ at }) => Math.abs(at - month.at) >= CLOSEST_MARKS))
      marks.push(month);
  marks.sort((a, b) => a.at - b.at);
  return marks;
}

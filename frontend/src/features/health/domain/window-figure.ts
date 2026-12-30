import type { HealthSnapshot } from "@/features/health/domain/health";
import type { Span } from "@/features/health/domain/window";
import {
  bucketSpans,
  fractionOf,
  windowSpan,
} from "@/features/health/domain/window";

export const BUCKETS = 12;

/** What is ahead takes at least this share of the window's width, and at most the larger one. */
const LEAST_AHEAD = 0.08;
const MOST_AHEAD = 0.22;

export interface Bucket {
  readonly span: Span;
  readonly talks: number;
  readonly people: number;
  readonly attended: number;
  readonly joins: number;
  /** Where its talks are drawn, 0 to 1 across the window: at its sessions, else in its middle. */
  readonly talksAt: number;
}

/** Where the guild met, 0 to 1 across the window, and how many sessions it held there. */
interface Occasion {
  readonly at: number;
  readonly sessions: number;
}

export interface WindowFigure {
  readonly span: Span;
  readonly buckets: readonly Bucket[];
  readonly sessionsHeld: number;
  /** Every time the guild met, in order: sessions within a day of each other are one occasion. */
  readonly occasions: readonly Occasion[];
  /** Today, 0 to 1 across the whole figure, the days ahead included. */
  readonly today: number;
  /** The next session, 0 to 1 across the whole figure. */
  readonly next: { readonly at: number; readonly beyond: boolean } | null;
}

const mean = (values: readonly number[]) =>
  values.reduce((sum, value) => sum + value, 0) / values.length;

function heldWithin(span: Span, dates: readonly string[]): number[] {
  return dates
    .map((date) => fractionOf(span, date))
    .filter((fraction) => fraction >= 0 && fraction <= 1)
    .sort((a, b) => a - b);
}

/** A day, less the rounding a date loses as a fraction of the window. */
const LEAST_DAYS_APART = 0.999;

const daysOf = (span: Span) => (span.endMs - span.startMs) / 86_400_000;

/**
 * Two talks on one evening share a point, which then says how many it stands for. The same day
 * apart as the backend's rhythm counts by, so no gap drawn here is missing from its median.
 */
function occasionsOf(span: Span, held: readonly number[]): Occasion[] {
  return held.reduce<Occasion[]>((occasions, at) => {
    const last = occasions.at(-1);
    if (last === undefined || (at - last.at) * daysOf(span) >= LEAST_DAYS_APART)
      return [...occasions, { at, sessions: 1 }];
    return [
      ...occasions.slice(0, -1),
      { at: last.at, sessions: last.sessions + 1 },
    ];
  }, []);
}

function bucketsOf(
  series: HealthSnapshot["series"],
  span: Span,
  held: readonly number[],
): Bucket[] {
  return bucketSpans(span, BUCKETS).map((bucketSpan, index) => {
    const from = index / BUCKETS;
    const to = (index + 1) / BUCKETS;
    const sessions = held.filter((at) => at >= from && at < to);
    return {
      span: bucketSpan,
      talks: series.talks.at(index) ?? 0,
      people: series.people.at(index) ?? 0,
      attended: series.attended.at(index) ?? 0,
      joins: series.joins.at(index) ?? 0,
      talksAt: sessions.length > 0 ? mean(sessions) : (from + to) / 2,
    };
  });
}

/** The window over real dates, with the days up to the next session behind today. */
export function windowFigure(snapshot: HealthSnapshot): WindowFigure {
  const span = windowSpan(snapshot.window, snapshot.generatedAt);
  const held = heldWithin(span, snapshot.heldSessionDates);
  const { nextSessionAt } = snapshot.cadence;
  const wanted =
    nextSessionAt === null ? 0 : fractionOf(span, nextSessionAt) - 1;
  const ahead = Math.min(MOST_AHEAD, Math.max(LEAST_AHEAD, wanted));
  const today = 1 / (1 + ahead);
  return {
    span,
    buckets: bucketsOf(snapshot.series, span, held),
    sessionsHeld: held.length,
    occasions: occasionsOf(span, held),
    today,
    next:
      nextSessionAt === null
        ? null
        : {
            at: today * (1 + Math.max(0, Math.min(wanted, ahead))),
            beyond: wanted > MOST_AHEAD,
          },
  };
}

export interface Gap {
  readonly from: number;
  readonly to: number;
  readonly days: number;
}

/** The days between one occasion and the one after it, read from their real dates. */
export function gapsOf(figure: WindowFigure): Gap[] {
  const days = daysOf(figure.span);
  return figure.occasions.slice(1).map(({ at: to }, index) => {
    const from = figure.occasions[index]?.at ?? 0;
    return { from, to, days: Math.round((to - from) * days) };
  });
}

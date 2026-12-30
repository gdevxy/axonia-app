import { useState } from "react";

import type { HealthSnapshot } from "@/features/health/domain/health";
import {
  dayMonth,
  dayRange,
  windowDaysOf,
} from "@/features/health/domain/window";
import type {
  Bucket,
  WindowFigure,
} from "@/features/health/domain/window-figure";
import { BUCKETS, windowFigure } from "@/features/health/domain/window-figure";
import { bucketText, BucketTip } from "@/features/health/ui/figure/BucketTip";
import { PeopleStrand } from "@/features/health/ui/figure/PeopleStrand";
import { Spine } from "@/features/health/ui/figure/Spine";
import { UnitBar } from "@/features/health/ui/figure/UnitBar";
import { cn } from "@/lib/cn";
import { plural } from "@/lib/plural";

const AXIS_TICKS = [0, 4, 8];

function describe(
  { buckets, sessionsHeld }: WindowFigure,
  { window: windowId, cadence }: HealthSnapshot,
): string {
  const sum = (pick: (bucket: Bucket) => number) =>
    buckets.reduce((total, bucket) => total + pick(bucket), 0);
  const peak = Math.max(0, ...buckets.map((bucket) => bucket.people));
  const next =
    cadence.nextSessionAt === null
      ? "none scheduled"
      : `the next on ${dayMonth(Date.parse(cadence.nextSessionAt))}`;
  return [
    `Last ${windowDaysOf(windowId)} days: ${plural(sessionsHeld, "past session")}`,
    next,
    plural(
      sum((bucket) => bucket.talks),
      "talk",
    ),
    `${sum((bucket) => bucket.attended)} attended`,
    plural(
      sum((bucket) => bucket.joins),
      "new member",
    ),
    `at most ${plural(peak, "person")} involved in one stretch`,
  ].join(", ");
}

/** Each stretch is a control as wide as the stretch, so a pointer, a key and a thumb all read it. */
function Stretches({
  buckets,
  active,
  onRead,
}: Readonly<{
  buckets: readonly Bucket[];
  active: number | null;
  onRead: (index: number | null) => void;
}>) {
  return (
    <ol className="absolute inset-0 grid grid-cols-12">
      {buckets.map((bucket, index) => (
        <li key={bucket.span.startMs} className="flex">
          <button
            type="button"
            aria-label={`${dayRange(bucket.span)}: ${bucketText(bucket)}`}
            onFocus={() => onRead(index)}
            onBlur={() => onRead(null)}
            onClick={() => onRead(index)}
            onMouseEnter={() => onRead(index)}
            onMouseLeave={() => onRead(null)}
            className={cn(
              "focus-visible:ring-focus-ring flex-1 rounded-md outline-none focus-visible:ring-2",
              active === index && "bg-foreground/6",
            )}
          />
        </li>
      ))}
    </ol>
  );
}

function Peak({ buckets }: Readonly<{ buckets: readonly Bucket[] }>) {
  const peak = Math.max(...buckets.map((bucket) => bucket.people));
  if (peak === 0) return null;
  const at = buckets.findIndex((bucket) => bucket.people === peak);
  return (
    <span
      aria-hidden
      style={{ left: `${((at + 0.5) / BUCKETS) * 100}%` }}
      className="text-foreground absolute top-0 -translate-x-1/2 -translate-y-3 text-xs font-semibold whitespace-nowrap"
    >
      {plural(peak, "person")}
    </span>
  );
}

function Axis({ figure }: Readonly<{ figure: WindowFigure }>) {
  return (
    <div
      aria-hidden
      className="border-border-strong text-muted-foreground relative h-8 border-t text-xs"
    >
      {AXIS_TICKS.map((index) => (
        <span
          key={index}
          style={{ left: `${(index / BUCKETS) * figure.today * 100}%` }}
          className="absolute top-2 whitespace-nowrap"
        >
          {dayMonth(figure.buckets.at(index)?.span.startMs ?? 0)}
        </span>
      ))}
      <span
        style={{ left: `${figure.today * 100}%` }}
        className="text-foreground absolute top-2 -translate-x-1/2 font-semibold whitespace-nowrap"
      >
        Today
      </span>
    </div>
  );
}

/**
 * The window as one nerve over real dates. People involved swell above the line time runs along,
 * the held sessions are the points on it, their talks hang below, and new members grow from the
 * axis. Three lanes with a scale each, so no reading borrows another's.
 */
export function ActivityFigure({
  snapshot,
}: Readonly<{ snapshot: HealthSnapshot }>) {
  const [active, setActive] = useState<number | null>(null);
  const figure = windowFigure(snapshot);
  const { buckets, today } = figure;
  const activeBucket = active === null ? undefined : buckets.at(active);
  const topOf = (pick: (bucket: Bucket) => number) =>
    Math.max(0, ...buckets.map(pick));
  const topPeople = topOf((bucket) => bucket.people);
  const topTalks = topOf((bucket) => bucket.talks);
  const topJoins = topOf((bucket) => bucket.joins);
  const past = { width: `${today * 100}%` };

  return (
    <div
      role="group"
      aria-label={describe(figure, snapshot)}
      className="relative"
    >
      <div
        key={snapshot.window}
        className="[clip-path:inset(-2rem_-1rem)] motion-safe:transition-[clip-path] motion-safe:duration-1000 motion-safe:ease-out motion-safe:starting:[clip-path:inset(-2rem_100%_-2rem_-1rem)]"
      >
        <div
          className={cn("relative", topPeople === 0 ? "h-12" : "h-40 md:h-52")}
          style={past}
        >
          <PeopleStrand buckets={buckets} />
          {active === null && <Peak buckets={buckets} />}
        </div>
        <div className="relative h-0">
          <Spine
            figure={figure}
            nextSessionAt={snapshot.cadence.nextSessionAt}
          />
        </div>
        <div
          className={cn(
            "relative mt-4",
            topTalks === 0 ? "h-4" : "h-20 md:h-24",
          )}
          style={past}
        >
          {buckets.map((bucket) => (
            <UnitBar
              key={bucket.span.startMs}
              name="talks"
              count={bucket.talks}
              top={topTalks}
              at={bucket.talksAt}
              tone="bg-data-1"
            />
          ))}
        </div>
        <div
          className={cn("relative mt-3", topJoins === 0 ? "h-2" : "h-14")}
          style={past}
        >
          {buckets.map((bucket, index) => (
            <UnitBar
              key={bucket.span.startMs}
              name="joins"
              count={bucket.joins}
              top={topJoins}
              at={(index + 0.5) / BUCKETS}
              tone="bg-data-3"
              rising
            />
          ))}
        </div>
        <Axis figure={figure} />
      </div>
      <div className="absolute top-0 bottom-8 left-0" style={past}>
        <Stretches buckets={buckets} active={active} onRead={setActive} />
        {activeBucket && active !== null && (
          <BucketTip bucket={activeBucket} index={active} />
        )}
      </div>
    </div>
  );
}

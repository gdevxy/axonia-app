import { type CSSProperties, memo } from "react";

import { strandColor } from "@/components/nerve/spectrum";
import { type Stop, yearMarks } from "@/features/community/domain/time-travel";
import type { SessionTravel } from "@/features/community/ui/home/use-session-travel";
import { cn } from "@/lib/cn";
import { dayInZone } from "@/lib/day-in-zone";
import { useIsDarkTheme } from "@/theme/use-is-dark-theme";

const DAY = { day: "numeric", month: "short", year: "numeric" } as const;

const percent = (share: number) => `${(share * 100).toFixed(3)}%`;

/** One mark per session, a bar for each strand that ran through it. */
const Marks = memo(function Marks({
  stops,
  strandCount,
  current,
}: Readonly<{ stops: readonly Stop[]; strandCount: number; current: number }>) {
  const dark = useIsDarkTheme();
  return (
    <div aria-hidden className="flex h-9 items-end">
      {stops.map((stop, place) => (
        <span
          key={stop.id ?? "projected"}
          data-mark
          className={cn(
            "flex min-w-0 flex-1 flex-col-reverse items-center gap-0.5",
            place >= current && "opacity-45",
          )}
        >
          <span className="bg-border-strong h-0.5 w-3/5 max-w-1.5 rounded-full" />
          {stop.talks.map(({ strand }) => (
            <span
              key={strand}
              className="h-1 w-4/5 max-w-2 rounded-[1px]"
              style={{
                backgroundColor: strandColor(strand, strandCount, dark),
              }}
            />
          ))}
        </span>
      ))}
    </div>
  );
});

/**
 * The guild's whole time as one line to move along. The thumb is as wide as one mark, so what is
 * pressed is what is reached.
 */
export function TimeScrubber({
  stops,
  strandCount,
  travel,
  title,
}: Readonly<{
  stops: readonly Stop[];
  strandCount: number;
  travel: SessionTravel;
  title: string;
}>) {
  const stop = stops[travel.place];
  if (stop === undefined || stops.length < 2) return null;
  const day = dayInZone(stop.at, stop.seriesTimeZone, "en", DAY);
  const middle = (travel.place + 0.5) / stops.length;
  return (
    <div
      className="has-[input:focus-visible]:outline-focus-ring @container relative rounded-md outline-offset-4 has-[input:focus-visible]:outline-2"
      style={{ "--steps": stops.length } as CSSProperties}
    >
      <div aria-hidden className="relative h-7">
        <span
          className="text-foreground absolute bottom-1.5 text-xs font-semibold whitespace-nowrap tabular-nums"
          style={{
            left: percent(middle),
            transform: `translateX(-${percent(middle)})`,
          }}
        >
          {day}
        </span>
      </div>
      <Marks stops={stops} strandCount={strandCount} current={travel.current} />
      <span
        aria-hidden
        data-here
        className="bg-foreground absolute top-6 h-10 w-0.5 -translate-x-1/2 rounded-full opacity-70 motion-safe:transition-[left] motion-safe:duration-200"
        style={{ left: percent(middle) }}
      />
      <div aria-hidden className="border-border relative mt-1.5 h-6 border-t">
        {yearMarks(stops).map(({ year, at }) => (
          <span
            key={year}
            className="text-muted-foreground absolute top-1 text-xs tabular-nums"
            style={{
              left: percent(at),
              transform: `translateX(-${percent(at)})`,
            }}
          >
            {year}
          </span>
        ))}
      </div>
      <input
        type="range"
        aria-label="Session"
        aria-valuetext={`${day}, ${title}`}
        min={0}
        max={stops.length - 1}
        step={1}
        value={travel.place}
        onChange={(event) => travel.goTo(Number(event.target.value))}
        className="absolute inset-0 size-full cursor-pointer appearance-none opacity-0 [&::-moz-range-thumb]:h-full [&::-moz-range-thumb]:w-[calc(100cqw/var(--steps))] [&::-webkit-slider-thumb]:h-16 [&::-webkit-slider-thumb]:w-[calc(100cqw/var(--steps))] [&::-webkit-slider-thumb]:appearance-none"
      />
    </div>
  );
}

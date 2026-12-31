import { type CSSProperties, memo } from "react";

import { strandColor } from "@/components/nerve/spectrum";
import {
  type StrandPlace,
  useStrandPaint,
} from "@/components/woven/strand-paint";
import { ThreadField } from "@/components/woven/ThreadField";
import { type Stop, yearMarks } from "@/features/community/domain/time-travel";
import type { SessionTravel } from "@/features/community/ui/home/use-session-travel";
import { cn } from "@/lib/cn";
import { dayInZone } from "@/lib/day-in-zone";
import { useIsDarkTheme } from "@/theme/use-is-dark-theme";

const DAY = { day: "numeric", month: "short", year: "numeric" } as const;
const FIRST = "scrubber-first";
const LAST = "scrubber-last";
/** With more sessions than this the dots stand too close for a ring and a glow around each. */
const ROOMY = 24;
const SMALLEST_DOT = 0.5;
const DOT_PER_TALK = 0.1875;
const LARGEST_DOT = 1.375;

const percent = (share: number) => `${(share * 100).toFixed(3)}%`;

/** The strands of a session as equal slices of its dot. */
function slicesOf(colours: readonly string[]): string {
  const slice = 100 / colours.length;
  return `conic-gradient(${colours
    .map((colour, at) => `${colour} ${at * slice}% ${(at + 1) * slice}%`)
    .join(", ")})`;
}

function dotStyle(
  { talks }: Stop,
  strandCount: number,
  dark: boolean,
): CSSProperties {
  const size = Math.min(
    LARGEST_DOT,
    SMALLEST_DOT + talks.length * DOT_PER_TALK,
  );
  const colours = talks.map(({ strand }) =>
    strandColor(strand, strandCount, dark),
  );
  const [first] = colours;
  return {
    width: `min(82%, ${size}rem)`,
    ...(first === undefined
      ? {}
      : ({
          "--strand": first,
          background: slicesOf(colours),
        } as CSSProperties)),
  };
}

/** One knot per session, larger the more talks it held, in the colours of their strands. */
const Knots = memo(function Knots({
  stops,
  strandCount,
  travel: { place: shown, current },
}: Readonly<{
  stops: readonly Stop[];
  strandCount: number;
  travel: Pick<SessionTravel, "place" | "current">;
}>) {
  const dark = useIsDarkTheme();
  const isCrowded = stops.length > ROOMY;
  return (
    <div aria-hidden className="flex h-9 items-center">
      {stops.map((stop, place) => (
        <span
          key={stop.id ?? "projected"}
          className="flex min-w-0 flex-1 justify-center"
        >
          <span
            style={dotStyle(stop, strandCount, dark)}
            className={cn(
              "ring-background aspect-square rounded-full transition-[scale,box-shadow] duration-200",
              isCrowded ? "ring-1" : "ring-3",
              place > current && "opacity-55",
              stop.talks.length === 0
                ? "border-control-edge bg-background border-2"
                : !isCrowded &&
                    "shadow-[0_0_0.875rem_color-mix(in_srgb,var(--strand)_65%,transparent)]",
              place === shown &&
                "outline-foreground scale-125 outline-2 outline-offset-3",
            )}
          />
        </span>
      ))}
    </div>
  );
});

function useTimeThread({ talks }: Stop, count: number) {
  const paint = useStrandPaint();
  const [talk] = talks;
  const strand: StrandPlace | null =
    talk === undefined ? null : { index: talk.strand, count };
  return [
    {
      id: "time",
      from: { knot: FIRST, side: "right" as const },
      to: { knot: LAST, side: "left" as const },
      rgb: paint(strand).rgb,
      fibres: 12,
      spread: 9,
    },
  ];
}

/**
 * The guild's whole time as one thread to move along, with a knot for each session. The thumb is
 * as wide as one knot's share, so what is pressed is what is reached.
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
  return (
    <ShownScrubber
      stops={stops}
      stop={stop}
      strandCount={strandCount}
      travel={travel}
      title={title}
    />
  );
}

function ShownScrubber({
  stops,
  stop,
  strandCount,
  travel,
  title,
}: Readonly<{
  stops: readonly Stop[];
  stop: Stop;
  strandCount: number;
  travel: SessionTravel;
  title: string;
}>) {
  const threads = useTimeThread(stop, strandCount);
  const day = dayInZone(stop.at, stop.seriesTimeZone, "en-GB", DAY);
  const middle = (travel.place + 0.5) / stops.length;
  return (
    <div
      className="has-[input:focus-visible]:outline-focus-ring @container relative rounded-md outline-offset-4 has-[input:focus-visible]:outline-2"
      style={{ "--steps": stops.length } as CSSProperties}
    >
      <div aria-hidden className="relative h-7">
        <span
          className="text-foreground absolute bottom-0.5 text-sm font-semibold whitespace-nowrap tabular-nums"
          style={{
            left: percent(middle),
            transform: `translateX(-${percent(middle)})`,
          }}
        >
          {day}
        </span>
      </div>
      <ThreadField threads={threads}>
        <span data-knot={FIRST} className="absolute top-1/2 left-0 size-px" />
        <Knots stops={stops} strandCount={strandCount} travel={travel} />
        <span data-knot={LAST} className="absolute top-1/2 right-0 size-px" />
      </ThreadField>
      <div aria-hidden className="relative h-6">
        {yearMarks(stops).map(({ year, at }) => (
          <span
            key={year}
            className="text-muted-foreground absolute top-0.5 text-xs tabular-nums"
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
        className="absolute inset-0 z-10 size-full cursor-pointer appearance-none opacity-0 [&::-moz-range-thumb]:h-full [&::-moz-range-thumb]:w-[calc(100cqw/var(--steps))] [&::-webkit-slider-thumb]:h-16 [&::-webkit-slider-thumb]:w-[calc(100cqw/var(--steps))] [&::-webkit-slider-thumb]:appearance-none"
      />
    </div>
  );
}

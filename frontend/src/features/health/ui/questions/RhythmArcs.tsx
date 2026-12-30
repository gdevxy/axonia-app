import type { HealthSnapshot } from "@/features/health/domain/health";
import {
  dayMonth,
  wholeDaysBetween,
  windowDaysOf,
} from "@/features/health/domain/window";
import type { Gap } from "@/features/health/domain/window-figure";
import { gapsOf, windowFigure } from "@/features/health/domain/window-figure";
import { NothingToDraw } from "@/features/health/ui/questions/Facts";
import { cn } from "@/lib/cn";
import { plural } from "@/lib/plural";

const WIDTH = 1200;
const HEIGHT = 200;
const LEAST_LABELLED = 0.1;
const LEAST_LABELLED_ON_A_PHONE = 0.22;

const POINT =
  "absolute top-full -translate-x-1/2 -translate-y-1/2 rounded-full";

interface Arc extends Gap {
  readonly open: boolean;
}

/** The gaps between past sessions, then the one still open: up to the next session, or to today. */
function arcsOf(snapshot: HealthSnapshot): {
  arcs: Arc[];
  figure: ReturnType<typeof windowFigure>;
} {
  const figure = windowFigure(snapshot);
  const { nextSessionAt, lastHeldAt } = snapshot.cadence;
  const arcs = gapsOf(figure).map(({ from, to, days }) => ({
    from: from * figure.today,
    to: to * figure.today,
    days,
    open: false,
  }));
  const last = figure.occasions.at(-1);
  if (last !== undefined && lastHeldAt !== null) {
    arcs.push({
      from: last.at * figure.today,
      to: figure.next?.at ?? figure.today,
      days: wholeDaysBetween(lastHeldAt, nextSessionAt ?? snapshot.generatedAt),
      open: true,
    });
  }
  return { arcs, figure };
}

function labelOf(snapshot: HealthSnapshot, past: number): string {
  const { nextSessionAt } = snapshot.cadence;
  const next =
    nextSessionAt === null
      ? ""
      : `, the next on ${dayMonth(Date.parse(nextSessionAt))}`;
  return `${plural(past, "past session")} in the last ${windowDaysOf(snapshot.window)} days${next}`;
}

/**
 * The time between sessions as arcs over their real dates, higher for a longer wait. A steady
 * rhythm reads as even arcs, a fading one as arcs that grow, and the open one is still running.
 */
export function RhythmArcs({
  snapshot,
}: Readonly<{ snapshot: HealthSnapshot }>) {
  const { arcs, figure } = arcsOf(snapshot);
  if (figure.occasions.length === 0) {
    return <NothingToDraw>No past session in this window.</NothingToDraw>;
  }
  const longest = Math.max(1, ...arcs.map((arc) => arc.days));
  const longestArc = arcs.find((arc) => arc.days === longest);
  const rise = (days: number) => (days / longest) * (HEIGHT - 34);
  return (
    <div
      role="img"
      aria-label={labelOf(snapshot, figure.sessionsHeld)}
      className="mt-5 px-2"
    >
      <div className="border-border-strong relative h-40 border-b md:h-52">
        <svg
          viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
          preserveAspectRatio="none"
          className="absolute inset-0 size-full overflow-visible"
        >
          {arcs.map((arc) => (
            <path
              key={arc.from}
              data-gap={arc.open ? "open" : "closed"}
              d={`M${arc.from * WIDTH},${HEIGHT} A${((arc.to - arc.from) / 2) * WIDTH},${rise(arc.days)} 0 0 1 ${arc.to * WIDTH},${HEIGHT}`}
              strokeWidth="2.5"
              strokeDasharray={arc.open ? "2 7" : undefined}
              strokeLinecap="round"
              vectorEffect="non-scaling-stroke"
              className={cn(
                "stroke-data-1",
                arc.open ? "fill-none" : "fill-data-area/60",
              )}
            />
          ))}
        </svg>
        {arcs
          .filter((arc) => arc.to - arc.from > LEAST_LABELLED)
          .map((arc) => (
            <span
              key={arc.from}
              style={{
                left: `${((arc.from + arc.to) / 2) * 100}%`,
                bottom: `${(rise(arc.days) / HEIGHT) * 100}%`,
              }}
              className={cn(
                "text-foreground absolute -translate-x-1/2 pb-1.5 text-xs font-semibold whitespace-nowrap",
                arc !== longestArc &&
                  arc.to - arc.from < LEAST_LABELLED_ON_A_PHONE &&
                  "max-md:hidden",
              )}
            >
              {plural(arc.days, "day")}
            </span>
          ))}
        {figure.occasions.map(({ at, sessions }) => (
          <span
            key={at}
            data-session="held"
            style={{ left: `${at * figure.today * 100}%` }}
            className={cn(
              POINT,
              sessions > 1
                ? "border-data-1 bg-background text-foreground grid size-6 place-items-center border-[3px] text-xs leading-none font-semibold tabular-nums"
                : "bg-data-1 size-3.5",
            )}
          >
            {sessions > 1 && sessions}
          </span>
        ))}
        {figure.next !== null && (
          <span
            data-session="next"
            style={{ left: `${figure.next.at * 100}%` }}
            className={cn(
              POINT,
              "border-data-1 bg-background size-3.5 border-2 border-dashed",
            )}
          />
        )}
      </div>
      <div className="text-muted-foreground relative mt-3 h-6 text-xs">
        <span className="absolute left-0">{dayMonth(figure.span.startMs)}</span>
        <span
          style={{ left: `${figure.today * 100}%` }}
          className="absolute -translate-x-1/2"
        >
          Today
        </span>
      </div>
    </div>
  );
}

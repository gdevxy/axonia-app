import { dayMonth } from "@/features/health/domain/window";
import type { WindowFigure } from "@/features/health/domain/window-figure";
import { cn } from "@/lib/cn";

const POINT = "absolute top-1/2 -translate-x-1/2 -translate-y-1/2 rounded-full";

const SEVERAL =
  "text-foreground grid size-6 place-items-center border-[3px] text-xs leading-none font-semibold tabular-nums md:size-7";

/** The line time runs along: the held sessions as points at their real dates, the next one ahead. */
export function Spine({
  figure,
  nextSessionAt,
}: Readonly<{ figure: WindowFigure; nextSessionAt: string | null }>) {
  const { today, occasions, next } = figure;
  return (
    <div aria-hidden className="absolute inset-x-0 top-1/2 h-0">
      <span
        style={{ width: `${today * 100}%` }}
        className="bg-data-1 absolute left-0 h-[3px] -translate-y-1/2 rounded-full"
      />
      <span
        style={{ left: `${today * 100}%` }}
        className="border-border-strong absolute right-0 -translate-y-1/2 border-t-[3px] border-dotted"
      />
      {occasions.map(({ at, sessions }) => (
        <span
          key={at}
          data-session="held"
          style={{ left: `${at * today * 100}%` }}
          className={cn(
            POINT,
            "border-data-1 bg-background size-4 border-4 shadow-[0_0_14px_2px_color-mix(in_srgb,var(--primary)_55%,transparent)] md:size-5",
            sessions > 1 && SEVERAL,
          )}
        >
          {sessions > 1 && sessions}
        </span>
      ))}
      {next !== null && nextSessionAt !== null && (
        <>
          <span
            data-session="next"
            style={{ left: `${next.at * 100}%` }}
            className={cn(
              POINT,
              "border-data-1 bg-background size-4 border-2 border-dashed md:size-5",
            )}
          />
          <span
            style={{ right: `${(1 - next.at) * 100}%` }}
            className="bg-background/80 text-foreground absolute bottom-4 translate-x-2 rounded-sm text-right text-xs leading-tight font-semibold whitespace-nowrap"
          >
            <span className="text-muted-foreground block font-medium">
              Next
            </span>
            {dayMonth(Date.parse(nextSessionAt))}
          </span>
        </>
      )}
    </div>
  );
}

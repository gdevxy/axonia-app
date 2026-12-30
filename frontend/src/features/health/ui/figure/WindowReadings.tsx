import type { ReactNode } from "react";
import { useId } from "react";

import type { HealthSnapshot, Trend } from "@/features/health/domain/health";
import { TrendNote } from "@/features/health/ui/TrendNote";
import { pluralWord } from "@/lib/plural";

function membersLine({
  involved,
  members,
  trend,
}: HealthSnapshot["people"]): string {
  if (involved === 0) {
    return trend.previous === 0 ? "Nobody yet" : "Nobody this window";
  }
  if (members === 0) return "none of them members";
  if (members === involved) return "all members";
  if (members === 1) return "1 of them a member";
  return `${members} of them members`;
}

/** One reading of the window and, beside its name, the mark that draws it in the figure below. */
function Reading({
  label,
  value,
  trend,
  mark,
  children,
}: Readonly<{
  label: string;
  value: number;
  trend?: Trend;
  mark: ReactNode;
  children?: ReactNode;
}>) {
  const labelId = useId();
  return (
    <article aria-labelledby={labelId} className="min-w-0">
      <div className="flex flex-wrap items-baseline gap-x-2.5">
        <span className="font-display text-foreground text-[2.75rem] leading-none font-semibold tracking-[-0.04em] tabular-nums md:text-[3.5rem]">
          {value}
        </span>
        {trend && <TrendNote current={value} trend={trend} />}
      </div>
      <p
        id={labelId}
        className="text-foreground mt-2.5 flex items-center gap-2 text-sm font-semibold"
      >
        <span aria-hidden className="grid w-3.5 shrink-0 place-items-center">
          {mark}
        </span>
        {label}
      </p>
      {children && (
        <p className="text-muted-foreground mt-0.5 pl-[1.375rem] text-xs">
          {children}
        </p>
      )}
    </article>
  );
}

const BAR = "h-3.5 w-1.5 rounded-full";

export function WindowReadings({
  snapshot,
}: Readonly<{ snapshot: HealthSnapshot }>) {
  const { people, cadence, stage, membershipGrowth } = snapshot;
  return (
    <div className="grid grid-cols-2 gap-x-6 gap-y-8 md:grid-cols-4">
      <Reading
        label="People involved"
        value={people.involved}
        trend={people.trend}
        mark={<span className="bg-data-2 h-0.5 w-3.5 rounded-full" />}
      >
        {membersLine(people)}
      </Reading>
      <Reading
        label={pluralWord(cadence.sessionsHeld, "Past session")}
        value={cadence.sessionsHeld}
        trend={cadence.trend}
        mark={
          <span className="border-data-1 bg-background size-3 rounded-full border-[3px]" />
        }
      >
        closed or not
      </Reading>
      <Reading
        label={pluralWord(stage.talks, "Talk")}
        value={stage.talks}
        mark={<span className={`bg-data-1 ${BAR}`} />}
      >
        given at those sessions
      </Reading>
      <Reading
        label={pluralWord(membershipGrowth.joins, "New member")}
        value={membershipGrowth.joins}
        trend={membershipGrowth.trend}
        mark={<span className={`bg-data-3 ${BAR}`} />}
      />
    </div>
  );
}

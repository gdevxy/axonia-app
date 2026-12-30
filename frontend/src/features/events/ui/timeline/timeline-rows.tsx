import type { Ref } from "react";

import { LoadFailed } from "@/components/patterns/LoadFailed";
import { shortDayLabel } from "@/features/events/ui/schedule-dates";
import { TODAY_KNOT } from "@/features/events/ui/timeline/timeline-threads";
import {
  rowGridClass,
  rowTextClass,
} from "@/features/events/ui/timeline/TimelineRow";
import { cn } from "@/lib/cn";
import {
  failedToLoad,
  type RetryableRead,
  stillLoading,
} from "@/lib/failed-to-load";

const noteClass = cn(rowTextClass, "text-muted-foreground pb-3 text-base");

export function TodayOrigin({
  todayIso,
  atMs,
  ref,
}: Readonly<{ todayIso: string; atMs: number; ref?: Ref<HTMLDivElement> }>) {
  const label = shortDayLabel(todayIso);
  return (
    <div
      ref={ref}
      data-at={atMs}
      className={cn(rowGridClass, "items-center pb-3")}
    >
      <span className="bg-primary text-primary-foreground justify-self-end rounded-full px-1.5 py-0.5 text-sm font-semibold sm:px-2.5">
        Today
      </span>
      <span
        aria-hidden="true"
        data-knot={TODAY_KNOT}
        className="timeline-beacon bg-primary size-3.5 justify-self-center rounded-full"
      />
      <span className="text-muted-foreground text-sm">{label}</span>
    </div>
  );
}

export function MonthRow({ label }: Readonly<{ label: string }>) {
  return (
    <li
      role="presentation"
      aria-hidden="true"
      className={cn("timeline-row pt-1 pb-2", rowGridClass)}
    >
      <span className="font-display text-muted-foreground justify-self-end text-sm font-semibold whitespace-nowrap max-sm:col-start-3 max-sm:justify-self-start">
        {label}
      </span>
    </li>
  );
}

export function GapRow({ weeks }: Readonly<{ weeks: number }>) {
  return (
    <li
      role="presentation"
      aria-hidden="true"
      className={cn("timeline-row pb-3", rowGridClass)}
    >
      <span className="text-muted-foreground col-start-3 flex items-center gap-3 px-5 text-sm">
        {/* A gap needs 14+ days, so weeks is always >= 2 and plural. */}
        <span>{weeks} quiet weeks</span>
        <span className="border-border-strong flex-1 border-t border-dashed" />
      </span>
    </li>
  );
}

export function StateMessages({
  query,
  count,
  complete,
}: Readonly<{
  query: Parameters<typeof failedToLoad>[0] & RetryableRead;
  count: number;
  /** The whole horizon is loaded: an empty list means nothing lies ahead, not that more is coming. */
  complete: boolean;
}>) {
  if (failedToLoad(query)) {
    return (
      <div className={rowTextClass}>
        <LoadFailed
          message="Could not load the sessions."
          query={query}
          inline
        />
      </div>
    );
  }
  if (stillLoading(query)) {
    return <p className={noteClass}>Loading…</p>;
  }
  if (count === 0 && complete) {
    return <p className={noteClass}>No sessions ahead.</p>;
  }
  return null;
}

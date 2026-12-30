import { useState } from "react";

import {
  countdownParts,
  countdownPhase,
  countdownWakeAt,
  lastHourLabel,
} from "@/features/events/domain/next-countdown";
import type { ScheduleEntry } from "@/features/events/domain/schedule";
import {
  useLocalClock,
  useOnScreen,
  usePageVisible,
} from "@/lib/use-local-clock";
import { useNow, useWakeAt } from "@/lib/use-wake-at";

const SECOND = 1000;

function showsSeconds(entry: ScheduleEntry, now: Date): boolean {
  const kind = countdownPhase(entry, now)?.kind;
  return kind === "counting" || kind === "last-hour";
}

/** Ticks each second on its own clock while seen; the page only wakes for the phase changes. */
export function NextCountdown({ entry }: Readonly<{ entry: ScheduleEntry }>) {
  const [element, setElement] = useState<HTMLElement | null>(null);
  const onScreen = useOnScreen(element);
  const pageVisible = usePageVisible();
  const pageNow = useNow();
  const ticking = onScreen && pageVisible && showsSeconds(entry, pageNow);
  const now = useLocalClock(SECOND, ticking);
  useWakeAt(countdownWakeAt(entry, pageNow));
  const phase = countdownPhase(entry, now);
  if (phase === null || phase.kind === "ended") return null;
  if (phase.kind === "running") {
    return (
      <p
        ref={setElement}
        className="text-primary-ink-strong mt-2 inline-flex items-center gap-2 text-sm font-semibold"
      >
        <span
          aria-hidden="true"
          className="timeline-beacon bg-primary size-2 rounded-full"
        />
        Running now
      </p>
    );
  }
  if (phase.kind === "last-hour") {
    return (
      <p
        ref={setElement}
        className="text-primary-ink-strong mt-1 text-lg font-semibold tabular-nums"
      >
        {lastHourLabel(phase.msLeft)}
      </p>
    );
  }
  const parts = countdownParts(phase.msLeft);
  const tiles: [number, string][] = [
    [parts.days, "d"],
    [parts.hours, "h"],
    [parts.minutes, "m"],
    [parts.seconds, "s"],
  ];
  return (
    <div
      ref={setElement}
      aria-hidden="true"
      className="text-primary-ink-strong mt-1 flex gap-2 text-lg font-semibold tabular-nums"
    >
      {tiles.map(([value, unit], i) => (
        <span key={unit}>
          {i === 0 ? value : String(value).padStart(2, "0")}
          <span className="ml-px text-sm font-medium opacity-80">{unit}</span>
        </span>
      ))}
    </div>
  );
}

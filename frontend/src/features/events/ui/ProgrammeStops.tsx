import type { CSSProperties, ReactNode } from "react";

import {
  type Section,
  sectionAccentColor,
} from "@/features/events/domain/section";
import { ProgrammeThread } from "@/features/events/ui/ProgrammeThread";
import { SectionNode } from "@/features/events/ui/SectionNode";

export interface ProgrammeStop {
  readonly key: number;
  readonly section: Pick<
    Section,
    | "sectionType"
    | "sectionTypeAccentColor"
    | "sectionTypeIcon"
    | "sectionTypeId"
    | "title"
  >;
  /** The hour it starts at; left out while nobody chose one. */
  readonly at?: string | null;
  readonly minutes?: number | null;
  readonly children?: ReactNode;
}

function nameOf({ section: { sectionType, title } }: ProgrammeStop): string {
  return [sectionType, title].filter(Boolean).join(": ") || "Section";
}

/** A session's programme in short: its sections on one thread, each with what it holds. */
export function ProgrammeStops({
  label,
  stops,
  className,
}: Readonly<{
  label: string;
  stops: readonly ProgrammeStop[];
  className?: string;
}>) {
  return (
    <ul aria-label={label} className={className}>
      {stops.map((stop, index) => {
        const accent = sectionAccentColor(stop.section);
        const next = stops[index + 1];
        return (
          <li
            key={stop.key}
            className="group/stop grid grid-cols-[2.5rem_minmax(0,1fr)] gap-x-3.5"
            style={{ "--accent": accent } as CSSProperties}
          >
            <div className="relative">
              <ProgrammeThread
                sectionId={stop.key}
                from={accent}
                to={next ? sectionAccentColor(next.section) : "transparent"}
              />
              <SectionNode section={stop.section} accent={accent} compact />
            </div>
            <div className="min-w-0 pb-6 group-last/stop:pb-2">
              <p className="text-muted-foreground flex min-h-10 flex-wrap items-center gap-x-2 text-sm font-medium">
                {stop.at && <span className="tabular-nums">{stop.at}</span>}
                <span className="min-w-0 break-words text-[color-mix(in_srgb,var(--accent)_62%,var(--foreground))]">
                  {nameOf(stop)}
                </span>
                {stop.minutes ? (
                  <span className="tabular-nums">{stop.minutes} min</span>
                ) : null}
              </p>
              {stop.children}
            </div>
          </li>
        );
      })}
    </ul>
  );
}

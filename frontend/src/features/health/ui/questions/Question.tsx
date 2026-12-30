import type { ReactNode } from "react";

import type { Chapter } from "@/features/health/domain/finding-routing";
import { findingsFor } from "@/features/health/domain/finding-routing";
import type { HealthSnapshot } from "@/features/health/domain/health";
import type { HealthStatus } from "@/features/health/domain/status";
import { FindingList } from "@/features/health/ui/FindingList";
import { StatusPill } from "@/features/health/ui/StatusPill";

/**
 * One question: its answer in a word and a figure, what was found, the one thing that helps, and
 * beside them the evidence. A finding is stated only here, by the evidence it was read from.
 */
export function Question({
  id,
  title,
  status,
  snapshot,
  answer,
  help,
  children,
}: Readonly<{
  id: Chapter;
  title: string;
  status: HealthStatus;
  snapshot: HealthSnapshot;
  answer: ReactNode;
  help?: ReactNode;
  children: ReactNode;
}>) {
  const headingId = `${id}-heading`;
  return (
    <section
      id={id}
      aria-labelledby={headingId}
      className="border-border grid scroll-mt-20 grid-cols-1 gap-x-16 gap-y-10 border-t pt-10 pb-16 md:pt-14 md:pb-20 lg:grid-cols-[minmax(0,5fr)_minmax(0,7fr)]"
    >
      <div className="min-w-0">
        <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
          <h2
            id={headingId}
            className="font-display text-foreground text-2xl font-semibold tracking-[-0.025em] md:text-3xl"
          >
            {title}
          </h2>
          <StatusPill status={status} />
        </div>
        {answer}
        <FindingList
          findings={findingsFor(id, snapshot.diagnosis.findings)}
          snapshot={snapshot}
        />
        {help}
      </div>
      <div className="min-w-0">{children}</div>
    </section>
  );
}

/** The figure a question is answered with. The space keeps number and words apart when read aloud. */
export function Answer({
  value,
  unit,
  caption,
}: Readonly<{ value: ReactNode; unit?: string; caption: string }>) {
  return (
    <p className="mt-8">
      <span className="font-display text-foreground text-[4.5rem] leading-[0.9] font-semibold tracking-[-0.055em] md:text-[6.5rem]">
        {value}
      </span>
      {unit && (
        <span className="font-display text-foreground ml-1.5 text-2xl font-semibold tracking-[-0.03em] md:text-3xl">
          {" "}
          {unit}
        </span>
      )}{" "}
      <span className="text-muted-foreground mt-3 block text-base">
        {caption}
      </span>
    </p>
  );
}

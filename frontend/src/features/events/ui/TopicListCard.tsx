import type { ReactNode } from "react";

import { cn } from "@/lib/cn";

interface TopicListCardProps {
  leading?: ReactNode;
  /** Who presents it, drawn beside what is known about it. */
  people?: ReactNode;
  title: string;
  meta?: ReactNode;
  trailing?: ReactNode;
  className?: string;
}

/** The shared row of the planned, past and action item lists. */
export function TopicListCard({
  leading,
  people,
  title,
  meta,
  trailing,
  className,
}: Readonly<TopicListCardProps>) {
  return (
    <article className={cn("flex items-start gap-4 py-4 md:gap-6", className)}>
      {leading}
      <div className="flex min-w-0 flex-1 flex-col gap-1.5">
        <p className="text-foreground text-lg leading-snug font-semibold tracking-[-0.012em] text-pretty wrap-anywhere">
          {title}
        </p>
        {(people || meta) && (
          <div className="text-muted-foreground flex flex-wrap items-center gap-x-4 gap-y-1.5 text-sm">
            {people}
            {meta}
          </div>
        )}
      </div>
      {trailing && (
        <div className="flex shrink-0 items-center gap-2">{trailing}</div>
      )}
    </article>
  );
}

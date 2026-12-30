import type { ReactNode } from "react";

import { cn } from "@/lib/cn";

/** One named part of a session's page: a hairline, its name, and what belongs to it. */
export function SessionPart({
  title,
  count = 0,
  action,
  id,
  className,
  children,
}: Readonly<{
  title: string;
  /** Said beside the name; left out at zero. */
  count?: number;
  action?: ReactNode;
  id?: string;
  className?: string;
  children: ReactNode;
}>) {
  return (
    <section
      id={id}
      aria-label={title}
      className={cn("border-border scroll-mt-24 border-t pt-5", className)}
    >
      <div className="mb-3 flex min-h-9 flex-wrap items-center justify-between gap-x-3 gap-y-1">
        <h2 className="font-display text-foreground flex items-baseline gap-2 text-xl font-semibold tracking-[-0.02em]">
          {title}
          {count > 0 && (
            <span className="text-muted-foreground font-sans text-sm font-medium tabular-nums">
              {count}
            </span>
          )}
        </h2>
        {action}
      </div>
      {children}
    </section>
  );
}

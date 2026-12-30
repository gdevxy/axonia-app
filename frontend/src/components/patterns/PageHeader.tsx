import type { ReactNode } from "react";

import { cn } from "@/lib/cn";

interface PageHeaderProps {
  title: string;
  description?: ReactNode;
  action?: ReactNode;
  className?: string;
}

export function PageHeader({
  title,
  description,
  action,
  className,
}: Readonly<PageHeaderProps>) {
  return (
    // Stacked on a phone, side by side from the first breakpoint up. Kept here rather than at a
    // call site because every page with an action meets the same squeeze: at 390px a two-word
    // title wraps into whatever half the button leaves it, and a destructive action ends up
    // competing with the page title on the smallest screen there is. `items-start` holds in both
    // directions, so the action keeps its own width instead of stretching across the column.
    <header
      className={cn(
        "flex flex-col items-start gap-5 sm:flex-row sm:justify-between sm:gap-4",
        className,
      )}
    >
      <div className="flex min-w-0 flex-col gap-3">
        <h1 className="font-display text-foreground text-4xl font-semibold tracking-[-0.035em] text-balance wrap-anywhere md:text-5xl">
          {title}
        </h1>
        {description !== undefined && (
          <p className="text-muted-foreground max-w-prose text-lg">
            {description}
          </p>
        )}
      </div>
      {action}
    </header>
  );
}

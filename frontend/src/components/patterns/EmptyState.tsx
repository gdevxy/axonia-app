import type { ReactNode } from "react";

import { cn } from "@/lib/cn";

interface EmptyStateProps {
  title: string;
  description?: ReactNode;
  action?: ReactNode;
  className?: string;
  icon?: ReactNode;
}

export function EmptyState({
  title,
  description,
  action,
  className,
  icon,
}: Readonly<EmptyStateProps>) {
  return (
    <div
      className={cn(
        "border-border flex flex-col items-start gap-2 border-t py-10",
        className,
      )}
    >
      {icon && (
        <span
          aria-hidden="true"
          className="text-muted-foreground mb-1 [&>svg]:size-7"
        >
          {icon}
        </span>
      )}
      <p className="font-display text-foreground text-2xl font-semibold tracking-[-0.025em] text-balance">
        {title}
      </p>
      {description && (
        <p className="text-muted-foreground max-w-[60ch] text-base">
          {description}
        </p>
      )}
      {action && <div className="mt-3">{action}</div>}
    </div>
  );
}

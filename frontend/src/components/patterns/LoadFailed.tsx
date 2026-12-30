import { useRef } from "react";
import { Link } from "react-router-dom";

import { Button, buttonClass } from "@/components/ui/Button";
import type { RetryableRead } from "@/lib/failed-to-load";
import { useReportsDroppedFocus } from "@/lib/use-answered-after-failing";

interface LoadFailedProps {
  message: string;
  query: RetryableRead;
  /** Under a page's own header, as the app's other page errors sit, rather than filling the
   *  screen in place of a whole surface. */
  inline?: boolean;
  /** A way out beside the retry, for a failure that takes the whole screen. */
  onward?: Readonly<{ to: string; label: string }>;
}

/** What shows in place of what could not load, given the query that failed. It must not read
 *  that query through a hook of its own: a new observer refetches a failed query on mount. */
export function LoadFailed({
  message,
  query,
  inline = false,
  onward,
}: Readonly<LoadFailedProps>) {
  const root = useRef<HTMLDivElement>(null);
  useReportsDroppedFocus(root);
  const retry = (
    <Button
      variant={inline ? "outline" : "primary"}
      size={inline ? "sm" : "md"}
      onPress={() => void query.refetch()}
      isPending={query.isFetching}
    >
      Try again
    </Button>
  );
  if (inline) {
    return (
      <div ref={root} className="flex flex-col items-start gap-3">
        <p role="alert" className="text-danger-ink text-base">
          {message}
        </p>
        {retry}
      </div>
    );
  }
  return (
    <div
      ref={root}
      className="bg-background text-foreground flex min-h-full flex-col items-center justify-center gap-4 px-6 text-center"
    >
      <p
        role="alert"
        className="font-display text-foreground max-w-[24ch] text-2xl font-semibold tracking-[-0.025em] text-balance"
      >
        {message}
      </p>
      <div className="flex flex-wrap items-center justify-center gap-2">
        {retry}
        {onward !== undefined && (
          <Link to={onward.to} className={buttonClass("ghost")}>
            {onward.label}
          </Link>
        )}
      </div>
    </div>
  );
}

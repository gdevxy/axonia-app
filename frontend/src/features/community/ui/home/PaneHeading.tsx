import type { ReactNode } from "react";

import { cn } from "@/lib/cn";

/** The line above a session's name and the name itself, the largest words on the page. */
export function PaneHeading({
  when,
  long = false,
  children,
}: Readonly<{
  when: ReactNode;
  /** A name of many words, set smaller so the talks beneath it stay in sight. */
  long?: boolean;
  children: ReactNode;
}>) {
  return (
    <header className="shrink-0">
      {when !== null && (
        <div className="text-muted-foreground text-base text-balance">
          {when}
        </div>
      )}
      <h1
        className={cn(
          "font-display text-foreground mt-2 font-semibold tracking-[-0.035em] text-balance break-words",
          long
            ? "text-[clamp(1.625rem,2.3vw,2.25rem)]"
            : "text-[clamp(2rem,3.3vw,3.125rem)]",
          "leading-[1.08]",
        )}
      >
        {children}
      </h1>
    </header>
  );
}

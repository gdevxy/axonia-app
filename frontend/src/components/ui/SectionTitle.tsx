import type { ReactNode } from "react";

import { cn } from "@/lib/cn";

interface SectionTitleProps {
  id?: string;
  tone?: "default" | "danger";
  children: ReactNode;
}

/** The heading of one part of a page, under the page's own. */
export function SectionTitle({
  id,
  tone = "default",
  children,
}: Readonly<SectionTitleProps>) {
  return (
    <h2
      id={id}
      className={cn(
        "font-display text-foreground text-2xl font-semibold tracking-[-0.025em] text-balance wrap-anywhere",
        tone === "danger" && "text-danger-ink",
      )}
    >
      {children}
    </h2>
  );
}

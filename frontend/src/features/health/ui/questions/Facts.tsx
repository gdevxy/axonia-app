import type { ReactNode } from "react";

import type { Trend } from "@/features/health/domain/health";
import { TrendNote } from "@/features/health/ui/TrendNote";

/** The smaller readings under a drawing, in one row between hairlines. */
export function Facts({ children }: Readonly<{ children: ReactNode }>) {
  return <ul className="mt-8 flex flex-wrap gap-x-10 gap-y-5">{children}</ul>;
}

/** A number over its caption, spaced so that reading the text in one run keeps the parts apart. */
export function Fact({
  value,
  caption,
  trend,
}: Readonly<{ value: number; caption: string; trend?: Trend }>) {
  return (
    <li className="min-w-[7.5rem]">
      <span className="flex flex-wrap items-baseline gap-x-2">
        <span className="font-display text-foreground text-[1.75rem] leading-none font-semibold tracking-[-0.03em] tabular-nums">
          {value}
        </span>{" "}
        {trend && <TrendNote current={value} trend={trend} />}
      </span>{" "}
      <span className="text-muted-foreground mt-1.5 block text-xs">
        {caption}
      </span>
    </li>
  );
}

/** An empty reading said in a line, where its drawing would otherwise be a blank. */
export function NothingToDraw({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <p className="text-muted-foreground border-border-strong mt-6 border-t border-dashed pt-4">
      {children}
    </p>
  );
}

export function EvidenceTitle({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <h3 className="text-foreground text-base font-semibold">{children}</h3>
  );
}

import type { ReactNode } from "react";

import { cn } from "@/lib/cn";

/** Where threads meet: a lit ring in the strand's colour around an icon or a number. */
export function Knot({
  name,
  className,
  children,
}: Readonly<{
  /** What a thread ties to it by. */
  name?: string;
  className?: string;
  children?: ReactNode;
}>) {
  return (
    <span
      data-knot={name}
      className={cn(
        "bg-background font-display text-strand-ink border-strand/60 grid size-13 shrink-0 place-items-center rounded-full border-[1.5px] text-lg font-semibold tabular-nums shadow-[0_0_1.75rem_color-mix(in_srgb,var(--strand)_40%,transparent)] [&_svg]:size-5.5",
        className,
      )}
    >
      {children}
    </span>
  );
}

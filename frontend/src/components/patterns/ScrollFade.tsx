import { type ReactNode, useRef } from "react";

import { cn } from "@/lib/cn";
import { useScrollEdges } from "@/lib/use-scroll-edges";

/**
 * Content that gives way inside a column of fixed height: it scrolls once it does not fit, and
 * fades where more of it is hidden. Wider than its content, so a glow at the side is not cut. The
 * keyboard reaches it only while it scrolls.
 */
export function ScrollFade({
  label,
  children,
}: Readonly<{ label: string; children: ReactNode }>) {
  const box = useRef<HTMLDivElement>(null);
  const { above, below } = useScrollEdges(box);
  const reachable =
    above || below
      ? { role: "region", "aria-label": label, tabIndex: 0 }
      : undefined;
  return (
    <div
      ref={box}
      {...reachable}
      className={cn(
        "focus-visible:ring-focus-ring relative -mx-4 mt-3 min-h-0 overflow-y-auto rounded-md px-4 outline-none focus-visible:ring-2",
        above && "mask-t-from-[calc(100%-2.5rem)]",
        below && "mask-b-from-[calc(100%-3.5rem)]",
      )}
    >
      <div>{children}</div>
    </div>
  );
}

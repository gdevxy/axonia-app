import { ChevronDown } from "lucide-react";
import { type ReactNode, useRef } from "react";

import { usePageGoesOn } from "@/components/patterns/use-page-goes-on";
import { cn } from "@/lib/cn";
import { useMediaQuery } from "@/lib/use-media-query";

/** Where the window's lower edge is for a reader: above the bar a small screen keeps there. */
const LOWER_EDGE =
  "bottom-7.5 max-lg:bottom-[calc(5.3125rem+max(0.375rem,env(safe-area-inset-bottom)))]";

/** Fades what lies under the button into the page, so no word or control runs into it. */
const GROUND =
  "from-background absolute -inset-x-4 -bottom-7.5 h-20 bg-linear-to-t from-70% to-transparent transition-opacity duration-300 md:right-auto md:left-1/2 md:w-80 md:-translate-x-1/2 md:mask-x-from-60%";

/**
 * A first screen and what follows it, with a button on the edge between them that leads there
 * until the page has moved. Where the first screen is taller than the window, the button waits at
 * the window's lower edge instead.
 */
export function PageGoesOn({
  label,
  cue = "More",
  first,
  offered = true,
  children,
}: Readonly<{
  /** What waits below, as the button's name. */
  label: string;
  /** The words on the button, which its name holds too. */
  cue?: string;
  first: ReactNode;
  /** Whether to offer the way at all. */
  offered?: boolean;
  children: ReactNode;
}>) {
  const hint = useRef<HTMLDivElement>(null);
  const next = useRef<HTMLDivElement>(null);
  const way = usePageGoesOn(hint, next);
  const reduced = useMediaQuery("(prefers-reduced-motion: reduce)");
  const goThere = () => {
    next.current?.scrollIntoView({
      block: "start",
      behavior: reduced ? "instant" : "smooth",
    });
    next.current?.focus({ preventScroll: true });
  };
  return (
    <>
      <div className="relative">
        {first}
        <div
          ref={hint}
          data-way={way}
          className={cn(
            "pointer-events-none sticky z-10 h-8 md:h-10",
            LOWER_EDGE,
          )}
        >
          <div
            aria-hidden
            data-way-ground
            className={cn(
              GROUND,
              (!offered || way !== "waiting") && "opacity-0",
            )}
          />
          {offered && (
            <button
              type="button"
              aria-label={label}
              onClick={goThere}
              className={cn(
                "border-border-strong bg-surface text-foreground hover:bg-surface-sunken focus-visible:ring-focus-ring pointer-events-auto absolute -bottom-5.5 left-1/2 flex min-h-11 -translate-x-1/2 cursor-pointer items-center gap-1.5 rounded-full border pr-4 pl-5 text-sm font-semibold whitespace-nowrap shadow-md transition-[opacity,visibility] duration-300 outline-none focus-visible:ring-2",
                way === "gone" && "invisible opacity-0",
              )}
            >
              {cue}
              <ChevronDown size={18} aria-hidden />
            </button>
          )}
        </div>
      </div>
      <div ref={next} tabIndex={-1} className="scroll-mt-6 outline-none">
        {children}
      </div>
    </>
  );
}

import type { ReactNode } from "react";

import { NerveVeil } from "@/components/nerve/NerveVeil";
import { useRingBackdrop } from "@/components/nerve/use-nerve";
import { ThemeToggle } from "@/components/patterns/ThemeToggle";
import { Logo } from "@/components/ui/Logo";
import { cn } from "@/lib/cn";

interface PreviewFrameProps {
  children: ReactNode;
  /**
   * A top-level route has no ancestor that already sizes it, so it defaults to `min-h-dvh`: a
   * floor against the real viewport that still lets a tall page grow past it. A screen mounted
   * inside an already viewport-sized box (the offline-organization screen, under a banner that
   * has already spent part of that viewport) instead needs to exactly fill what its ancestor
   * carved out, or the floor itself becomes the overflow.
   */
  fill?: boolean;
}

/** The frame of every page outside the app's shells: a few words beside the ring no one has
 *  threaded yet. */
export function PreviewFrame({
  children,
  fill = false,
}: Readonly<PreviewFrameProps>) {
  useRingBackdrop();
  return (
    <div className={cn("flex flex-col", fill ? "h-full" : "min-h-dvh")}>
      <NerveVeil side="under" />
      <div className="flex items-center justify-between bg-[linear-gradient(180deg,var(--background)_35%,transparent)] px-5 py-3 sm:px-[5vw] md:py-4">
        <Logo />
        <ThemeToggle />
      </div>
      <main className="undrawn:max-lg:justify-start undrawn:max-lg:pt-[14svh] flex w-full flex-1 flex-col justify-end px-5 pt-[34svh] pb-14 sm:px-[5vw] lg:justify-center lg:pt-6 lg:pb-24">
        <div className="undrawn:max-lg:before:hidden relative isolate max-lg:before:absolute max-lg:before:-inset-x-5 max-lg:before:-top-28 max-lg:before:-bottom-14 max-lg:before:-z-10 max-lg:before:bg-[linear-gradient(180deg,transparent,var(--background)_7rem)] max-lg:sm:before:-inset-x-[5vw]">
          <div className="flex max-w-[36rem] flex-col items-start gap-6 lg:max-w-[min(36rem,38vw)]">
            {children}
          </div>
        </div>
      </main>
    </div>
  );
}

/** The one heading of a page in the frame. */
export function PreviewTitle({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <h1 className="font-display text-foreground text-[clamp(2.25rem,4.4vw,4rem)] leading-[1.03] font-semibold tracking-[-0.04em] text-balance wrap-anywhere">
      {children}
    </h1>
  );
}

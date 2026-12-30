import type { ReactNode, RefObject } from "react";

import type { Community } from "@/features/community/domain/community";
import { GuildLine } from "@/features/community/ui/home/GuildLine";
import { cn } from "@/lib/cn";

/** Holds a wide page's words off the moving light: a ground that starts at the window's own edge,
 *  however far the page is from it, and thins out towards the picture. */
function Veil() {
  return (
    <div
      aria-hidden
      className="from-background via-background/85 pointer-events-none absolute -top-8 -bottom-28 left-[calc(50%-50vw)] -z-10 w-[calc(112vw-50%-2rem)] bg-linear-to-r from-30% to-transparent mask-t-from-95% max-md:hidden"
    />
  );
}

/** The same ground on a phone, where the picture is above: it follows the words, however many
 *  they are, and reaches down past the line of sessions. */
const PHONE_VEIL =
  "undrawn:before:hidden before:pointer-events-none before:absolute before:-inset-x-4 before:-top-20 before:-bottom-40 before:-z-10 before:bg-[linear-gradient(180deg,transparent,var(--background)_5rem)] md:before:hidden";

/** The bar a visitor sees takes its height out of the first screen; the two change together when
 *  it folds away, so what follows stands still. */
const UNDER_THE_VISITING_BAR =
  "in-[main:has([data-visiting=open])]:[--visiting:4.875rem] motion-safe:in-[main:has([data-visiting])]:transition-[min-height] duration-300 ease-out";

/**
 * The first screen: the picture on one side, or above on a phone, and the words beside it. It
 * ends short of the window, so the edge of what follows says that the page goes on.
 */
export function GuildStage({
  community,
  stageRef,
  line,
  children,
}: Readonly<{
  community: Community;
  stageRef?: RefObject<HTMLElement | null>;
  line?: ReactNode;
  children: ReactNode;
}>) {
  return (
    <section
      ref={stageRef}
      aria-label="Sessions through time"
      className={cn(
        "undrawn:min-h-96 undrawn:md:min-h-112 relative isolate flex min-h-[calc(100dvh-16rem-var(--visiting,0rem))] touch-pan-y flex-col md:min-h-[calc(100dvh-15rem-var(--visiting,0rem))]",
        UNDER_THE_VISITING_BAR,
      )}
    >
      <Veil />
      <div className="undrawn:max-md:justify-start undrawn:max-md:pt-4 flex flex-1 flex-col justify-end pt-[20dvh] pb-6 md:w-[min(35rem,45vw)] md:justify-center md:pt-0 md:pb-8">
        <div className={cn("relative flex flex-col", PHONE_VEIL)}>
          <GuildLine community={community} />
          {children}
        </div>
      </div>
      {line}
    </section>
  );
}

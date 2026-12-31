import type { ReactNode, RefObject } from "react";

import { cn } from "@/lib/cn";

/** Holds a wide page's words off the moving light: a ground that starts at the window's own edge,
 *  however far the page is from it, and thins out towards the picture. */
function Veil() {
  return (
    <div
      aria-hidden
      className="from-background via-background/88 pointer-events-none absolute -top-8 -bottom-56 left-[calc(50%-50vw)] -z-10 w-[calc(118vw-50%-2rem)] bg-linear-to-r from-34% to-transparent mask-t-from-95% max-md:hidden"
    />
  );
}

/** The same ground on a phone, where the picture is above: it follows the words, however many
 *  they are, and reaches down past the line of sessions. */
const PHONE_VEIL =
  "undrawn:before:hidden before:pointer-events-none before:absolute before:-inset-x-4 before:-top-20 before:-bottom-40 before:-z-10 before:bg-[linear-gradient(180deg,transparent,var(--background)_5rem)] md:before:hidden";

/** On a phone the line crosses the picture's lower end, on a ground of its own. */
const LINE_PLACE =
  "relative shrink-0 empty:hidden max-md:order-first max-md:mb-6 undrawn:max-md:mt-12 undrawn:before:hidden before:pointer-events-none before:absolute before:-inset-x-4 before:-top-10 before:-bottom-6 before:-z-10 before:bg-[linear-gradient(180deg,transparent,var(--background)_4.5rem)] md:before:hidden";

/** The bar a visitor sees takes its height out of the first screen; the two change together when
 *  it folds away, so what follows stands still. */
const UNDER_THE_VISITING_BAR =
  "in-[main:has([data-visiting=open])]:[--visiting:4.875rem] motion-safe:in-[main:has([data-visiting])]:transition-[min-height,max-height] duration-300 ease-out";

/** On a desk the words never push the line out of the window: the programme scrolls instead. */
const WITHIN_THE_WINDOW =
  "md:max-h-[max(30rem,calc(100dvh-15rem-var(--visiting,0rem)))]";

/**
 * The first screen: the picture on one side, or above on a phone, and the words beside it. It
 * ends short of the window, so the edge of what follows says that the page goes on. The line of
 * sessions stands at its foot, or on a phone above the words, where their length cannot move it.
 */
export function GuildStage({
  stageRef,
  line,
  children,
}: Readonly<{
  stageRef?: RefObject<HTMLElement | null>;
  line?: ReactNode;
  children: ReactNode;
}>) {
  return (
    <section
      ref={stageRef}
      aria-label="Sessions through time"
      className={cn(
        "undrawn:min-h-96 undrawn:md:min-h-112 undrawn:pt-4 undrawn:md:pt-0 relative isolate flex min-h-[calc(100dvh-16rem-var(--visiting,0rem))] touch-pan-y flex-col pt-[15dvh] md:min-h-[calc(100dvh-15rem-var(--visiting,0rem))] md:pt-0",
        WITHIN_THE_WINDOW,
        UNDER_THE_VISITING_BAR,
      )}
    >
      <Veil />
      <div className="flex min-h-0 flex-1 flex-col pb-6 md:w-[min(35rem,45vw)] md:justify-center md:pb-8">
        <div className={cn("relative flex min-h-0 flex-col", PHONE_VEIL)}>
          {children}
        </div>
      </div>
      <div className={LINE_PLACE}>{line}</div>
    </section>
  );
}

import { Wordmark } from "@/cloud/components/ui/Wordmark";
import { ThemeToggle } from "@/components/patterns/ThemeToggle";
import { Button } from "@/components/ui/Button";
import { cn } from "@/lib/cn";

import { useMarketingActions } from "../marketing-actions";

const LINK =
  "text-foreground focus-visible:ring-focus-ring hidden min-h-11 items-center rounded-full px-3 text-sm font-semibold outline-none hover:underline hover:underline-offset-4 focus-visible:ring-2 md:inline-flex";

/** `showStart` keeps the primary action one click away once the first one has scrolled off.
 *  `overText` closes the ground behind the bar while words pass under it. */
export function MarketingTopBar({
  showStart = false,
  overText = false,
}: Readonly<{ showStart?: boolean; overText?: boolean }>) {
  const { startFree, signIn } = useMarketingActions();
  return (
    <header
      className={cn(
        "fixed inset-x-0 top-0 z-20 before:pointer-events-none before:absolute before:inset-x-0 before:top-0 before:-z-10",
        overText
          ? "before:h-32 before:bg-[linear-gradient(180deg,var(--background)_60%,transparent)]"
          : "before:h-24 before:bg-[linear-gradient(180deg,var(--background)_0,color-mix(in_srgb,var(--background)_92%,transparent)_58%,transparent)]",
      )}
    >
      <div className="flex items-center justify-between gap-3 px-5 py-3 sm:px-[5vw] md:py-4">
        <Wordmark />
        <nav aria-label="axonia" className="flex items-center gap-1 sm:gap-2">
          <a href="#ways" className={LINK}>
            On own servers
          </a>
          <Button
            variant={showStart ? "ghost" : "outline"}
            onPress={signIn}
            className={cn(showStart && "max-sm:hidden")}
          >
            Sign in
          </Button>
          {showStart && (
            <Button
              onPress={startFree}
              className="motion-safe:animate-[slot-in_0.3s_ease_both]"
            >
              Start a guild
            </Button>
          )}
          <ThemeToggle />
        </nav>
      </div>
    </header>
  );
}

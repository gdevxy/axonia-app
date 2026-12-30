import { Plus } from "lucide-react";

import { ThemeToggle } from "@/components/patterns/ThemeToggle";
import { Button } from "@/components/ui/Button";
import { Logo } from "@/components/ui/Logo";
import { AccountMenu } from "@/features/identity/ui/AccountMenu";

/**
 * The lobby's slim chrome — the whole org-less state has no rail, so this
 * one bar carries the brand and the three standing controls: create
 * (always visible, icon-only below `sm`), theme, account.
 */
export function LobbyTopbar({ onCreate }: Readonly<{ onCreate: () => void }>) {
  return (
    <header className="flex h-16 items-center gap-1.5 bg-[linear-gradient(180deg,var(--background)_35%,transparent)] px-5 sm:px-[5vw] lg:h-[4.5rem]">
      <span className="flex items-center gap-2.5">
        <Logo size={32} />
        {/* The Logo's SVG already announces "Axonia"; the wordmark is visual. */}
        <span
          aria-hidden="true"
          className="font-display text-foreground text-lg font-bold"
        >
          axonia
        </span>
      </span>
      <span className="flex-1" />
      <Button
        variant="outline"
        aria-label="New community"
        onPress={onCreate}
        className="max-sm:size-11 max-sm:p-0"
      >
        <Plus size={16} aria-hidden />
        <span className="hidden sm:inline">New community</span>
      </Button>
      <ThemeToggle />
      <AccountMenu />
    </header>
  );
}

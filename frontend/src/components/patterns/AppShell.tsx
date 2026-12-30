import { type ReactNode, useLayoutEffect } from "react";

import { useNerveStore } from "@/components/nerve/use-nerve";
import { useMainScroll } from "@/components/patterns/main-scroll";
import { MorphPage } from "@/components/patterns/morph/MorphPage";
import type { NavGroup, NavItem } from "@/components/patterns/nav-types";
import { PlaceNav } from "@/components/patterns/PlaceNav";
import {
  shellChrome,
  type ShellName,
} from "@/components/patterns/shell-chrome";
import { type ShellTab, ShellTabBar } from "@/components/patterns/ShellTabBar";
import { SideList } from "@/components/patterns/SideList";
import { NoticeLine } from "@/components/ui/NoticeLine";
import { AccountMenu } from "@/features/identity/ui/AccountMenu";
import { cn } from "@/lib/cn";

/**
 * The frame every signed-in page stands in: one bar at the top, the page, and on a narrow screen
 * the same places again within reach of the thumb. The bar is mounted once at every width, so a
 * control in it may write. The ground is left open: the nerve is drawn behind the whole frame.
 */
export function AppShell({
  shell,
  identity,
  places,
  side = [],
  trail,
  actions,
  tabs,
  tabsAriaLabel,
  mainClassName,
  children,
}: Readonly<{
  /** Which shell this is: a morph holds its chrome still only between pages of the same shell. */
  shell: ShellName;
  /** Who this place belongs to, at the bar's left. */
  identity: ReactNode;
  places: { label: string; items: ReadonlyArray<NavItem> };
  /** A second list of places beside the page, for a surface with more sections than a bar holds. */
  side?: ReadonlyArray<NavGroup>;
  /** Where a page below one of the places stands. */
  trail?: ReactNode;
  actions?: ReactNode;
  tabs: ReadonlyArray<ShellTab>;
  tabsAriaLabel: string;
  mainClassName: string;
  children: ReactNode;
}>) {
  // Only <main> scrolls, so it keeps and restores its own position.
  const { ref: mainRef, onScroll: onMainScroll } = useMainScroll();
  const nerve = useNerveStore();
  // Lit for where this page stands, and in full for whatever comes after it.
  useLayoutEffect(() => {
    nerve.scrolled(mainRef.current?.scrollTop ?? 0);
    return () => nerve.scrolled(0);
  }, [nerve, mainRef]);
  return (
    <div className="text-foreground flex h-full flex-col overflow-hidden">
      <header
        {...shellChrome("header", shell)}
        data-testid={`${shell}-bar`}
        className="from-background via-background/75 relative z-20 flex h-16 shrink-0 items-center gap-1.5 bg-linear-to-b to-transparent px-4 sm:gap-3 md:px-6 lg:h-[4.5rem] lg:gap-4 lg:px-8 xl:gap-7"
      >
        <button
          type="button"
          onClick={() => mainRef.current?.focus()}
          className="bg-foreground text-background sr-only rounded-full px-5 py-2.5 text-sm font-semibold focus:not-sr-only focus:absolute focus:left-4 focus:z-10"
        >
          Skip to the page
        </button>
        <div className="flex min-w-0 flex-1 items-center gap-4 lg:flex-initial">
          {identity}
        </div>
        <PlaceNav label={places.label} items={places.items} />
        <div className="ml-auto flex shrink-0 items-center gap-1 sm:gap-1.5 md:gap-2.5">
          {actions}
          <AccountMenu />
        </div>
      </header>
      <NoticeLine />
      {/* `relative` so <main> is the containing block for the absolutely positioned
          elements inside it, react-aria's visually-hidden inputs above all. Without it
          theirs is the initial containing block, so <main>'s overflow does not clip them
          and each one below the fold extends the *document's* scroll area: a second
          scrollbar beside main's own, scrolling nothing but empty space. */}
      <div className="flex min-h-0 flex-1">
        {side.length > 0 && <SideList groups={side} testId={`${shell}-side`} />}
        <MorphPage>
          <main
            ref={mainRef}
            tabIndex={-1}
            onScroll={(event) => {
              onMainScroll(event);
              nerve.scrolled(event.currentTarget.scrollTop);
            }}
            className="relative min-h-0 min-w-0 flex-1 overflow-y-auto outline-none"
          >
            <div className={cn(mainClassName, side.length > 0 && "max-w-5xl")}>
              {trail}
              {children}
            </div>
          </main>
        </MorphPage>
      </div>
      <ShellTabBar
        ariaLabel={tabsAriaLabel}
        testId={`${shell}-tabs`}
        tabs={tabs}
        chrome={shellChrome("tabs", shell)}
      />
    </div>
  );
}

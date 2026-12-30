import { Link, useLocation } from "react-router-dom";

import type { NavItem } from "@/components/patterns/nav-types";
import { isItemActive } from "@/components/patterns/shell-nav";
import { cn } from "@/lib/cn";

/**
 * The places of a shell as words in the bar, with their icons where these leave the name beside them
 * its room. Below `lg` the bottom bar carries them instead.
 */
export function PlaceNav({
  label,
  items,
}: Readonly<{ label: string; items: ReadonlyArray<NavItem> }>) {
  const { pathname } = useLocation();
  if (items.length === 0) return null;
  return (
    <nav aria-label={label} className="hidden shrink-0 lg:block">
      <ul className="flex items-center xl:gap-1">
        {items.map((item) => {
          const active = isItemActive(item, pathname);
          return (
            <li key={item.to}>
              <Link
                to={item.to}
                aria-current={active ? "page" : undefined}
                className={cn(
                  "focus-visible:ring-focus-ring relative flex h-10 items-center gap-2 rounded-full px-2 text-sm font-medium whitespace-nowrap transition-colors outline-none focus-visible:ring-2 xl:px-3",
                  "after:absolute after:inset-x-2 after:bottom-0.5 after:h-0.5 after:rounded-full after:transition-colors xl:after:inset-x-3",
                  active
                    ? "text-foreground after:bg-[var(--focus-ring)]"
                    : "text-muted-foreground hover:text-foreground after:bg-transparent",
                )}
              >
                <span
                  aria-hidden
                  className={cn(
                    "hidden shrink-0 transition-colors min-[90rem]:block [&_svg]:size-4",
                    active && "text-[var(--focus-ring)]",
                  )}
                >
                  {item.icon}
                </span>
                {item.label}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}

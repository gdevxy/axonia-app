import { Link, useLocation } from "react-router-dom";

import type { NavGroup } from "@/components/patterns/nav-types";
import { isItemActive } from "@/components/patterns/shell-nav";
import { cn } from "@/lib/cn";

/** The sections of a surface that has more of them than a bar holds, beside the page from `md`. */
export function SideList({
  groups,
  testId,
}: Readonly<{ groups: ReadonlyArray<NavGroup>; testId: string }>) {
  const { pathname } = useLocation();
  return (
    <aside
      data-testid={testId}
      className="relative hidden w-[calc(15rem_+_max(0rem,(100vw_-_80rem)/2))] shrink-0 flex-col gap-6 overflow-y-auto py-8 pl-[max(0.75rem,calc((100vw_-_80rem)/2))] md:flex lg:pl-[max(1.25rem,calc((100vw_-_80rem)/2))]"
    >
      {groups.map((group) => (
        <nav
          key={group.label}
          aria-label={group.label}
          className={cn(
            "flex flex-col gap-0.5",
            group.chrome === "divider" && "border-border border-t pt-6",
          )}
        >
          {(group.chrome ?? "header") === "header" && (
            <p className="text-muted-foreground px-3 pb-1.5 text-sm">
              {group.label}
            </p>
          )}
          {group.items.map((item) => {
            const active = isItemActive(item, pathname);
            return (
              <Link
                key={item.to}
                to={item.to}
                aria-current={active ? "page" : undefined}
                className={cn(
                  "focus-visible:ring-focus-ring flex min-h-10 items-center rounded-full px-3 text-sm font-medium transition-colors outline-none focus-visible:ring-2",
                  active
                    ? "bg-surface-sunken text-foreground"
                    : "text-muted-foreground hover:text-foreground",
                )}
              >
                {item.label}
              </Link>
            );
          })}
        </nav>
      ))}
    </aside>
  );
}

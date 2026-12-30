import type { NavItem } from "@/components/patterns/nav-types";
import { cn } from "@/lib/cn";

/** Bottom-bar tab styling (mobile). */
export function tabClass({ isActive }: { isActive: boolean }) {
  return cn(
    "flex min-w-11 flex-auto flex-col items-center min-h-12 justify-center gap-0.5 rounded-md text-[0.875rem] font-medium whitespace-nowrap transition-colors outline-none focus-visible:ring-2 focus-visible:ring-focus-ring",
    isActive
      ? "text-foreground [&_svg]:text-primary-ink"
      : "text-muted-foreground",
  );
}

/** A link inside the mobile sheet/dialog. */
export function sheetLinkClass({ isActive }: { isActive: boolean }) {
  return cn(
    "flex items-center min-h-12 gap-3 rounded-lg px-3 text-base transition-colors outline-none focus-visible:ring-2 focus-visible:ring-focus-ring",
    isActive
      ? "bg-surface-sunken text-foreground font-semibold"
      : "text-foreground hover:bg-surface-sunken",
  );
}

export const groupHeaderClass = "text-muted-foreground px-3 text-sm";

/** True when `pathname` is `prefix` itself or a segment below it. A bare prefix
 *  test would light `/library` for `/library-types`. */
function isUnder(prefix: string, pathname: string): boolean {
  return pathname === prefix || pathname.startsWith(`${prefix}/`);
}

/** Active on exact match when `end`, else on the path or anything below it, and
 *  in either case on a path the item owns. Ownership is what keeps a section lit
 *  while one of its sub-pages is open, which no prefix rule can express. */
export function isPathActive(
  to: string,
  pathname: string,
  end: boolean,
  owns: readonly string[],
): boolean {
  const own = end ? pathname === to : isUnder(to, pathname);
  return own || owns.some((path) => isUnder(path, pathname));
}

export function isItemActive(item: NavItem, pathname: string): boolean {
  return isPathActive(item.to, pathname, item.end ?? false, item.owns ?? []);
}

import { Link } from "react-router-dom";

import {
  segmentedGroupClass,
  segmentedItemClass,
  segmentedSelectedClass,
} from "@/components/ui/segmented-styles";
import type { SubPlace } from "@/features/community/ui/community-shell-nav";
import { cn } from "@/lib/cn";

/** The pages that share one place. Some differ in the query alone, so each says itself whether it is open. */
export function SubPlaces({ pages }: Readonly<{ pages: readonly SubPlace[] }>) {
  if (pages.length === 0) return null;
  return (
    <nav
      aria-label="In this place"
      className={cn(
        segmentedGroupClass,
        "mb-6 max-md:-ml-1 md:mx-auto md:flex md:w-fit",
      )}
    >
      {pages.map(({ to, label, current }) => (
        <Link
          key={label}
          to={to}
          aria-current={current ? "page" : undefined}
          className={cn(
            segmentedItemClass,
            "no-underline",
            current && segmentedSelectedClass,
          )}
        >
          {label}
        </Link>
      ))}
    </nav>
  );
}

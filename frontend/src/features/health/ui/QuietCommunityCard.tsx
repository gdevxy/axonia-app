import { Link } from "react-router-dom";

import { buttonClass } from "@/components/ui/Button";
import { plural } from "@/lib/plural";

/**
 * A dormant community gets exactly one next move on the whole page. A viewer who cannot schedule,
 * such as an organization role reading health without joining, gets none.
 */
export function QuietCommunityCard({
  slug,
  joins,
  canSchedule,
}: Readonly<{ slug: string; joins: number; canSchedule: boolean }>) {
  return (
    <section className="border-border flex flex-col items-start gap-6 border-t py-10 md:flex-row md:items-end md:justify-between">
      <div>
        <h2 className="font-display text-foreground text-2xl font-semibold tracking-[-0.025em]">
          This community is quiet
        </h2>
        <p className="text-muted-foreground mt-3 max-w-[52ch]">
          {joins === 0
            ? "Nothing is scheduled."
            : `${plural(joins, "member")} joined and nothing has been scheduled since.`}{" "}
          A dormant community is not a bad number, it is a moment where one
          session restarts the rhythm.
        </p>
      </div>
      {canSchedule && (
        <Link
          to={`/communities/${slug}/schedule`}
          className={buttonClass("primary", "md", "shrink-0")}
        >
          Schedule a session
        </Link>
      )}
    </section>
  );
}

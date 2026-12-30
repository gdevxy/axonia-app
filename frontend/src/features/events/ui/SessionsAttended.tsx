import { Link, useParams } from "react-router-dom";

import { LoadFailed } from "@/components/patterns/LoadFailed";
import { PAGE_FRAME_LIST } from "@/components/patterns/page-frame";
import { Button } from "@/components/ui/Button";
import type { useAttendedSessions } from "@/features/events/api/use-attended-sessions";
import type { AttendedSession } from "@/features/events/domain/attended-session";
import { declaredOn } from "@/lib/declared-on";
import { failedToLoad } from "@/lib/failed-to-load";

function Heading({ total }: Readonly<{ total: number | null }>) {
  return (
    <h2 className="font-display text-foreground text-2xl font-semibold tracking-[-0.025em]">
      Sessions attended
      {total !== null && (
        <span className="text-muted-foreground ms-2 font-normal tabular-nums">
          {total}
        </span>
      )}
    </h2>
  );
}

function Row({
  session,
  scoped,
}: Readonly<{ session: AttendedSession; scoped: boolean }>) {
  const when = declaredOn(session.scheduledAt);
  return (
    <li className="border-border flex flex-col gap-x-4 gap-y-0.5 border-t py-3 sm:flex-row sm:items-baseline sm:justify-between">
      <Link
        to={`/communities/${session.communitySlug}/sessions/${session.sessionId}`}
        className="text-foreground hover:text-primary-ink min-w-0 font-medium wrap-anywhere"
      >
        {session.title}
      </Link>
      <span className="text-muted-foreground text-sm sm:shrink-0">
        {scoped ? when : `${session.communityName} · ${when}`}
      </span>
    </li>
  );
}

const FAILED = "Could not load the sessions attended.";

interface Props {
  attended: ReturnType<typeof useAttendedSessions>;
  /** The screen already offers one "Try again" that asks for this read too. */
  retryShownElsewhere: boolean;
}

/**
 * The held sessions the member was recorded as present at, newest first: in the community the page
 * sits in, or everywhere on the global page. A plain record, never counted against anyone.
 */
export function SessionsAttended({
  attended,
  retryShownElsewhere,
}: Readonly<Props>) {
  const { slug } = useParams();
  if (failedToLoad(attended)) {
    return (
      <section className="flex flex-col gap-3">
        <Heading total={null} />
        {retryShownElsewhere ? (
          <p role="alert" className="text-danger-ink">
            {FAILED}
          </p>
        ) : (
          <LoadFailed inline message={FAILED} query={attended} />
        )}
      </section>
    );
  }
  const pages = attended.data?.pages ?? [];
  const total = pages[0]?.totalElements ?? 0;
  if (total === 0) return null;
  return (
    <section className="flex flex-col gap-3">
      <Heading total={total} />
      <ul className={PAGE_FRAME_LIST}>
        {pages
          .flatMap((page) => page.content)
          .map((session) => (
            <Row
              key={session.sessionId}
              session={session}
              scoped={slug !== undefined}
            />
          ))}
      </ul>
      {attended.hasNextPage && (
        <Button
          variant="outline"
          size="sm"
          className="self-center"
          isPending={attended.isFetchingNextPage}
          onPress={() => void attended.fetchNextPage()}
        >
          Show more
        </Button>
      )}
    </section>
  );
}

import { ArrowLeft, ArrowRight } from "lucide-react";
import type { ReactNode } from "react";

import { SessionMorphLink } from "@/features/events/ui/SessionMorphLink";
import { useStrands } from "@/features/strands/api/use-strands";
import type { ThreadedSession } from "@/features/strands/domain/strands";
import { dayInZone } from "@/lib/day-in-zone";

const DAY = { day: "numeric", month: "long" } as const;

function Neighbour({
  slug,
  session,
  children,
}: Readonly<{
  slug: string;
  session: ThreadedSession | undefined;
  children: (day: string) => ReactNode;
}>) {
  if (session === undefined) return <span />;
  return (
    <SessionMorphLink
      to={`/communities/${slug}/sessions/${session.id}`}
      sessionId={session.id}
      className="text-muted-foreground hover:text-foreground inline-flex min-h-11 items-center gap-2 text-sm font-semibold"
    >
      {children(dayInZone(session.at, session.seriesTimeZone, "en", DAY))}
    </SessionMorphLink>
  );
}

/** The way to the session before this one and to the one after it. */
export function SessionNeighbours({
  slug,
  sessionId,
}: Readonly<{ slug: string; sessionId: number }>) {
  const sessions = useStrands(slug).data?.sessions ?? [];
  const place = sessions.findIndex(({ id }) => id === sessionId);
  if (place === -1 || sessions.length < 2) return null;
  return (
    <nav
      aria-label="Sessions beside this one"
      className="border-border flex items-center justify-between gap-4 border-t pt-4"
    >
      <Neighbour slug={slug} session={sessions[place - 1]}>
        {(day) => (
          <>
            <ArrowLeft aria-hidden size={16} />
            <span>Before: {day}</span>
          </>
        )}
      </Neighbour>
      <Neighbour slug={slug} session={sessions[place + 1]}>
        {(day) => (
          <>
            <span>After: {day}</span>
            <ArrowRight aria-hidden size={16} />
          </>
        )}
      </Neighbour>
    </nav>
  );
}

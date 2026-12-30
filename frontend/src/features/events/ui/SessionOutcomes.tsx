import type { ReactNode } from "react";

import { useFeedbackSectionShows } from "@/features/events/api/use-session-feedback";
import type { Session } from "@/features/events/domain/session";
import { FEEDBACK_ANCHOR_ID } from "@/features/events/domain/session-feedback";
import { sessionPhase } from "@/features/events/domain/session-phase";
import { SessionActionPoints } from "@/features/events/ui/SessionActionPoints";
import { SessionAudience } from "@/features/events/ui/SessionAudience";
import {
  SessionFeedback,
  SessionFeedbackResult,
} from "@/features/events/ui/SessionFeedback";
import { SessionPlace } from "@/features/events/ui/SessionPlace";
import { SessionToVerify } from "@/features/events/ui/SessionToVerify";
import { SessionOrphanResources } from "@/features/knowledge/ui/SessionOrphanResources";
import { cn } from "@/lib/cn";

interface OwedProps {
  slug: string;
  session: Session;
  className?: string;
}

/** What a session asks of its reader now: its way in, what it must verify, and how it was. */
export function SessionOwed({ slug, session, className }: Readonly<OwedProps>) {
  const asks = useFeedbackSectionShows(session);
  return (
    <div className={cn("flex min-w-0 flex-col gap-8 empty:hidden", className)}>
      <SessionPlace session={session} />
      {asks && (
        <section
          id={FEEDBACK_ANCHOR_ID}
          aria-label="Feedback"
          className="scroll-mt-24"
        >
          <SessionFeedback slug={slug} session={session} />
        </section>
      )}
      <SessionToVerify slug={slug} sessionId={session.id} />
    </div>
  );
}

/**
 * What a session left behind. Gated on the phase rather than on the
 * view's mode: opening a held session for editing must not take its action points off the page.
 */
export function SessionRecord({
  slug,
  session,
  canManage,
  actions,
  className,
}: Readonly<OwedProps & { canManage: boolean; actions?: ReactNode }>) {
  if (sessionPhase(session) !== "held") return null;
  return (
    <div className={cn("flex min-w-0 flex-col gap-8", className)}>
      <SessionFeedbackResult session={session} />
      <SessionActionPoints slug={slug} sessionId={session.id} />
      <div id="session-resources" className="scroll-mt-24 empty:-mt-8">
        <SessionOrphanResources
          slug={slug}
          sessionId={session.id}
          knownSegmentIds={session.sections.flatMap((s) =>
            s.slots.map((slot) => slot.id),
          )}
          canManage={canManage}
          action={actions}
        />
      </div>
      <SessionAudience session={session} />
    </div>
  );
}

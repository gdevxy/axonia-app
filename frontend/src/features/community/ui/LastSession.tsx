import { CirclePlay } from "lucide-react";
import { Link } from "react-router-dom";

import { FormattedNote } from "@/components/patterns/FormattedNote";
import { SectionCard } from "@/components/ui/SectionCard";
import { Skeleton } from "@/components/ui/Skeleton";
import {
  recapOf,
  type SessionRecap,
} from "@/features/community/domain/session-recap";
import { TalkFacts, TalkRow } from "@/features/community/ui/home/TalkRow";
import { useActionItems } from "@/features/events/api/use-action-items";
import { useLastHeldSession } from "@/features/events/api/use-sessions";
import type { ActionItemListParams } from "@/features/events/domain/events-gateway";
import type { Session } from "@/features/events/domain/session";
import { ProgrammeStops } from "@/features/events/ui/ProgrammeStops";
import { useMe } from "@/features/identity/api/use-me";
import { useUsers } from "@/features/identity/api/use-users";
import { useSessionResources } from "@/features/knowledge/api/use-session-resources";
import { cn } from "@/lib/cn";
import { relativeTime } from "@/lib/period";
import { plural } from "@/lib/plural";
import { useNow } from "@/lib/use-wake-at";

/** The session's own action points: raised here, still open. */
function actionPointParams(sessionId: number): ActionItemListParams {
  return { outcome: "OPEN", originSessionId: sessionId, page: 0, size: 50 };
}

function useRecap(slug: string, session: Session): SessionRecap {
  const actionPoints = useActionItems(slug, actionPointParams(session.id));
  const resources = useSessionResources(slug, session.id);
  const me = useMe();
  return recapOf({
    session,
    actionPoints: actionPoints.data?.content ?? [],
    resourceCount: resources.data?.length ?? 0,
    meId: me.data?.id ?? null,
  });
}

/** What the session was, each fact left out when nothing is known of it. */
function factsOf(recap: SessionRecap, now: Date): string {
  return [
    relativeTime(recap.heldAt, now),
    recap.talks.length > 0 ? plural(recap.talks.length, "talk") : null,
    recap.totalMinutes > 0 ? `${recap.totalMinutes} min` : null,
    recap.attendeeCount > 0 ? `${recap.attendeeCount} in the room` : null,
  ]
    .filter((part) => part !== null)
    .join(", ");
}

/** What the session left to do and to read; the reader's own promise comes before the count. */
function LeftBehind({
  recap,
  href,
}: Readonly<{ recap: SessionRecap; href: string }>) {
  const mine = recap.mine !== null;
  const actionPoints = mine
    ? "1 action point assigned to me"
    : `${plural(recap.openActionPoints, "action point")} open`;
  const linkClass =
    "text-sm font-semibold underline-offset-4 hover:underline min-h-11 inline-flex items-center gap-1.5";
  return (
    <div className="mt-2 flex flex-wrap gap-x-5">
      {recap.recordingUrl !== null && (
        <a
          href={recap.recordingUrl}
          target="_blank"
          rel="noreferrer"
          className={cn(linkClass, "text-primary-ink")}
        >
          <CirclePlay aria-hidden size={16} />
          Watch the recording
        </a>
      )}
      {recap.resourceCount > 0 && (
        <Link
          to={`${href}#session-resources`}
          className={cn(linkClass, "text-foreground")}
        >
          {plural(recap.resourceCount, "resource")}
        </Link>
      )}
      {(mine || recap.openActionPoints > 0) && (
        <Link
          to={`${href}#session-outcomes`}
          className={cn(
            linkClass,
            mine ? "text-warning-ink" : "text-foreground",
          )}
        >
          {actionPoints}
        </Link>
      )}
    </div>
  );
}

/** The talks to name, under the sections that held them. */
function heldSections(session: Session, talks: SessionRecap["strip"]) {
  return session.sections
    .map((section) => ({
      section,
      talks: talks.filter(({ key }) =>
        section.slots.some(({ id }) => id === key),
      ),
    }))
    .filter((held) => held.talks.length > 0);
}

function Recap({
  slug,
  session,
}: Readonly<{ slug: string; session: Session }>) {
  const recap = useRecap(slug, session);
  const people = useUsers(recap.presenterUserIds).data ?? {};
  const now = useNow();
  const href = `/communities/${slug}/sessions/${recap.sessionId}`;
  return (
    <SectionCard title="Last session">
      <p className="text-foreground text-lg leading-snug font-semibold tracking-[-0.012em] break-words">
        <Link to={href} className="underline-offset-4 hover:underline">
          {recap.title}
        </Link>
      </p>
      <p className="text-muted-foreground mt-1 text-sm">
        {factsOf(recap, now)}
      </p>
      {recap.notes !== null && (
        <FormattedNote
          className="text-foreground mt-4 max-w-[64ch] text-base leading-relaxed"
          text={recap.notes}
        />
      )}
      {recap.strip.length > 0 && (
        <ProgrammeStops
          label="What was shown"
          className="mt-4"
          stops={heldSections(session, recap.strip).map(
            ({ section, talks }) => ({
              key: section.id,
              section,
              children: (
                <ul className="flex flex-col gap-4">
                  {talks.map((talk) => (
                    <TalkRow key={talk.key} title={talk.title}>
                      <TalkFacts
                        presenterIds={talk.presenterUserIds}
                        people={people}
                        minutes={talk.durationMinutes}
                      />
                    </TalkRow>
                  ))}
                </ul>
              ),
            }),
          )}
        />
      )}
      {recap.moreTalks > 0 && (
        <p className="text-muted-foreground mt-1 text-sm">
          {recap.moreTalks} more
        </p>
      )}
      <LeftBehind recap={recap} href={href} />
    </SectionCard>
  );
}

/** What the guild's last held session left behind; nothing at all before the first one. */
export function LastSession({ slug }: Readonly<{ slug: string }>) {
  const lastHeld = useLastHeldSession(slug);
  if (lastHeld.isPending) return <Skeleton className="h-52" />;
  if (lastHeld.isError || lastHeld.data === null) return null;
  return <Recap slug={slug} session={lastHeld.data} />;
}

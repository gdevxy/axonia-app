import { useState } from "react";
import { Link } from "react-router-dom";

import { LoadFailed } from "@/components/patterns/LoadFailed";
import {
  MorphPart,
  sessionMorphId,
} from "@/components/patterns/morph/MorphPart";
import { ScrollFade } from "@/components/patterns/ScrollFade";
import { buttonClass } from "@/components/ui/Button";
import { Skeleton } from "@/components/ui/Skeleton";
import { AddTalk } from "@/features/community/ui/home/AddTalk";
import { AgendaList } from "@/features/community/ui/home/AgendaList";
import { PaneHeading } from "@/features/community/ui/home/PaneHeading";
import { useSession } from "@/features/events/api/use-session";
import { useTopics } from "@/features/events/api/use-topics";
import {
  nextSessionMark,
  type Session,
} from "@/features/events/domain/session";
import { sessionPhase } from "@/features/events/domain/session-phase";
import { talksOf } from "@/features/events/domain/talk-strands";
import { JoinControl } from "@/features/events/ui/JoinControl";
import { distanceAndDay, hoursLabel } from "@/features/events/ui/session-when";
import { SessionClosePanel } from "@/features/events/ui/SessionClosePanel";
import { SessionMorphLink } from "@/features/events/ui/SessionMorphLink";
import { SlotDialog } from "@/features/events/ui/SlotDialog";
import { useThreadLight } from "@/features/events/ui/use-thread-light";
import { useEventActions } from "@/features/events/ui/useEventActions";
import { failedToLoad } from "@/lib/failed-to-load";
import { useNow, useWakeAt } from "@/lib/use-wake-at";

/** From this many letters a title takes more than three lines at full size. */
const LONG_TITLE = 60;

const ASKED_FOR = { status: "PROPOSED", page: 0, size: 3 } as const;

/** What the guild asked to hear, beside the places still free. */
function AskedFor({ slug }: Readonly<{ slug: string }>) {
  const topics = useTopics(slug, ASKED_FOR).data?.content ?? [];
  if (topics.length === 0) return null;
  return (
    <p className="text-muted-foreground mt-5 max-w-[46ch] text-sm">
      <Link
        to={`/communities/${slug}/backlog`}
        className="text-foreground font-semibold underline-offset-4 hover:underline"
      >
        Asked for
      </Link>
      : {topics.map(({ title }) => title).join(", ")}
    </p>
  );
}

function whenOf(session: Session, now: Date): string {
  return [
    distanceAndDay(session, now),
    hoursLabel(session, now),
    session.place.location,
  ]
    .filter((part) => part !== null)
    .join(", ");
}

/** Names the talk of a place that was just taken. */
function NameTaken({
  slug,
  session,
  slotId,
  onClose,
}: Readonly<{
  slug: string;
  session: Session;
  slotId: number;
  onClose: () => void;
}>) {
  const talk = talksOf(session).find(({ slot }) => slot.id === slotId);
  if (talk === undefined) return null;
  return (
    <SlotDialog
      mode="edit"
      slug={slug}
      session={session}
      section={talk.section}
      slot={talk.slot}
      isOpen
      onOpenChange={(open) => {
        if (!open) onClose();
      }}
    />
  );
}

function PaneActions({
  slug,
  session,
  upcoming,
  canQueueTopics,
}: Readonly<{
  slug: string;
  session: Session;
  upcoming: boolean;
  canQueueTopics: boolean;
}>) {
  return (
    <div className="mt-6 flex shrink-0 flex-wrap items-center gap-2">
      <SessionMorphLink
        to={`/communities/${slug}/sessions/${session.id}`}
        sessionId={session.id}
        className={buttonClass("primary")}
      >
        Open the session
      </SessionMorphLink>
      {upcoming && (
        <>
          <AddTalk
            slug={slug}
            session={session}
            canQueueTopics={canQueueTopics}
          />
          <JoinControl
            joinUrl={session.place.joinUrl}
            scheduledAt={session.scheduledAt}
            hasTime={session.hasTime}
            stillToHappen
            durationMinutes={session.durationMinutes}
            phaseStatedElsewhere
          />
        </>
      )}
      {session.recordingUrl !== null && (
        <a
          href={session.recordingUrl}
          target="_blank"
          rel="noreferrer"
          className={buttonClass("secondary")}
        >
          Watch the recording
        </a>
      )}
    </div>
  );
}

function PaneBody({
  slug,
  session,
}: Readonly<{ slug: string; session: Session }>) {
  const now = useNow();
  useWakeAt(nextSessionMark(session, now));
  const phase = sessionPhase(session, now);
  const upcoming = phase === "upcoming";
  const { canManage, canManageSchedule, canQueueTopics } =
    useEventActions(slug);
  useThreadLight(slug, session, "travel");
  const [taken, setTaken] = useState<number | null>(null);
  const untitled = (slotId: number) =>
    talksOf(session).some(
      ({ slot }) => slot.id === slotId && slot.title === null,
    );
  return (
    <>
      <PaneHeading
        when={whenOf(session, now)}
        long={session.displayTitle.length > LONG_TITLE}
      >
        <MorphPart part="title" id={sessionMorphId(session.id)}>
          <span className="inline-block max-w-full">
            {session.displayTitle}
          </span>
        </MorphPart>
      </PaneHeading>
      {phase === "awaiting" && (
        <div className="mt-5">
          <SessionClosePanel
            slug={slug}
            session={session}
            canManage={canManage}
          />
        </div>
      )}
      <ScrollFade label="Programme">
        <AgendaList
          slug={slug}
          session={session}
          open={upcoming}
          canFill={canManageSchedule}
          onTaken={(slotId) => {
            if (untitled(slotId)) setTaken(slotId);
          }}
        />
        {upcoming && talksOf(session).length === 0 && (
          <p className="text-muted-foreground pt-3 text-base">
            No talk is planned yet.
          </p>
        )}
        {upcoming && <AskedFor slug={slug} />}
      </ScrollFade>
      <PaneActions
        slug={slug}
        session={session}
        upcoming={upcoming}
        canQueueTopics={canQueueTopics}
      />
      {taken !== null && (
        <NameTaken
          slug={slug}
          session={session}
          slotId={taken}
          onClose={() => setTaken(null)}
        />
      )}
    </>
  );
}

/** One session of the guild as its home shows it: when, what, by whom, and what can still be taken. */
export function SessionPane({
  slug,
  sessionId,
  title,
}: Readonly<{ slug: string; sessionId: number; title: string | null }>) {
  const query = useSession(sessionId);
  if (query.data !== undefined)
    return <PaneBody slug={slug} session={query.data} />;
  if (failedToLoad(query)) {
    return (
      <>
        <PaneHeading when="Session">{title ?? "Session"}</PaneHeading>
        <div className="mt-5">
          <LoadFailed
            inline
            message="Could not load this session."
            query={query}
          />
        </div>
      </>
    );
  }
  return (
    <div role="status" aria-label="Loading the session">
      <PaneHeading when={<Skeleton className="h-5 w-52" />}>
        {title ?? <Skeleton className="h-10 w-4/5" />}
      </PaneHeading>
      <Skeleton className="mt-6 h-14" />
      <Skeleton className="mt-3 h-14" />
    </div>
  );
}

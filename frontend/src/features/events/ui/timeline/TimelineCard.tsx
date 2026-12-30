import {
  MorphPart,
  sessionMorphId,
} from "@/components/patterns/morph/MorphPart";
import {
  countdownPhase,
  countdownSpeech,
} from "@/features/events/domain/next-countdown";
import type { ScheduleEntry } from "@/features/events/domain/schedule";
import {
  openSpotLabel,
  presenterIdsOf,
  timeLabel,
} from "@/features/events/domain/schedule";
import { PresenterAvatars } from "@/features/events/ui/PresenterAvatars";
import { ProjectedNotice } from "@/features/events/ui/ProjectedNotice";
import { SessionMorphLink } from "@/features/events/ui/SessionMorphLink";
import { displayNameOf } from "@/features/events/ui/SlotPresenter";
import { SpotsPill } from "@/features/events/ui/SpotsPill";
import { NextCountdown } from "@/features/events/ui/timeline/NextCountdown";
import { SessionSubjects } from "@/features/events/ui/timeline/SessionSubjects";
import type { SneakPeek } from "@/features/events/ui/timeline/timeline";
import {
  accessibleName,
  sneakPeek,
} from "@/features/events/ui/timeline/timeline";
import { useTitleMorphId } from "@/features/events/ui/title-morph";
import type { User } from "@/features/identity/domain/user";
import { cn } from "@/lib/cn";
import { useLocalClock } from "@/lib/use-local-clock";

const MINUTE = 60_000;

interface Props {
  entry: ScheduleEntry;
  label: string;
  href: string;
  nextUp: boolean;
  users: Record<string, User>;
}

function countdownPhrase(
  entry: ScheduleEntry,
  nextUp: boolean,
  now: Date,
): string | undefined {
  if (!nextUp) return undefined;
  const phase = countdownPhase(entry, now);
  if (phase?.kind === "counting" || phase?.kind === "last-hour") {
    return countdownSpeech(phase.msLeft);
  }
  return undefined;
}

function moreTalksLabel(count: number): string {
  if (count === 0) {
    return "";
  }
  if (count === 1) {
    return ", 1 more talk";
  }
  return `, ${count} more talks`;
}

function peekLine(peek: SneakPeek, users: Record<string, User>): string {
  const presenter =
    peek.presenterId !== null
      ? `, ${displayNameOf(peek.presenterId, users)}`
      : "";
  const more = moreTalksLabel(peek.more);
  return `${peek.title}${presenter}${more}`;
}

function metaLine(entry: ScheduleEntry): string {
  const duration =
    entry.durationMinutes !== null ? `${entry.durationMinutes} min` : null;
  return [timeLabel(entry), duration].filter((p) => p !== null).join(", ");
}

function StatusChip({
  entry,
  spots,
}: Readonly<{ entry: ScheduleEntry; spots: string | null }>) {
  if (entry.status === "HELD") {
    return (
      <span className="bg-surface-sunken text-muted-foreground rounded-full px-2.5 py-0.5 text-sm">
        Held
      </span>
    );
  }
  if (spots !== null) {
    return <SpotsPill label={spots} />;
  }
  return null;
}

function CardTitleRow({
  label,
  meta,
  nextUp,
  muted,
  morphId,
}: Readonly<{
  label: string;
  meta: string;
  nextUp: boolean;
  muted: boolean;
  morphId: string | undefined;
}>) {
  return (
    <div className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-0.5">
      <MorphPart part="title" id={morphId}>
        <span
          className={cn(
            "font-display inline-block max-w-full font-semibold tracking-[-0.02em] break-words",
            nextUp ? "text-3xl leading-tight" : "text-xl leading-snug",
            muted ? "text-muted-foreground" : "text-foreground",
          )}
        >
          {label}
        </span>
      </MorphPart>
      {meta !== "" && (
        <span className="text-muted-foreground shrink-0 text-sm tabular-nums">
          {meta}
        </span>
      )}
    </div>
  );
}

function CardFooter({
  entry,
  users,
  morphId,
}: Readonly<{
  entry: ScheduleEntry;
  users: Record<string, User>;
  morphId: string | undefined;
}>) {
  const spots = openSpotLabel(entry);
  const presenterIds = presenterIdsOf(entry);
  const hasChip = spots !== null || entry.status === "HELD";
  if (presenterIds.length === 0 && !hasChip) return null;
  return (
    <div className="mt-2 flex items-center gap-2">
      <PresenterAvatars userIds={presenterIds} users={users} />
      <MorphPart part="pill" id={hasChip ? morphId : undefined}>
        <span className="ml-auto inline-flex">
          <StatusChip entry={entry} spots={spots} />
        </span>
      </MorphPart>
    </div>
  );
}

export function TimelineCard({
  entry,
  label,
  href,
  nextUp,
  users,
}: Readonly<Props>) {
  // The next card's spoken countdown has minute resolution; every other card waits for phase changes.
  const now = useLocalClock(MINUTE, nextUp);
  const peek = nextUp ? sneakPeek(entry) : null;
  const muted = entry.virtual || entry.status === "HELD";
  const { sessionId } = entry;
  const morphId = sessionId === null ? undefined : sessionMorphId(sessionId);
  const titleMorphId = useTitleMorphId(sessionId, label, morphId);

  return (
    <MorphPart part="surface" id={morphId}>
      <SessionMorphLink
        sessionId={sessionId}
        to={href}
        aria-label={accessibleName(
          entry,
          label,
          countdownPhrase(entry, nextUp, now),
        )}
        className={cn(
          "group-hover:bg-surface-sunken block rounded-lg px-4 py-3 transition-colors duration-200",
          nextUp && "pb-5",
        )}
      >
        <CardTitleRow
          label={label}
          meta={metaLine(entry)}
          nextUp={nextUp}
          muted={muted}
          morphId={titleMorphId}
        />
        {nextUp && <NextCountdown entry={entry} />}
        {peek !== null && (
          <p className="text-foreground mt-2 text-base">
            {peekLine(peek, users)}
          </p>
        )}
        <SessionSubjects sessionId={sessionId} />
        {entry.virtual && <ProjectedNotice className="mt-1" />}
        <CardFooter entry={entry} users={users} morphId={morphId} />
      </SessionMorphLink>
    </MorphPart>
  );
}

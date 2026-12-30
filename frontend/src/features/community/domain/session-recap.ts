import type { ActionItem } from "@/features/events/domain/action-item";
import type { Session } from "@/features/events/domain/session";
import { talksOf } from "@/features/events/domain/talk-strands";

/** How many talks the recap names before it counts the rest instead. */
export const STRIP_SIZE = 3;

interface RecapTalk {
  key: number;
  title: string;
  presenterUserIds: string[];
  durationMinutes: number;
}

export interface SessionRecap {
  sessionId: number;
  title: string;
  heldAt: string;
  attendeeCount: number;
  /** Every talk the session held, in running order. */
  talks: RecapTalk[];
  /** The talks the strip draws: at most `STRIP_SIZE`, minus the one the headline already names. */
  strip: RecapTalk[];
  /** Talks past the strip, so the last tile can count them rather than drop them. */
  moreTalks: number;
  presenterUserIds: string[];
  totalMinutes: number;
  recordingUrl: string | null;
  notes: string | null;
  resourceCount: number;
  openActionPoints: number;
  /** An open action point assigned to the reader, which the recap states ahead of the count. */
  mine: ActionItem | null;
}

export interface RecapInput {
  session: Session;
  /** The session's own action points, read by `originSessionId`. Filtered to open server-side;
   *  filtered again here so a caller that widens the read cannot quietly inflate the tally. */
  actionPoints: readonly ActionItem[];
  resourceCount: number;
  meId: string | null;
}

function recapTalksOf(session: Session): RecapTalk[] {
  return talksOf(session).map(({ slot }) => ({
    key: slot.id,
    title: slot.title ?? "Untitled talk",
    presenterUserIds: slot.presenterUserIds,
    durationMinutes: slot.durationMinutes,
  }));
}

/**
 * The talks the strip has left to say, given a headline that already named one of them.
 *
 * A session with no title of its own is named after its first titled talk (`displayTitle`), so on a
 * surface that also lists the talks the headline is one of the tiles. Printing it twice reads as a duplicate rather than as an
 * agenda. A session titled in its own right names no talk, and keeps all of them.
 */
function unsaidOf(talks: readonly RecapTalk[], headline: string): RecapTalk[] {
  const named = talks.findIndex((talk) => talk.title === headline);
  return talks.filter((_, index) => index !== named);
}

function presentersOf(talks: readonly RecapTalk[]): string[] {
  return [...new Set(talks.flatMap((talk) => talk.presenterUserIds))];
}

function minutesOf(session: Session, talks: readonly RecapTalk[]): number {
  if (session.durationMinutes !== null) {
    return session.durationMinutes;
  }
  return talks.reduce((sum, talk) => sum + talk.durationMinutes, 0);
}

function isStillOpen(item: ActionItem): boolean {
  return item.outcome === "OPEN";
}

function mineAmong(
  actionPoints: readonly ActionItem[],
  meId: string | null,
): ActionItem | null {
  if (meId === null) {
    return null;
  }
  return (
    actionPoints.find(
      (item) => isStillOpen(item) && item.assigneeUserId === meId,
    ) ?? null
  );
}

/**
 * What the community's last held session amounts to on the overview: its talks, who gave them,
 * what it left behind.
 *
 * Takes the session already narrowed to a held one: deciding that is the read's job, not this
 * one's. Whether there is a session at all is the container's question, so this one always
 * describes a real session rather than carrying an absence its every field would then have to
 * apologise for.
 */
export function recapOf({
  session,
  actionPoints,
  resourceCount,
  meId,
}: RecapInput): SessionRecap {
  const talks = recapTalksOf(session);
  const title = session.displayTitle;
  const unsaid = unsaidOf(talks, title);
  const strip = unsaid.slice(0, STRIP_SIZE);
  return {
    sessionId: session.id,
    title,
    heldAt: session.scheduledAt,
    attendeeCount: session.audience.attendedCount ?? session.attendeeCount,
    talks,
    strip,
    moreTalks: unsaid.length - strip.length,
    presenterUserIds: presentersOf(talks),
    totalMinutes: minutesOf(session, talks),
    recordingUrl: session.recordingUrl,
    notes: session.notes,
    resourceCount,
    openActionPoints: actionPoints.filter(isStillOpen).length,
    mine: mineAmong(actionPoints, meId),
  };
}

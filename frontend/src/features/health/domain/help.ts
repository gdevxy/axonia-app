import { dayMonth } from "@/features/health/domain/window";
import { plural } from "@/lib/plural";

interface HelpAction {
  readonly label: string;
  readonly to: string;
}

/** What a question can be helped with, and where it is done; no action for a reader who may not. */
export interface Help {
  readonly text: string;
  readonly action: HelpAction | null;
}

/** What the reader may do in the community, each by the rule of the page it leads to. */
export interface HelpRights {
  /** Take a place, ask for a talk, add a resource: any member. */
  readonly takePart: boolean;
  readonly schedule: boolean;
  readonly close: boolean;
}

export interface DatedSession {
  readonly id: number;
  readonly at: string;
}

export interface UpcomingSession extends DatedSession {
  readonly freePlaces: number;
}

/** What a community has open right now that one of the questions can be helped with. */
export interface OpenWork {
  readonly upcoming: UpcomingSession | null;
  readonly unclosed: readonly DatedSession[];
  readonly withoutResources: readonly DatedSession[];
}

const sessionPath = (base: string, { id }: DatedSession) =>
  `${base}/sessions/${id}`;
const allowed = (may: boolean, label: string, to: string) =>
  may ? { label, to } : null;
const day = ({ at }: DatedSession) => dayMonth(Date.parse(at));

export function stageHelp(
  base: string,
  { upcoming }: OpenWork,
  { takePart }: HelpRights,
): Help | null {
  if (upcoming !== null && upcoming.freePlaces > 0) {
    return {
      text: `The session on ${day(upcoming)} has ${plural(upcoming.freePlaces, "free place")}.`,
      action: allowed(
        takePart,
        "Fill a free place",
        sessionPath(base, upcoming),
      ),
    };
  }
  if (!takePart) return null;
  return {
    text: "A talk asked for in Ideas is an invitation to a new speaker.",
    action: { label: "Ask for a talk", to: `${base}/backlog` },
  };
}

export function rhythmHelp(
  base: string,
  { unclosed }: OpenWork,
  nextSessionAt: string | null,
  { close, schedule }: HelpRights,
): Help | null {
  const [latest] = unclosed;
  if (latest !== undefined) {
    return {
      text:
        unclosed.length === 1
          ? "1 past session is not closed yet."
          : `${unclosed.length} past sessions are not closed yet.`,
      action: allowed(close, `Close ${day(latest)}`, sessionPath(base, latest)),
    };
  }
  if (nextSessionAt !== null) return null;
  return {
    text: "Nothing is ahead. One date keeps the rhythm.",
    action: allowed(schedule, "Schedule a session", `${base}/schedule`),
  };
}

export function payoffHelp(
  base: string,
  { withoutResources }: OpenWork,
  { takePart }: HelpRights,
): Help | null {
  const [latest] = withoutResources;
  if (latest === undefined) return null;
  return {
    text:
      withoutResources.length === 1
        ? "1 recent session has talks and nothing in the Library."
        : `${withoutResources.length} recent sessions have talks and nothing in the Library.`,
    action: allowed(
      takePart,
      `Add to ${day(latest)}`,
      sessionPath(base, latest),
    ),
  };
}

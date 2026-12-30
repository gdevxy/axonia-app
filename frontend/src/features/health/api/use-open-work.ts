import { useMemories } from "@/features/events/api/use-memories";
import { useUpcomingSessions } from "@/features/events/api/use-sessions";
import { isAwaitingAnswer, type Memory } from "@/features/events/domain/memory";
import { slotsOf } from "@/features/events/domain/schedule";
import type { Session } from "@/features/events/domain/session";
import { isOpen } from "@/features/events/domain/slot";
import type {
  DatedSession,
  OpenWork,
  UpcomingSession,
} from "@/features/health/domain/help";

const NEXT_ONLY = { page: 0, size: 1 };

function upcomingOf(session: Session | undefined): UpcomingSession | null {
  if (session === undefined) return null;
  const places = session.sections.flatMap((section) => section.slots);
  return {
    id: session.id,
    at: session.scheduledAt,
    freePlaces: places.filter(isOpen).length,
  };
}

function datedOf({ entry }: Memory): DatedSession[] {
  const { sessionId, scheduledAt } = entry;
  return sessionId === null || scheduledAt === null
    ? []
    : [{ id: sessionId, at: scheduledAt }];
}

const lacksResources = ({ entry, traces }: Memory) =>
  entry.status === "HELD" &&
  traces.artifacts === 0 &&
  slotsOf(entry).some((place) => !isOpen(place));

/** What is open in the latest sessions and the next one; undefined until both have answered. */
export function useOpenWork(slug: string): OpenWork | undefined {
  const upcoming = useUpcomingSessions(slug, NEXT_ONLY);
  const memories = useMemories(slug);
  if (upcoming.data === undefined || memories.data === undefined) {
    return undefined;
  }
  const latest = memories.data.pages.at(0)?.items ?? [];
  return {
    upcoming: upcomingOf(upcoming.data.content.at(0)),
    unclosed: latest
      .filter(({ entry }) => isAwaitingAnswer(entry))
      .flatMap(datedOf),
    withoutResources: latest.filter(lacksResources).flatMap(datedOf),
  };
}

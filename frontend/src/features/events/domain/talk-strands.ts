import type { Section } from "@/features/events/domain/section";
import type { Session } from "@/features/events/domain/session";
import type { Slot } from "@/features/events/domain/slot";

export interface Talk {
  readonly slot: Slot;
  readonly section: Section;
}

/** Every talk and free place of a session, in running order. */
export function talksOf(session: Pick<Session, "sections">): Talk[] {
  return session.sections.flatMap((section) =>
    section.slots.map((slot) => ({ slot, section })),
  );
}

/**
 * The strand of each talk, by slot id. A talk's own tags decide; one that came from an idea carries
 * none, so it takes the only strand of the session nobody else claimed, and stays out when several
 * are left.
 */
export function strandBySlot(
  talks: readonly Talk[],
  strandsOfSession: readonly number[],
  strandOfTags: (tags: readonly string[]) => number | null,
): ReadonlyMap<number, number> {
  const found = new Map<number, number>();
  for (const { slot } of talks) {
    const strand = strandOfTags(slot.tags);
    if (strand !== null) found.set(slot.id, strand);
  }
  const claimed = new Set(found.values());
  const left = strandsOfSession.filter((strand) => !claimed.has(strand));
  const [only] = left;
  if (left.length !== 1 || only === undefined) return found;
  for (const { slot } of talks) {
    if (slot.title !== null && !found.has(slot.id)) found.set(slot.id, only);
  }
  return found;
}

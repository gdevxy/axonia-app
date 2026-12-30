import { FreePlace } from "@/features/community/ui/home/FreePlace";
import { TalkFacts, TalkRow } from "@/features/community/ui/home/TalkRow";
import { runSheet, type RunSheetRow } from "@/features/events/domain/run-sheet";
import type { Session } from "@/features/events/domain/session";
import { isOpen, type Slot } from "@/features/events/domain/slot";
import {
  type ProgrammeStop,
  ProgrammeStops,
} from "@/features/events/ui/ProgrammeStops";
import { useUsers } from "@/features/identity/api/use-users";

/** The programme in order. A session that is over keeps only the sections that held a talk. */
function rowsToShow(session: Session, open: boolean): RunSheetRow[] {
  const { rows } = runSheet(session);
  return open
    ? rows
    : rows.filter(({ section }) => section.slots.some((s) => !isOpen(s)));
}

/** The sections of a session in order, with their talks and the places still free while it is
 *  ahead. */
export function AgendaList({
  slug,
  session,
  open,
  canFill,
  onTaken,
}: Readonly<{
  slug: string;
  session: Session;
  open: boolean;
  canFill: boolean;
  onTaken: (slotId: number) => void;
}>) {
  const rows = rowsToShow(session, open);
  const shown = rows.flatMap(({ section }) =>
    section.slots.filter((slot) => open || !isOpen(slot)),
  );
  const people =
    useUsers(shown.flatMap((slot) => slot.presenterUserIds)).data ?? {};
  if (rows.length === 0) return null;
  const named = shown.length > 1 ? null : session.displayTitle;

  function talkOf(slot: Slot, section: RunSheetRow["section"]) {
    return isOpen(slot) ? (
      <FreePlace
        key={slot.id}
        slug={slug}
        session={session}
        talk={{ slot, section }}
        canFill={canFill}
        onTaken={onTaken}
      />
    ) : (
      <TalkRow
        key={slot.id}
        title={slot.title === named ? null : (slot.title ?? "Untitled talk")}
      >
        <TalkFacts
          presenterIds={slot.presenterUserIds}
          people={people}
          minutes={slot.durationMinutes}
        />
      </TalkRow>
    );
  }

  const stops = rows.map(
    ({ section, startLabel, runMinutes }): ProgrammeStop => ({
      key: section.id,
      section,
      at: session.hasTime ? startLabel : null,
      minutes: section.slots.length === 0 ? runMinutes : null,
      children: section.slots.length > 0 && (
        <ul className="flex flex-col gap-4">
          {section.slots
            .filter((slot) => shown.includes(slot))
            .map((slot) => talkOf(slot, section))}
        </ul>
      ),
    }),
  );
  return <ProgrammeStops label="Talks" stops={stops} className="mt-6" />;
}

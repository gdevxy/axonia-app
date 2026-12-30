import { Ellipsis, Pencil, Trash2 } from "lucide-react";
import { useId } from "react";
import type { Key } from "react-aria-components";

import { MenuButton, MenuItem } from "@/components/ui/Menu";
import { useMeetingPlan } from "@/features/mentoring/api/use-mentoring";
import type {
  Journal,
  PlannedMeeting,
} from "@/features/mentoring/domain/mentoring";
import { removalHandlers } from "@/features/mentoring/ui/logbook/meeting-removal";
import { PlannedTopics } from "@/features/mentoring/ui/logbook/TopicChips";
import { longDay } from "@/features/mentoring/ui/meeting-day";
import { personName } from "@/features/mentoring/ui/PartnerFace";

interface Props {
  journal: Journal;
  meeting: PlannedMeeting;
  onAddNote: (meetingOn: string) => void;
  onRemoved: () => void;
}

/** A planned day that passed with no note: its notes are owed until written or the day is removed. */
export function OwedMeetingCard({
  journal,
  meeting,
  onAddNote,
  onRemoved,
}: Readonly<Props>) {
  const { remove } = useMeetingPlan(journal.pairing.id);
  const day = longDay(meeting.on);
  const titleId = useId();

  function act(key: Key) {
    if (key === "note") onAddNote(meeting.on);
    else remove.mutate(meeting.id, removalHandlers(onRemoved));
  }

  return (
    <article
      aria-labelledby={titleId}
      data-owed-on={meeting.on}
      className="relative flex flex-col gap-2 pt-2 pr-12 pb-4"
    >
      <h3
        id={titleId}
        className="font-display text-foreground flex flex-wrap items-center gap-2 text-xl font-semibold tracking-[-0.02em]"
      >
        {day}
        <span className="text-warning-ink rounded-full bg-[color-mix(in_srgb,var(--warning)_25%,var(--surface))] px-2 py-0.5 font-sans text-xs font-semibold">
          Passed
        </span>
      </h3>
      <PlannedTopics journal={journal} topicIds={meeting.topicIds} />
      <p className="text-muted-foreground text-sm">
        Planned by {personName(meeting.plannedByName, meeting.plannedById)}
      </p>
      <MenuButton
        label={`More for ${day}`}
        trigger={<Ellipsis aria-hidden className="size-4" />}
        onAction={act}
        className="text-muted-foreground hover:bg-surface-sunken hover:text-foreground data-[pressed]:bg-surface-sunken absolute top-2 right-2 grid size-10 place-items-center rounded-lg"
      >
        <MenuItem id="note">
          <Pencil aria-hidden className="size-4" />
          Add a note
        </MenuItem>
        <MenuItem id="remove" tone="danger">
          <Trash2 aria-hidden className="size-4" />
          Remove
        </MenuItem>
      </MenuButton>
    </article>
  );
}

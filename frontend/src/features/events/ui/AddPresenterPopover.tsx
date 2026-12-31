import { PeoplePickerPopover } from "@/features/events/ui/PeoplePickerPopover";
import { usePresenterPicks } from "@/features/events/ui/use-presenter-picks";

export interface AddPresenterPopoverProps {
  slug: string;
  sessionId: number;
  sectionId: number;
  slotId: number;
  /** Excluded from the roster: already presenting this slot. */
  presenterUserIds: string[];
  /** Hides the self sign-up row: the viewer already presents this slot. */
  alreadyPresenting: boolean;
  /** Organizer, or a current co-presenter inviting a collaborator to their own talk. */
  canPickOthers: boolean;
  onClose: () => void;
}

/** The slot's people picker: signing up presents the slot, a pick names a co-presenter. */
export function AddPresenterPopover({
  slug,
  sessionId,
  sectionId,
  slotId,
  presenterUserIds,
  alreadyPresenting,
  canPickOthers,
  onClose,
}: Readonly<AddPresenterPopoverProps>) {
  const picks = usePresenterPicks(slug, sessionId, sectionId, slotId);
  return (
    <PeoplePickerPopover
      slug={slug}
      label="Add presenter"
      excludeUserIds={presenterUserIds}
      offersSelf={!alreadyPresenting}
      canPickOthers={canPickOthers}
      {...picks}
      onClose={onClose}
    />
  );
}

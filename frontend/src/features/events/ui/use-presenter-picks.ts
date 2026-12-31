import { useAddPresenter } from "@/features/events/api/use-slot-presenters";
import { usePresentSlot } from "@/features/events/api/use-slot-sign-up";
import { eventsErrorMessage } from "@/features/events/events-errors";
import type { PeoplePickerPanelProps } from "@/features/events/ui/PeoplePickerPopover";

/** What a pick in a slot's people picker does: signing up presents the slot, a name adds that presenter. */
export function usePresenterPicks(
  slug: string,
  sessionId: number,
  sectionId: number,
  slotId: number,
): Pick<
  PeoplePickerPanelProps,
  "selfPending" | "otherPending" | "error" | "onPickSelf" | "onPickOther"
> {
  const present = usePresentSlot(slug, sessionId, sectionId, slotId);
  const addPresenter = useAddPresenter(slug, sessionId);
  return {
    selfPending: present.isPending,
    otherPending: addPresenter.isPending,
    error:
      (present.isError ? eventsErrorMessage(present.error) : null) ??
      (addPresenter.isError ? eventsErrorMessage(addPresenter.error) : null),
    onPickSelf: () =>
      new Promise<void>((resolve, reject) => {
        present.mutate(undefined, {
          onSuccess: () => resolve(),
          onError: reject,
        });
      }),
    onPickOther: async (presenter) => {
      const { assigned } = await addPresenter.mutateAsync({
        sectionId,
        slotId,
        presenter,
      });
      return assigned;
    },
  };
}

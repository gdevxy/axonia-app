import { TagChips } from "@/components/ui/TagChips";
import type { Slot } from "@/features/events/domain/slot";

/** What a talk is about: its notes in full, then its tags and whether it came from the ideas. */
export function SlotMeta({ slot }: Readonly<{ slot: Slot }>) {
  const fromIdea = slot.topicId !== null;
  if (!slot.notes && !fromIdea && slot.tags.length === 0) {
    return null;
  }
  return (
    <div className="flex flex-col gap-3">
      {slot.notes && (
        <p className="text-foreground max-w-[64ch] text-base leading-relaxed break-words whitespace-pre-line">
          {slot.notes}
        </p>
      )}
      {(fromIdea || slot.tags.length > 0) && (
        <div className="-mb-1 text-sm">
          {fromIdea && (
            <span className="text-muted-foreground mr-3">From an idea</span>
          )}
          <TagChips tags={slot.tags} />
        </div>
      )}
    </div>
  );
}

import type { ContributionKey } from "@/features/recognition/domain/recognition";
import { LoveAction } from "@/features/recognition/ui/LoveAction";
import { ReactionBar } from "@/features/recognition/ui/ReactionBar";

/**
 * Love in the row's right corner, the chips flowing in front of it.
 *
 * They are two gestures, not two halves of one: love credits the contributor and reaches
 * standing, expertise and My impact, while a reaction credits nobody at all. Any surface
 * showing both owes it to keep that legible, which is what the colour, the
 * shape and the divider between them are for - love is pink and unbordered, a reaction is an
 * outlined pill, and the hairline says where one ends.
 *
 * Love comes last and is the item that never shrinks: the strip is the part that grows a chip
 * at a time, so it is the part that has to wrap. Wrapping the two together instead put love on
 * a line of its own the moment a contribution drew more chips than the row held, taking the
 * hairline out of the row with it and leaving the two gestures reading as one list.
 */
export function ContributionActions({
  contribution,
  contributorUserIds,
}: Readonly<{
  contribution: ContributionKey;
  /** Current contributors; the heart is greyed out for each of them. */
  contributorUserIds?: string[];
}>) {
  return (
    <div className="flex items-center justify-end gap-1">
      <ReactionBar
        contribution={contribution}
        className="border-border-strong mr-1 min-w-0 justify-end border-r pr-2"
      />
      <LoveAction
        contribution={contribution}
        {...(contributorUserIds ? { contributorUserIds } : {})}
      />
    </div>
  );
}

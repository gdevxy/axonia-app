import type { MapContributions } from "@/features/expertise/domain/expertise";
import {
  authorOf,
  peopleOf,
} from "@/features/expertise/ui/contribution-labels";
import { ContributionStrip } from "@/features/expertise/ui/ContributionStrip";

/**
 * What the picture over time says in words. It stands outside the picture's box: inside, opening a mark would shrink
 * the drawing and move the mark from under the pointer.
 */
export function OverTimeNotes({
  contributions,
  failed,
  selectedId,
}: Readonly<{
  contributions: MapContributions | undefined;
  failed: boolean;
  selectedId: number | null;
}>) {
  const selected =
    contributions?.items.find(({ signalId }) => signalId === selectedId) ??
    null;
  return (
    <div className="empty:hidden xl:ml-74">
      {failed && (
        <p role="alert" className="text-destructive text-sm">
          The contributions could not be loaded.
        </p>
      )}
      {contributions?.truncated === true && (
        <p className="text-muted-foreground text-sm">
          Showing the most recent 5,000 contributions
        </p>
      )}
      <ContributionStrip
        contribution={selected}
        author={authorOf(selected, peopleOf(contributions))}
      />
    </div>
  );
}

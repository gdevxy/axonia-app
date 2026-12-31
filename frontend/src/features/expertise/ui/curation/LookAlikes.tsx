import { Merge } from "lucide-react";

import { Button } from "@/components/ui/Button";
import type { MergeSuggestion } from "@/features/expertise/domain/expertise";

/** Two tags that may be one, the likeliest pair first and one pair at a time. */
export function LookAlikes({
  suggestions,
  merged,
  onKeep,
  onKeepBoth,
}: Readonly<{
  suggestions: readonly MergeSuggestion[];
  /** The tags that already stand for others, which go into no other before they are split. */
  merged: ReadonlySet<string>;
  onKeep: (kept: string, merged: string) => void;
  onKeepBoth: (tagA: string, tagB: string) => void;
}>) {
  const [pair] = suggestions;
  if (pair === undefined) return null;
  const { tagA, tagB } = pair;
  return (
    <section
      aria-label="Look alike"
      className="woven-card flex flex-wrap items-center justify-between gap-x-6 gap-y-3 px-4 py-3 [--strand:var(--secondary)] md:px-6"
    >
      <p className="flex min-w-0 items-center gap-3 wrap-anywhere">
        <Merge
          size={20}
          aria-hidden
          className="text-muted-foreground shrink-0"
        />
        <span>
          <strong className="font-semibold">{tagA}</strong> and{" "}
          <strong className="font-semibold">{tagB}</strong> look like the same
          tag
          {suggestions.length > 1 && (
            <span className="text-muted-foreground">
              , {suggestions.length - 1} more to look at
            </span>
          )}
          {merged.has(tagA) && merged.has(tagB) && (
            <span className="text-muted-foreground block text-sm">
              Both stand for other names. Splitting one makes a merge possible.
            </span>
          )}
        </span>
      </p>
      <div className="flex flex-wrap gap-2">
        <Button variant="ghost" onPress={() => onKeepBoth(tagA, tagB)}>
          Keep both
        </Button>
        {!merged.has(tagA) && (
          <Button variant="secondary" onPress={() => onKeep(tagB, tagA)}>
            Keep {tagB}
          </Button>
        )}
        {!merged.has(tagB) && (
          <Button variant="secondary" onPress={() => onKeep(tagA, tagB)}>
            Keep {tagA}
          </Button>
        )}
      </div>
    </section>
  );
}

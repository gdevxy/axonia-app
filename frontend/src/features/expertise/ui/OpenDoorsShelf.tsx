import { useId, useState } from "react";

import { useStrandPaint } from "@/components/woven/strand-paint";
import { useOpenDoors } from "@/features/expertise/api/use-open-doors";
import { OpenDoorCard } from "@/features/expertise/ui/OpenDoorCard";
import { useStrandOfTags } from "@/features/strands/api/use-strand-of-tags";
import { useNow } from "@/lib/use-wake-at";

const SHOWN = 4;
const NEW_FOR_MS = 7 * 24 * 60 * 60 * 1000;

/** The areas people are open to questions on, before anything is typed. Absent until there is one. */
export function OpenDoorsShelf({
  slug,
  onOpen,
}: Readonly<{ slug: string; onOpen: (tag: string) => void }>) {
  const headingId = useId();
  const now = useNow().getTime();
  const strandOf = useStrandOfTags(slug);
  const paint = useStrandPaint();
  const [showAll, setShowAll] = useState(false);
  const { data } = useOpenDoors(slug);
  if (data === undefined || data.length === 0) return null;

  const shown = showAll ? data : data.slice(0, SHOWN);
  return (
    <section aria-labelledby={headingId} className="flex flex-col gap-4">
      <div className="flex items-baseline justify-between gap-3">
        <h2
          id={headingId}
          className="font-display text-foreground text-2xl font-semibold tracking-[-0.025em]"
        >
          Open to questions
        </h2>
        {!showAll && data.length > SHOWN && (
          <button
            type="button"
            onClick={() => setShowAll(true)}
            className="text-primary-ink focus-visible:ring-focus-ring min-h-11 shrink-0 cursor-pointer rounded-sm text-base font-medium underline underline-offset-4 outline-none focus-visible:ring-2"
          >
            All {data.length} areas
          </button>
        )}
      </div>
      {/* As many columns as fit cards wide enough for four ringed faces, never more than four. */}
      <ul className="grid grid-cols-[repeat(auto-fill,minmax(max(9rem,calc((100%_-_3rem)/4)),1fr))] gap-4">
        {shown.map((area) => (
          <li key={area.canonicalTag} className="flex min-w-0">
            <OpenDoorCard
              area={area}
              style={paint(strandOf([area.canonicalTag])).style}
              isNew={now - Date.parse(area.latestDeclaredAt) < NEW_FOR_MS}
              onOpen={() => onOpen(area.canonicalTag)}
            />
          </li>
        ))}
      </ul>
    </section>
  );
}

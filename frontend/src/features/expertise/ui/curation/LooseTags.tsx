import { useDroppable } from "@dnd-kit/core";
import { useId } from "react";

import { SearchField } from "@/components/ui/SearchField";
import {
  type BoardTag,
  isFound,
} from "@/features/expertise/ui/curation/curation-board";
import { NO_SUBJECT } from "@/features/expertise/ui/curation/drop";
import { TAKES_IT } from "@/features/expertise/ui/curation/SubjectCard";
import {
  type TagHandling,
  TagPile,
} from "@/features/expertise/ui/curation/TagPile";
import { cn } from "@/lib/cn";

function nothingShown(isEmpty: boolean): string {
  return isEmpty ? "Every tag is in a subject." : "None of them match.";
}

/** The tags no subject holds, with the search that also picks tags out in the subjects. */
export function LooseTags({
  tags,
  term,
  onTerm,
  handling,
}: Readonly<{
  tags: readonly BoardTag[];
  term: string;
  onTerm: (term: string) => void;
  handling: TagHandling;
}>) {
  const headingId = useId();
  const { setNodeRef, isOver } = useDroppable({ id: NO_SUBJECT });
  const shown = tags.filter((tag) => isFound(tag, term));
  return (
    <section
      ref={setNodeRef}
      aria-labelledby={headingId}
      className={cn(
        "woven-card flex min-w-0 flex-col gap-4 p-4 [--strand:var(--control-edge)] md:p-6 lg:sticky lg:top-0 lg:max-h-[calc(100dvh-9rem)] lg:overflow-y-auto",
        isOver && TAKES_IT,
      )}
    >
      <h2
        id={headingId}
        className="font-display text-xl leading-snug font-semibold tracking-[-0.02em]"
      >
        In no subject{" "}
        <span className="text-muted-foreground font-normal tabular-nums">
          {tags.length}
        </span>
      </h2>
      <SearchField
        label="Find a tag"
        placeholder="Find a tag"
        value={term}
        onChange={onTerm}
      />
      {shown.length === 0 ? (
        <p className="text-muted-foreground">
          {nothingShown(tags.length === 0)}
        </p>
      ) : (
        <TagPile label="Tags in no subject" tags={shown} handling={handling} />
      )}
    </section>
  );
}

import type { BoardTag } from "@/features/expertise/ui/curation/curation-board";
import {
  type ChipState,
  TagChip,
} from "@/features/expertise/ui/curation/TagChip";

/** How the tags on the board stand and what pressing one does, wherever it lies. */
export interface TagHandling {
  readonly stateOf: (tag: BoardTag) => ChipState;
  readonly onToggle: (name: string) => void;
  readonly onAbsorbed: () => void;
}

export function TagPile({
  label,
  tags,
  handling: { stateOf, onToggle, onAbsorbed },
}: Readonly<{
  label: string;
  tags: readonly BoardTag[];
  handling: TagHandling;
}>) {
  return (
    <ul aria-label={label} className="flex flex-wrap gap-2">
      {tags.map((tag) => (
        <li key={tag.name} className="max-w-full min-w-0">
          <TagChip
            tag={tag}
            state={stateOf(tag)}
            onToggle={() => onToggle(tag.name)}
            onAbsorbed={onAbsorbed}
          />
        </li>
      ))}
    </ul>
  );
}

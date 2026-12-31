import { useDndContext, useDraggable, useDroppable } from "@dnd-kit/core";
import { Merge } from "lucide-react";
import type { ReactNode } from "react";

import type { BoardTag } from "@/features/expertise/ui/curation/curation-board";
import { dropOn, tagDropId } from "@/features/expertise/ui/curation/drop";
import { cn } from "@/lib/cn";

const CHIP =
  "border-strand/45 inline-flex min-h-11 max-w-full items-center gap-2 rounded-full border bg-[color-mix(in_srgb,var(--strand)_16%,var(--surface))] px-4 text-base font-medium md:min-h-10";

function ChipWords({
  tag: { name, aliases },
  children,
}: Readonly<{ tag: BoardTag; children?: ReactNode }>) {
  return (
    <>
      <span className="truncate">{name}</span>
      {aliases.length > 0 && (
        <span className="text-sm opacity-75">+{aliases.length}</span>
      )}
      {children}
    </>
  );
}

/** What follows the pointer while tags are on the way. */
export function TagInHand({
  tag,
  others,
}: Readonly<{
  tag: BoardTag;
  /** How many more travel along. */
  others: number;
}>) {
  const { over } = useDndContext();
  const drop = dropOn(over === null ? null : String(over.id));
  return (
    <span
      className={cn(
        CHIP,
        "bg-foreground text-background w-max max-w-96 cursor-grabbing border-transparent shadow-lg",
      )}
    >
      <ChipWords tag={tag}>
        {others > 0 && (
          <span className="bg-background text-foreground -mr-1.5 rounded-full px-2 text-sm font-semibold">
            {others + 1}
          </span>
        )}
        {drop?.kind === "merge" && (
          <span className="inline-flex min-w-0 items-center gap-2">
            <Merge size={16} aria-hidden className="shrink-0" />
            <span className="truncate">into {drop.into}</span>
          </span>
        )}
      </ChipWords>
    </span>
  );
}

function chipLabel({ name, aliases }: BoardTag, isOffMap: boolean): string {
  return [
    name,
    ...(aliases.length > 0 ? [`also ${aliases.join(", ")}`] : []),
    ...(isOffMap ? ["not on the map"] : []),
  ].join(", ");
}

export interface ChipState {
  readonly isSelected: boolean;
  /** On its way somewhere, under the pointer or along with the one that is. */
  readonly isTravelling: boolean;
  /** Steps back beside the tags that were looked for. */
  readonly isQuiet: boolean;
  /** Its subject holds it, but the map has nothing to draw it by. */
  readonly isOffMap: boolean;
  /** What is on the way may be merged into it. */
  readonly takesMerge: boolean;
  /** Just took another tag in. */
  readonly isAbsorbing: boolean;
}

/** A tag to press, to drag, and to drop another one on. */
export function TagChip({
  tag,
  state,
  onToggle,
  onAbsorbed,
}: Readonly<{
  tag: BoardTag;
  state: ChipState;
  onToggle: () => void;
  onAbsorbed: () => void;
}>) {
  const id = tagDropId(tag.name);
  const { setNodeRef: setDragRef, listeners } = useDraggable({ id });
  const { setNodeRef: setDropRef, isOver } = useDroppable({
    id,
    disabled: !state.takesMerge,
  });
  const { isSelected, isTravelling, isQuiet, isOffMap, isAbsorbing } = state;
  return (
    <button
      ref={(node) => {
        setDragRef(node);
        setDropRef(node);
      }}
      type="button"
      {...listeners}
      onClick={onToggle}
      onAnimationEnd={onAbsorbed}
      data-tag={tag.name}
      aria-pressed={isSelected}
      aria-keyshortcuts={isSelected ? "a" : undefined}
      aria-label={chipLabel(tag, isOffMap)}
      className={cn(
        CHIP,
        "focus-visible:ring-focus-ring focus-visible:ring-offset-background hover:border-foreground relative cursor-grab touch-manipulation transition-[color,background-color,border-color,opacity] outline-none select-none [-webkit-touch-callout:none] focus-visible:ring-2 focus-visible:ring-offset-2",
        isSelected &&
          "bg-foreground text-background hover:border-foreground border-transparent",
        isOver && "outline-foreground outline-2 outline-offset-2",
        isQuiet && "opacity-35",
        isTravelling && "opacity-40",
        isAbsorbing && "animate-merge-pulse",
      )}
    >
      <ChipWords tag={tag}>
        {isOffMap && <span className="text-sm opacity-75">not on the map</span>}
      </ChipWords>
    </button>
  );
}

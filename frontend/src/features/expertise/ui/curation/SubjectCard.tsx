import { useDroppable } from "@dnd-kit/core";
import { Pencil, Trash2 } from "lucide-react";
import { type CSSProperties, useId } from "react";

import { IconButton } from "@/components/ui/IconButton";
import { Knot } from "@/components/woven/Knot";
import type { BoardSubject } from "@/features/expertise/ui/curation/curation-board";
import { subjectDropId } from "@/features/expertise/ui/curation/drop";
import {
  type TagHandling,
  TagPile,
} from "@/features/expertise/ui/curation/TagPile";
import { cn } from "@/lib/cn";

export const subjectKnot = (id: number) => `subject-${id}`;

/** What a place looks like while a tag is held over it. */
export const TAKES_IT =
  "outline-strand outline-2 outline-offset-4 outline-dashed";

/** One subject with the tags it holds, tied to the strand it is everywhere else. */
export function SubjectCard({
  subject: { area, tags },
  style,
  handling,
  onRename,
  onDelete,
}: Readonly<{
  subject: BoardSubject;
  style: CSSProperties;
  handling: TagHandling;
  onRename: () => void;
  onDelete: () => void;
}>) {
  const nameId = useId();
  const { setNodeRef, isOver } = useDroppable({ id: subjectDropId(area.id) });
  return (
    <section
      aria-labelledby={nameId}
      style={style}
      className="grid grid-cols-[minmax(0,1fr)] md:grid-cols-[auto_minmax(0,1fr)] md:gap-9"
    >
      <Knot name={subjectKnot(area.id)} className="self-center max-md:hidden">
        {tags.length}
      </Knot>
      <div
        ref={setNodeRef}
        className={cn(
          "woven-card flex min-w-0 flex-col gap-3 p-4 md:px-6 md:py-5",
          isOver && TAKES_IT,
        )}
      >
        <div className="flex items-center justify-between gap-3">
          <h2
            id={nameId}
            className="font-display text-foreground min-w-0 text-xl leading-snug font-semibold tracking-[-0.02em] wrap-anywhere"
          >
            {area.name}
          </h2>
          <div className="-mr-2 flex shrink-0 gap-2">
            <IconButton label={`Rename ${area.name}`} onPress={onRename}>
              <Pencil aria-hidden />
            </IconButton>
            <IconButton
              tone="danger"
              label={`Delete ${area.name}`}
              onPress={onDelete}
            >
              <Trash2 aria-hidden />
            </IconButton>
          </div>
        </div>
        {tags.length === 0 ? (
          <p className="text-muted-foreground flex min-h-10 items-center">
            Holds no tags yet.
          </p>
        ) : (
          <TagPile
            label={`Tags in ${area.name}`}
            tags={tags}
            handling={handling}
          />
        )}
      </div>
    </section>
  );
}

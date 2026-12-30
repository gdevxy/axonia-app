import { useRef } from "react";
import { Link } from "react-router-dom";

import type { Room } from "@/components/nerve/camera";
import { LABEL_ROOM, nameLines } from "@/components/nerve/label-column";
import { useRoom } from "@/components/nerve/use-room";
import {
  ON_STRAND,
  subjectState,
} from "@/features/expertise/ui/subjects/subject-words";
import { useNamePlaces } from "@/features/expertise/ui/subjects/use-name-places";
import type { Strand } from "@/features/strands/domain/strands";
import { subjectPath } from "@/features/strands/domain/subjects";
import { StrandMark } from "@/features/strands/ui/StrandMark";
import { cn } from "@/lib/cn";
import { useNow } from "@/lib/use-wake-at";

interface Props {
  slug: string;
  strands: readonly Strand[];
  /** The strand pointed at, so its name and its light answer together. */
  onPoint: (strand: number | null) => void;
  /** Where the strands may spread: behind the names, clear of the page's own words. */
  onRoom: (room: Room | null) => void;
}

const LISTED = "border-border flex border-t last:border-b";
const PLACED = `absolute top-0 left-0 w-max transition-opacity duration-500 ${LABEL_ROOM}`;

/** Every subject by name: on its strand while the nerve is drawn, as a plain list without it. */
export function SubjectNames({
  slug,
  strands,
  onPoint,
  onRoom,
}: Readonly<Props>) {
  const listRef = useRef<HTMLUListElement>(null);
  const mode = useNamePlaces(listRef, strands.length);
  useRoom(listRef, onRoom);
  const now = useNow();
  const listed = mode === "list";
  return (
    <ul
      ref={listRef}
      aria-label="Subjects"
      className={
        listed
          ? "flex flex-col max-md:mt-5"
          : "pointer-events-none relative flex-1"
      }
    >
      {strands.map((strand, index) => (
        <li
          key={strand.key}
          className={cn(
            listed ? LISTED : PLACED,
            mode === "waiting" && "opacity-0",
          )}
        >
          <Link
            to={subjectPath(slug, strand.key)}
            onPointerEnter={() => onPoint(index)}
            onPointerLeave={() => onPoint(null)}
            onFocus={() => onPoint(index)}
            onBlur={() => onPoint(null)}
            className={cn(
              "group focus-visible:ring-focus-ring pointer-events-auto flex min-w-0 items-baseline gap-x-3 outline-none focus-visible:ring-2",
              listed ? "w-full rounded-full py-4" : `flex-wrap ${ON_STRAND}`,
            )}
          >
            {listed && (
              <StrandMark
                strand={{ index, count: strands.length }}
                className="min-h-6"
              />
            )}
            <span
              title={strand.name}
              className={cn(
                "font-display text-foreground group-hover:text-primary-ink min-w-0 text-lg leading-tight font-semibold tracking-[-0.02em] wrap-anywhere",
                nameLines(listed ? 1 : strands.length),
              )}
            >
              {strand.name}
            </span>
            <span className="text-quiet-ink shrink-0 text-xs md:text-sm">
              {subjectState(strand, now)}
            </span>
          </Link>
        </li>
      ))}
    </ul>
  );
}

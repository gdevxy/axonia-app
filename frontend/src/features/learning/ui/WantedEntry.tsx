import { ChevronDown } from "lucide-react";
import {
  type CSSProperties,
  type ReactNode,
  useEffect,
  useId,
  useRef,
} from "react";

import { MemberFacepile } from "@/components/patterns/MemberFacepile";
import type { WantedArea } from "@/features/learning/domain/learning";
import { LearnersList } from "@/features/learning/ui/LearnersList";
import { areaKnot, learnersKnot } from "@/features/learning/ui/learning-knots";
import {
  facepileOf,
  WhoCanBeAsked,
} from "@/features/learning/ui/WhoCanBeAsked";
import { cn } from "@/lib/cn";

export const LEARNING_COLUMNS =
  "grid-cols-1 lg:grid-cols-[12rem_minmax(0,1fr)_11rem] lg:gap-x-12 xl:grid-cols-[12rem_minmax(0,1fr)_14rem] xl:gap-x-28";

function Learners({ area }: Readonly<{ area: WantedArea }>) {
  const { tag, learners, learnerFaces } = area;
  const unseen = learners - learnerFaces.length;
  return (
    <div className="flex min-w-0 items-center gap-2 lg:order-first lg:justify-end">
      <span className="sr-only">
        {`${learners} ${learners === 1 ? "wants" : "want"} to learn ${tag}`}
      </span>
      <span
        aria-hidden
        data-knot={learnersKnot(tag)}
        className="flex items-center gap-2 lg:flex-row-reverse"
      >
        <MemberFacepile
          members={facepileOf(learnerFaces)}
          size="size-11 text-sm max-lg:size-9 max-lg:text-xs"
          ground="page"
        />
        {unseen > 0 && (
          <span className="text-muted-foreground text-sm tabular-nums">
            {learnerFaces.length === 0 ? unseen : `+${unseen}`}
          </span>
        )}
      </span>
    </div>
  );
}

/** One area between the people who want to learn it and the people who can be asked. */
export function WantedEntry({
  slug,
  area,
  isOpen,
  onOpen,
  style,
  action,
}: Readonly<{
  slug: string;
  area: WantedArea;
  isOpen: boolean;
  onOpen: () => void;
  style: CSSProperties;
  action: ReactNode;
}>) {
  const nameId = useId();
  const listId = useId();
  const { tag } = area;
  const row = useRef<HTMLLIElement>(null);
  const isOpenOnArrival = useRef(isOpen);
  useEffect(() => {
    if (isOpenOnArrival.current)
      row.current?.scrollIntoView?.({ block: "center" });
  }, []);
  return (
    <li
      ref={row}
      aria-labelledby={nameId}
      style={style}
      className={cn(
        "max-lg:woven-card grid grid-cols-[auto_minmax(0,1fr)] items-center gap-x-5 gap-y-3 max-lg:p-4",
        LEARNING_COLUMNS,
      )}
    >
      <article
        data-knot={areaKnot(tag)}
        className="lg:woven-card min-w-0 max-lg:col-span-2 lg:px-6 lg:py-4"
      >
        <div className="flex items-center justify-between gap-4">
          <h2 className="min-w-0">
            <button
              type="button"
              id={nameId}
              aria-expanded={isOpen}
              aria-controls={listId}
              onClick={onOpen}
              className="font-display text-foreground focus-visible:ring-focus-ring flex min-h-11 cursor-pointer items-center gap-2 rounded-lg text-left text-xl leading-snug font-semibold tracking-[-0.02em] wrap-anywhere outline-none focus-visible:ring-2"
            >
              {tag}
              <ChevronDown
                size={18}
                aria-hidden
                className={cn(
                  "text-muted-foreground shrink-0 transition-transform",
                  isOpen && "rotate-180",
                )}
              />
            </button>
          </h2>
          {action}
        </div>
        <div id={listId} hidden={!isOpen}>
          {isOpen && <LearnersList slug={slug} tag={tag} />}
        </div>
      </article>
      <Learners area={area} />
      <div className="min-w-0 max-lg:justify-self-end">
        <WhoCanBeAsked slug={slug} area={area} />
      </div>
    </li>
  );
}

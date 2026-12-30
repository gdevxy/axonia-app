import { notifyError } from "@/components/ui/notice-queue";
import { useStrandPaint } from "@/components/woven/strand-paint";
import type { Thread } from "@/components/woven/thread";
import { ThreadField } from "@/components/woven/ThreadField";
import {
  useAddIntent,
  useRemoveIntent,
} from "@/features/learning/api/use-learning";
import type {
  LearningPage,
  WantedArea,
} from "@/features/learning/domain/learning";
import { learningErrorMessage } from "@/features/learning/learning-errors";
import {
  areaKnot,
  askedKnot,
  learnersKnot,
} from "@/features/learning/ui/learning-knots";
import { LearnToggle } from "@/features/learning/ui/LearnToggle";
import {
  LEARNING_COLUMNS,
  WantedEntry,
} from "@/features/learning/ui/WantedEntry";
import { useStrandOfTags } from "@/features/strands/api/use-strand-of-tags";
import { cn } from "@/lib/cn";
import { useMediaQuery } from "@/lib/use-media-query";

const FIBRES_PER_LEARNER = 7;
const MOST_FIBRES = 42;
const ANSWER_FIBRES = 16;
const FRAYED = 84;

function threadsOf(
  { tag, learners, canBeAsked, openCount }: WantedArea,
  rgb: Thread["rgb"],
): Thread[] {
  const from = { knot: areaKnot(tag), side: "right" } as const;
  const isAnswered = openCount > 0 || canBeAsked > 0;
  return [
    {
      id: learnersKnot(tag),
      from: { knot: learnersKnot(tag), side: "right" },
      to: { knot: areaKnot(tag), side: "left" },
      rgb,
      fibres: Math.min(MOST_FIBRES, learners * FIBRES_PER_LEARNER),
    },
    {
      id: askedKnot(tag),
      from,
      to: isAnswered
        ? { knot: askedKnot(tag), side: "left" }
        : { loose: FRAYED },
      rgb,
      fibres: ANSWER_FIBRES,
    },
  ];
}

/** Everything somebody wants to learn, each area tied to its learners and to who can be asked. */
export function WantedList({
  slug,
  page,
  opened,
  onOpen,
}: Readonly<{
  slug: string;
  page: LearningPage;
  opened: string | null;
  onOpen: (tag: string | null) => void;
}>) {
  const add = useAddIntent(slug);
  const remove = useRemoveIntent(slug);
  const strandOf = useStrandOfTags(slug);
  const paint = useStrandPaint();
  const isSideBySide = useMediaQuery("(min-width: 1024px)");
  const mine = new Set(page.mine.map(({ tag }) => tag));
  const rows = page.wanted.map((area) => ({
    area,
    ...paint(strandOf([area.tag])),
  }));

  function toggle(tag: string) {
    if (mine.has(tag)) remove.mutate(tag);
    else
      add.mutate(tag, {
        onError: (error) => notifyError(learningErrorMessage(error)),
      });
  }

  const actionFor = (tag: string) => {
    const isMine = mine.has(tag);
    if (!page.member || (page.archived && !isMine)) return null;
    return (
      <LearnToggle
        tag={tag}
        isMine={isMine}
        isBusy={
          remove.isRemoving(tag) || (add.isPending && add.variables === tag)
        }
        isFull={page.mine.length >= page.limit}
        onToggle={() => toggle(tag)}
      />
    );
  };

  return (
    <ThreadField
      threads={
        isSideBySide
          ? rows.flatMap(({ area, rgb }) => threadsOf(area, rgb))
          : []
      }
    >
      <div
        aria-hidden
        className={cn(
          "text-muted-foreground mb-3 hidden text-sm font-medium lg:grid",
          LEARNING_COLUMNS,
        )}
      >
        <span className="text-right">Want to learn</span>
        <span />
        <span>Can be asked</span>
      </div>
      <ul className="grid grid-cols-1 gap-4">
        {rows.map(({ area, style }) => (
          <WantedEntry
            key={area.tag}
            slug={slug}
            area={area}
            style={style}
            isOpen={area.tag === opened}
            onOpen={() => onOpen(area.tag === opened ? null : area.tag)}
            action={actionFor(area.tag)}
          />
        ))}
      </ul>
    </ThreadField>
  );
}

import { notifyError } from "@/components/ui/notice-queue";
import { useStrandPaint } from "@/components/woven/strand-paint";
import { useAddIntent } from "@/features/learning/api/use-learning";
import { learningErrorMessage } from "@/features/learning/learning-errors";
import { LearnToggle } from "@/features/learning/ui/LearnToggle";
import { useStrandOfTags } from "@/features/strands/api/use-strand-of-tags";

/** The area a link leads to when it is on nobody's list, to be the first to put it there. */
export function UnwantedArea({
  slug,
  tag,
}: Readonly<{ slug: string; tag: string }>) {
  const add = useAddIntent(slug);
  const strandOf = useStrandOfTags(slug);
  const paint = useStrandPaint();
  return (
    <section
      aria-label={tag}
      style={paint(strandOf([tag])).style}
      className="woven-card flex flex-wrap items-center justify-between gap-x-6 gap-y-3 px-4 py-3 md:px-6"
    >
      <p className="min-w-0 wrap-anywhere">
        Nobody has <strong className="font-semibold">{tag}</strong> on their
        list yet
      </p>
      <LearnToggle
        tag={tag}
        isMine={false}
        isBusy={add.isPending}
        isFull={false}
        onToggle={() =>
          add.mutate(tag, {
            onError: (error) => notifyError(learningErrorMessage(error)),
          })
        }
      />
    </section>
  );
}

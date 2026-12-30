import { AnimatePresence, LayoutGroup, motion } from "framer-motion";
import { type ReactNode } from "react";

import { EmptyState } from "@/components/patterns/EmptyState";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { Skeleton } from "@/components/ui/Skeleton";
import { useStrandPaint } from "@/components/woven/strand-paint";
import { ThreadField } from "@/components/woven/ThreadField";
import { trunkThread } from "@/components/woven/trunk";
import { useTopics } from "@/features/events/api/use-topics";
import {
  type Topic,
  type TopicKind,
  topicPeopleIds,
} from "@/features/events/domain/topic";
import { topicKnot } from "@/features/events/ui/topic-knot";
import { TopicRow } from "@/features/events/ui/TopicRow";
import { useUsers } from "@/features/identity/api/use-users";
import { useStrandOfTags } from "@/features/strands/api/use-strand-of-tags";

/** An idea nobody wants yet still hangs by a few fibres; past the last step more would only be paint. */
const FEWEST_FIBRES = 6;
const FIBRES_PER_WISH = 5;
const MOST_FIBRES = 56;

function useIdeaThreads(slug: string, topics: readonly Topic[]) {
  const strandOf = useStrandOfTags(slug);
  const paint = useStrandPaint();
  const ideas = topics.map((topic) => ({
    topic,
    strand: strandOf(topic.tags),
  }));
  const threads = ideas.map(({ topic, strand }, place) =>
    trunkThread(
      topicKnot(topic.id),
      place,
      paint(strand),
      Math.min(MOST_FIBRES, FEWEST_FIBRES + topic.voteCount * FIBRES_PER_WISH),
    ),
  );
  return { ideas, threads };
}

const LIST_PARAMS = { page: 0, size: 50, status: "PROPOSED" } as const;

interface Props {
  slug: string;
  kind?: TopicKind;
  renderPlan?: (topic: Topic) => ReactNode;
  renderTopicActions?: (topic: Topic) => ReactNode;
}

export function BacklogPanel({
  slug,
  kind,
  renderPlan,
  renderTopicActions,
}: Readonly<Props>) {
  const topics = useTopics(slug, { ...LIST_PARAMS, ...(kind ? { kind } : {}) });
  const sorted = (topics.data?.content ?? [])
    .slice()
    .sort((a, b) => b.voteCount - a.voteCount);
  const users = useUsers(topicPeopleIds(sorted)).data ?? {};
  const { ideas, threads } = useIdeaThreads(slug, sorted);

  if (topics.isLoading) {
    return <BacklogSkeleton />;
  }

  if (topics.isError) {
    return (
      <LoadFailed inline message="Could not load the ideas." query={topics} />
    );
  }

  if (sorted.length === 0) {
    return (
      <EmptyState
        title={kind === undefined ? "No ideas yet" : "Nothing of this kind"}
        description="Any subject worth a talk can go here, with or without somebody to give it."
      />
    );
  }

  return (
    <LayoutGroup>
      <ThreadField threads={threads}>
        <ul className="grid gap-4 md:gap-5">
          <AnimatePresence initial={false}>
            {ideas.map(({ topic, strand }) => (
              <motion.li
                key={topic.id}
                layout
                initial={{ opacity: 0, y: -8 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: 8 }}
                transition={{ duration: 0.22, ease: "easeOut" }}
              >
                <TopicRow
                  slug={slug}
                  topic={topic}
                  users={users}
                  strand={strand}
                  plan={renderPlan?.(topic)}
                  {...(renderTopicActions
                    ? { actions: renderTopicActions(topic) }
                    : {})}
                />
              </motion.li>
            ))}
          </AnimatePresence>
        </ul>
      </ThreadField>
    </LayoutGroup>
  );
}

function BacklogSkeleton() {
  return (
    <div role="status" aria-label="Loading" className="flex flex-col gap-4">
      {[0, 1, 2].map((row) => (
        <Skeleton key={row} className="h-32" />
      ))}
    </div>
  );
}

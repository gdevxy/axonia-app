import { AnimatePresence, motion } from "framer-motion";
import { useState } from "react";
import { Link } from "react-router-dom";

import { EmptyState } from "@/components/patterns/EmptyState";
import { Pagination } from "@/components/patterns/Pagination";
import { SearchField } from "@/components/ui/SearchField";
import { Skeleton } from "@/components/ui/Skeleton";
import { usePastTopics } from "@/features/events/api/use-topics";
import { type Topic, topicPeopleIds } from "@/features/events/domain/topic";
import { DateTile } from "@/features/events/ui/DateTile";
import { SettledActionItems } from "@/features/events/ui/SettledActionItems";
import { TopicByline } from "@/features/events/ui/TopicByline";
import { TopicKindBadge } from "@/features/events/ui/TopicKindBadge";
import { TopicListCard } from "@/features/events/ui/TopicListCard";
import { TopicSpeakerStack } from "@/features/events/ui/TopicSpeakerStack";
import { useUsers } from "@/features/identity/api/use-users";
import type { User } from "@/features/identity/domain/user";

const PAGE_SIZE = 20;

function heldAt(topic: Topic): string {
  return topic.scheduledFor?.scheduledAt ?? topic.updatedAt;
}

function PastTopicMeta({
  slug,
  topic,
  users,
}: Readonly<{ slug: string; topic: Topic; users: Record<string, User> }>) {
  return (
    <>
      <TopicKindBadge kind={topic.kind} />
      <TopicByline
        userId={topic.proposerUserId}
        name={topic.proposerDisplayName}
        user={users[topic.proposerUserId]}
      />
      {topic.scheduledFor && (
        <Link
          to={`/communities/${slug}/sessions/${topic.scheduledFor.sessionId}`}
          className="hover:text-primary-ink underline-offset-4 hover:underline"
        >
          {topic.scheduledFor.scheduleLabel}
        </Link>
      )}
      {topic.voteCount > 0 && (
        <span>
          {topic.voteCount} {topic.voteCount === 1 ? "vote" : "votes"} when held
        </span>
      )}
    </>
  );
}

function PastTopicsList({
  slug,
  topics,
  isLoading,
  isError,
}: Readonly<{
  slug: string;
  topics: Topic[];
  isLoading: boolean;
  isError: boolean;
}>) {
  const users = useUsers(topicPeopleIds(topics)).data ?? {};
  if (isLoading) {
    return <PastSkeleton />;
  }
  if (isError) {
    return (
      <p role="alert" className="text-danger-ink text-sm">
        Could not load the ideas.
      </p>
    );
  }
  if (topics.length === 0) {
    return (
      <EmptyState
        title="Nothing given yet"
        description="An idea lands here once its session is held."
      />
    );
  }

  return (
    <ul className="border-border divide-border divide-y border-y">
      <AnimatePresence initial={false}>
        {topics.map((topic) => (
          <motion.li
            key={topic.id}
            layout
            exit={{ opacity: 0, y: 8 }}
            transition={{ duration: 0.22, ease: "easeOut" }}
          >
            <TopicListCard
              leading={<DateTile iso={heldAt(topic)} />}
              people={
                <TopicSpeakerStack
                  slug={slug}
                  topic={topic}
                  users={users}
                  interactive={false}
                />
              }
              title={topic.title}
              meta={<PastTopicMeta slug={slug} topic={topic} users={users} />}
            />
          </motion.li>
        ))}
      </AnimatePresence>
    </ul>
  );
}

function PastSkeleton() {
  return (
    <div role="status" aria-label="Loading" className="flex flex-col gap-4">
      {[0, 1, 2].map((row) => (
        <Skeleton key={row} className="h-20" />
      ))}
    </div>
  );
}

/** The Past tab: the community's finished work - topics held at a session, and the action items
 *  it has settled since. */
export function PastTopicsPanel({ slug }: Readonly<{ slug: string }>) {
  const [q, setQ] = useState("");
  const [page, setPage] = useState(0);

  const params = {
    page,
    size: PAGE_SIZE,
    ...(q.trim() !== "" ? { q: q.trim() } : {}),
  };

  const topics = usePastTopics(slug, params);
  const data = topics.data;
  const totalPages = data?.totalPages ?? 0;

  return (
    <div className="flex flex-col gap-6">
      <SearchField
        label="Search past ideas"
        value={q}
        onChange={(value) => {
          setQ(value);
          setPage(0);
        }}
        placeholder="Title or description"
      />

      <PastTopicsList
        slug={slug}
        topics={data?.content ?? []}
        isLoading={topics.isLoading}
        isError={topics.isError}
      />

      {totalPages > 1 && (
        <Pagination
          page={page}
          totalPages={totalPages}
          onPageChange={setPage}
        />
      )}

      <SettledActionItems slug={slug} />
    </div>
  );
}

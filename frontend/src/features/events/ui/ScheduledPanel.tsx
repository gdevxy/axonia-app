import { AnimatePresence, LayoutGroup, motion } from "framer-motion";
import type { ReactNode } from "react";
import { Link } from "react-router-dom";

import { EmptyState } from "@/components/patterns/EmptyState";
import { LoadFailed } from "@/components/patterns/LoadFailed";
import { Skeleton } from "@/components/ui/Skeleton";
import { useTopics } from "@/features/events/api/use-topics";
import {
  groupTopicsBySession,
  type SessionGroup,
} from "@/features/events/domain/group-topics-by-session";
import { relativeDayLabel } from "@/features/events/domain/relative-day-label";
import { type Topic, topicPeopleIds } from "@/features/events/domain/topic";
import { TopicByline } from "@/features/events/ui/TopicByline";
import { TopicKindBadge } from "@/features/events/ui/TopicKindBadge";
import { TopicListCard } from "@/features/events/ui/TopicListCard";
import { TopicSpeakerStack } from "@/features/events/ui/TopicSpeakerStack";
import { useUsers } from "@/features/identity/api/use-users";
import type { User } from "@/features/identity/domain/user";
import { cn } from "@/lib/cn";
import { useNow } from "@/lib/use-wake-at";

const LIST_PARAMS = { page: 0, size: 50, status: "SCHEDULED" } as const;

function peopleIdsOf(groups: SessionGroup[]): string[] {
  return topicPeopleIds(groups.flatMap((group) => group.topics));
}

function CountdownChip({ scheduledAt }: Readonly<{ scheduledAt: string }>) {
  const { label, soon } = relativeDayLabel(useNow(), new Date(scheduledAt));
  return (
    <span
      className={cn(
        "rounded-full px-3 py-1 text-sm font-medium",
        soon
          ? "bg-primary/10 text-primary-ink"
          : "bg-muted text-muted-foreground",
      )}
    >
      {label}
    </span>
  );
}

function SessionNode({
  slug,
  group,
  users,
  renderScheduledActions,
}: Readonly<{
  slug: string;
  group: SessionGroup;
  users: Record<string, User>;
  renderScheduledActions?: (topic: Topic) => ReactNode;
}>) {
  const date = new Date(group.scheduledAt).toLocaleDateString(undefined, {
    weekday: "short",
    day: "numeric",
    month: "short",
  });
  return (
    <li>
      <div className="mb-3 flex flex-wrap items-baseline gap-x-4 gap-y-1">
        <Link
          to={`/communities/${slug}/sessions/${group.sessionId}`}
          className="font-display text-foreground hover:text-primary-ink focus-visible:ring-focus-ring rounded-sm text-2xl font-semibold tracking-[-0.025em] outline-none focus-visible:ring-2"
        >
          {date}
        </Link>
        <span className="text-muted-foreground text-base">
          {group.scheduleLabel}
        </span>
        <CountdownChip scheduledAt={group.scheduledAt} />
      </div>
      <ul className="border-border divide-border divide-y border-y">
        <AnimatePresence initial={false}>
          {group.topics.map((topic) => (
            <motion.li
              key={topic.id}
              layout
              initial={{ opacity: 0, y: -8 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: 8 }}
              transition={{ duration: 0.22, ease: "easeOut" }}
            >
              <TopicListCard
                people={
                  <TopicSpeakerStack
                    slug={slug}
                    topic={topic}
                    users={users}
                    interactive={false}
                  />
                }
                title={topic.title}
                meta={
                  <>
                    <TopicKindBadge kind={topic.kind} />
                    <TopicByline
                      userId={topic.proposerUserId}
                      name={topic.proposerDisplayName}
                      user={users[topic.proposerUserId]}
                    />
                  </>
                }
                trailing={renderScheduledActions?.(topic)}
              />
            </motion.li>
          ))}
        </AnimatePresence>
      </ul>
    </li>
  );
}

function ScheduledSkeleton() {
  return (
    <div role="status" aria-label="Loading" className="flex flex-col gap-4">
      {[0, 1].map((row) => (
        <Skeleton key={row} className="h-24" />
      ))}
    </div>
  );
}

export function ScheduledPanel({
  slug,
  renderScheduledActions,
}: Readonly<{
  slug: string;
  renderScheduledActions?: (topic: Topic) => ReactNode;
}>) {
  const topics = useTopics(slug, LIST_PARAMS);
  const groups = groupTopicsBySession(topics.data?.content ?? [], useNow());
  const users = useUsers(peopleIdsOf(groups)).data ?? {};

  if (topics.isLoading) {
    return <ScheduledSkeleton />;
  }
  if (topics.isError) {
    return (
      <LoadFailed inline message="Could not load the ideas." query={topics} />
    );
  }
  if (groups.length === 0) {
    return (
      <EmptyState
        title="Nothing planned yet"
        description="An idea planned on a session appears here."
      />
    );
  }

  return (
    <LayoutGroup>
      <ol className="flex flex-col gap-10">
        {groups.map((group) => (
          <SessionNode
            key={group.sessionId}
            slug={slug}
            group={group}
            users={users}
            {...(renderScheduledActions ? { renderScheduledActions } : {})}
          />
        ))}
      </ol>
    </LayoutGroup>
  );
}

import type { ReactNode } from "react";
import { useState } from "react";

import { PageHeader } from "@/components/patterns/PageHeader";
import { SegmentedControl } from "@/components/ui/SegmentedControl";
import { useContributionPolicy } from "@/features/community/api/use-contribution-policy";
import { useMyMembership } from "@/features/community/api/use-membership";
import { useIsOrganizer } from "@/features/community/api/use-organizer";
import {
  useActionItems,
  useSettledActionItems,
} from "@/features/events/api/use-action-items";
import { useTopicCounts } from "@/features/events/api/use-topics";
import type { Topic, TopicKind } from "@/features/events/domain/topic";
import { ActionItemsTab } from "@/features/events/ui/ActionItemsTab";
import { AskForATalk } from "@/features/events/ui/AskForATalk";
import { BacklogPanel } from "@/features/events/ui/BacklogPanel";
import { PastTopicsPanel } from "@/features/events/ui/PastTopicsPanel";
import { PlanTopicDialog } from "@/features/events/ui/PlanTopicDialog";
import { ScheduledPanel } from "@/features/events/ui/ScheduledPanel";
import { cn } from "@/lib/cn";
import { useMediaQuery } from "@/lib/use-media-query";

type Tab = "backlog" | "scheduled" | "action-items" | "past";

const OPEN_ACTION_ITEMS = { outcome: "OPEN" } as const;

const KIND_FILTERS: ReadonlyArray<{
  id: TopicKind | undefined;
  label: string;
}> = [
  { id: undefined, label: "All" },
  { id: "REQUEST", label: "Requests" },
  { id: "OFFER", label: "Offers" },
];

function withCount(count: number | undefined): { count?: number } {
  return count === undefined ? {} : { count };
}

/** The Past tab holds settled action items beside done topics, so its badge counts both. Either
 *  half still unanswered leaves it off: a half-counted total reads as a smaller one. */
function withSum(
  a: number | undefined,
  b: number | undefined,
): { count?: number } {
  if (a === undefined || b === undefined) return {};
  return { count: a + b };
}

function BacklogTabContent({
  tab,
  slug,
  kind,
  renderTopicActions,
  renderScheduledActions,
}: Readonly<{
  tab: Tab;
  slug: string;
  kind: TopicKind | undefined;
  renderTopicActions?: (topic: Topic) => ReactNode;
  renderScheduledActions?: (topic: Topic) => ReactNode;
}>) {
  const renderPlan = usePlan(slug);
  if (tab === "backlog") {
    return (
      <BacklogPanel
        slug={slug}
        {...(kind ? { kind } : {})}
        {...(renderPlan ? { renderPlan } : {})}
        {...(renderTopicActions ? { renderTopicActions } : {})}
      />
    );
  }
  if (tab === "scheduled") {
    return (
      <ScheduledPanel
        slug={slug}
        {...(renderScheduledActions ? { renderScheduledActions } : {})}
      />
    );
  }
  if (tab === "action-items") {
    return <ActionItemsTab slug={slug} />;
  }
  return <PastTopicsPanel slug={slug} />;
}

/** Any member may put an idea on a session and give it; leaving it free for somebody else takes
 *  the right to queue. */
function usePlan(slug: string): ((topic: Topic) => ReactNode) | undefined {
  const { data: membership } = useMyMembership(slug);
  const isOrganizer = useIsOrganizer(slug);
  const { canQueueTopics } = useContributionPolicy(slug);
  if (membership === undefined || membership === null) return undefined;
  return (topic) => (
    <PlanTopicDialog
      slug={slug}
      topic={topic}
      canLeaveOpen={isOrganizer || canQueueTopics}
    />
  );
}

/** Quieter than the tabs it narrows: plain words, the picked one underlined. */
function BacklogKindFilter({
  kind,
  onKind,
}: Readonly<{
  kind: TopicKind | undefined;
  onKind: (v: TopicKind | undefined) => void;
}>) {
  return (
    <div role="group" aria-label="Kind of idea" className="flex gap-5">
      {KIND_FILTERS.map((filter) => {
        const picked = kind === filter.id;
        return (
          <button
            key={filter.label}
            type="button"
            aria-pressed={picked}
            onClick={() => onKind(filter.id)}
            className={cn(
              "focus-visible:ring-focus-ring min-h-11 cursor-pointer rounded-sm text-sm font-medium underline-offset-8 outline-none focus-visible:ring-2",
              picked
                ? "text-foreground decoration-primary underline decoration-2"
                : "text-muted-foreground hover:text-foreground",
            )}
          >
            {filter.label}
          </button>
        );
      })}
    </div>
  );
}

export function BacklogView({
  slug,
  renderTopicActions,
  renderScheduledActions,
}: Readonly<{
  slug: string;
  renderTopicActions?: (topic: Topic) => ReactNode;
  renderScheduledActions?: (topic: Topic) => ReactNode;
}>) {
  const [tab, setTab] = useState<Tab>("backlog");
  const [kind, setKind] = useState<TopicKind | undefined>(undefined);

  const counts = useTopicCounts(slug).data;
  const actionItemCount = useActionItems(slug, OPEN_ACTION_ITEMS).data
    ?.totalElements;
  const settledCount = useSettledActionItems(slug).total;
  const countsFit = !useMediaQuery("(max-width: 639px)");
  const tabs = [
    { id: "backlog", label: "Wanted", ...withCount(counts?.proposed) },
    { id: "scheduled", label: "Planned", ...withCount(counts?.scheduled) },
    {
      id: "action-items",
      label: "Action items",
      ...withCount(actionItemCount),
    },
    { id: "past", label: "Past", ...withSum(counts?.done, settledCount) },
  ];

  return (
    <section className="flex flex-col gap-8">
      <PageHeader title="Ideas" />
      <AskForATalk slug={slug} />
      <div className="flex flex-wrap items-center justify-between gap-x-8 gap-y-1">
        <SegmentedControl
          label="Ideas shown"
          hideLabel
          value={tab}
          options={
            countsFit ? tabs : tabs.map(({ id, label }) => ({ id, label }))
          }
          onChange={(next) => setTab(next as Tab)}
        />
        {tab === "backlog" && (
          <BacklogKindFilter kind={kind} onKind={setKind} />
        )}
      </div>

      <BacklogTabContent
        tab={tab}
        slug={slug}
        kind={kind}
        {...(renderTopicActions ? { renderTopicActions } : {})}
        {...(renderScheduledActions ? { renderScheduledActions } : {})}
      />
    </section>
  );
}

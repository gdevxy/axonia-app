import type {
  TopicLink,
  TopicMap,
  TopicNode,
} from "@/features/expertise/domain/expertise";
import {
  type BallGraph,
  ballGraphOf,
} from "@/features/expertise/ui/map/ball-graph";
import { groupsFor } from "@/features/expertise/ui/named-area-grouping";

export function topic(
  canonicalTag: string,
  over: Partial<TopicNode> = {},
): TopicNode {
  return {
    canonicalTag,
    practitionerCount: 2,
    signalCount: 3,
    topHolderShare: 0.5,
    topHolderName: "Ada",
    presentedCount: 1,
    contributedCount: 2,
    offeredCount: 0,
    lastActivityAt: "2026-08-01T00:00:00Z",
    openToQuestionsCount: 0,
    ...over,
  };
}

const LINKS: TopicLink[] = [
  { a: "flink", b: "kafka", weight: 4 },
  { a: "kafka", b: "outbox", weight: 1 },
];

/** Two subjects, one tag in neither, and one tag of each subject known by the same person. */
export const SMALL_MAP: TopicMap = {
  topics: [
    topic("kafka"),
    topic("flink", { practitionerCount: 1, openToQuestionsCount: 1 }),
    topic("outbox"),
    topic("git", { practitionerCount: 0 }),
  ],
  links: LINKS,
  namedAreas: [
    { id: 7, name: "Streaming", tags: ["kafka", "flink"] },
    { id: 8, name: "Architecture", tags: ["outbox"] },
  ],
};

export const smallGraph = (): BallGraph =>
  ballGraphOf(
    SMALL_MAP.topics,
    SMALL_MAP.links,
    groupsFor(SMALL_MAP.topics, SMALL_MAP.links, SMALL_MAP.namedAreas),
  );

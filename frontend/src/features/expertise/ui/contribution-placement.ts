import type {
  MapContribution,
  TopicNode,
} from "@/features/expertise/domain/expertise";
import type { DrawnGroup } from "@/features/expertise/ui/named-area-grouping";

export interface PlacedContribution {
  signalId: number;
  tag: string;
  x: number;
  y: number;
  /** The place of its group in the list, and one past the last for a tag in none. */
  slot: number;
  sourceType: MapContribution["evidence"]["sourceType"];
  userId: string;
  occurredAt: number;
}

/** An even spread over 0 to 1 from a mark's own id, so it is seated the same way on every load. */
export function hash(seed: number): number {
  let h = Math.imul(seed ^ 0x9e3779b9, 0x85ebca6b);
  h ^= h >>> 13;
  h = Math.imul(h, 0xc2b2ae35);
  return ((h ^ (h >>> 16)) >>> 0) / 4294967296;
}

/** Every contribution on a drawn tag, coloured by its group; the stream seats it where its day and band are. */
export function placeContributions(
  contributions: readonly MapContribution[],
  topics: readonly TopicNode[],
  groups: readonly Pick<DrawnGroup, "tags">[],
): PlacedContribution[] {
  const drawn = new Set(topics.map((topic) => topic.canonicalTag));
  const slotOf = new Map(
    groups.flatMap(({ tags }, slot) => tags.map((tag) => [tag, slot] as const)),
  );
  return contributions
    .filter(({ canonicalTag }) => drawn.has(canonicalTag))
    .map((c) => ({
      signalId: c.signalId,
      tag: c.canonicalTag,
      x: 0,
      y: 0,
      slot: slotOf.get(c.canonicalTag) ?? groups.length,
      sourceType: c.evidence.sourceType,
      userId: c.userId,
      occurredAt: Date.parse(c.evidence.occurredAt),
    }));
}

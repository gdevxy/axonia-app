import type { StrandPlace } from "@/components/woven/strand-paint";
import type {
  TopicLink,
  TopicNode,
} from "@/features/expertise/domain/expertise";
import type { NamedArea } from "@/features/expertise/domain/named-area";
import {
  anchorOf,
  detectNeighbourhoods,
  MIN_VOCABULARY,
  type Neighbourhood,
  neighbourhoodNames,
} from "@/features/expertise/ui/topic-neighbourhoods";
import { plural } from "@/lib/plural";

/** A group the map draws: a subject a leader named, or a neighbourhood detection found in what the leader left. */
export type DrawnGroup = Neighbourhood & {
  name: string;
  kind: "named" | "neighbourhood";
  /** The named area's own id; null for a detected group. */
  id: number | null;
  /** Its colour, the same as everywhere else for a named subject; null keeps a detected group quiet beside those. */
  strand: StrandPlace | null;
};

type Uncoloured = Omit<DrawnGroup, "strand">;

function drawnNamedAreas(
  drawn: ReadonlySet<string>,
  links: TopicLink[],
  namedAreas: NamedArea[],
): DrawnGroup[] {
  return namedAreas.flatMap((namedArea, index) => {
    const tags = namedArea.tags.filter((tag) => drawn.has(tag));
    if (tags.length === 0) return [];
    const anchor = anchorOf(tags, links);
    const strand = { index, count: namedAreas.length };
    const { id, name } = namedArea;
    return [{ id, tags, anchor, name, kind: "named", strand }];
  });
}

function asDetected(neighbourhood: Neighbourhood): Uncoloured {
  return {
    ...neighbourhood,
    name: neighbourhoodNames(neighbourhood).list,
    kind: "neighbourhood",
    id: null,
  };
}

/**
 * The vocabulary floor is the community's, not the remainder's: a community big enough to be grouped still has what
 * a leader left grouped, however little that is, or naming its largest neighbourhood would dissolve every other one.
 */
function detectedIn(
  topics: TopicNode[],
  links: TopicLink[],
  taken: ReadonlySet<string>,
): Uncoloured[] {
  if (topics.length < MIN_VOCABULARY) return [];
  const rest = topics.filter((t) => !taken.has(t.canonicalTag));
  const restLinks = links.filter((l) => !taken.has(l.a) && !taken.has(l.b));
  return detectNeighbourhoods(rest, restLinks, 0).map(asDetected);
}

/**
 * The named subjects in their own order, even at one tag, then what detection finds in the remainder. It reads only the
 * links inside that remainder: one into a subject would otherwise pull it under a label no group of it carries.
 */
export function groupsFor(
  topics: TopicNode[],
  links: TopicLink[],
  namedAreas: NamedArea[],
): DrawnGroup[] {
  const named = drawnNamedAreas(
    new Set(topics.map((t) => t.canonicalTag)),
    links,
    namedAreas,
  );
  const taken = new Set(named.flatMap((group) => group.tags));
  const detected = detectedIn(topics, links, taken);
  return [
    ...named,
    ...detected.map((group, index) => ({
      ...group,
      strand: named.length > 0 ? null : { index, count: detected.length },
    })),
  ];
}

/** A named area is called what the leader typed, as typed: an uppercased name is no longer the one they chose. */
export function groupNames(group: Uncoloured): {
  short: string;
  list: string;
  accessible: string;
} {
  if (group.kind === "neighbourhood") return neighbourhoodNames(group);
  return {
    short: group.name,
    list: group.name,
    accessible: `${group.name}, subject with ${plural(group.tags.length, "tag")}`,
  };
}

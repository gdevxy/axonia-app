import type { StrandPlace } from "@/components/woven/strand-paint";
import type {
  TopicLink,
  TopicNode,
} from "@/features/expertise/domain/expertise";
import type { DrawnGroup } from "@/features/expertise/ui/named-area-grouping";

export interface Knot {
  readonly id: string;
  readonly name: string;
  readonly kind: "subject" | "tag";
  /** The group that holds it; null for a tag in none. */
  readonly group: number | null;
  readonly strand: StrandPlace | null;
  /** Tags in a subject, or people who practise a tag. */
  readonly count: number;
  readonly takesQuestions: boolean;
  readonly practised: boolean;
}

/** Two knots held together, by as many fibres as they share. */
interface Tie {
  readonly from: number;
  readonly to: number;
  readonly fibres: number;
}

export interface BallGraph {
  readonly knots: readonly Knot[];
  readonly ties: readonly Tie[];
}

const MOST_LINKS = 900;
const MOST_FIBRES = 5000;
const FEWEST = 2;
const HELD_BY = 9;
const LINKED_BY = { least: 4, most: 9 } as const;

export const tagKnot = (tag: string) => `tag:${tag}`;
export const subjectKnot = (name: string) => `subject:${name}`;

/** Every subject a leader named and every tag, tied by what they share. */
export function ballGraphOf(
  topics: readonly TopicNode[],
  links: readonly TopicLink[],
  groups: readonly DrawnGroup[],
): BallGraph {
  const knots = [
    ...groups.flatMap(subjectOf),
    ...topics.map((topic) => tagOf(topic, groups)),
  ];
  const placeOf = new Map(knots.map((knot, place) => [knot.id, place]));
  const strongest = [...links]
    .sort((a, b) => b.weight - a.weight)
    .slice(0, MOST_LINKS);
  const ties = [
    ...knots.flatMap((knot, place) => heldBy(knot, place, groups, placeOf)),
    ...betweenSubjects(knots, strongest, placeOf),
    ...strongest.flatMap(({ a, b, weight }) => {
      const from = placeOf.get(tagKnot(a));
      const to = placeOf.get(tagKnot(b));
      return from === undefined || to === undefined
        ? []
        : [{ from, to, fibres: fibresFor(weight) }];
    }),
  ];
  return { knots, ties: withinBudget(ties) };
}

function subjectOf(group: DrawnGroup, place: number): Knot[] {
  if (group.kind !== "named") return [];
  return [
    {
      id: subjectKnot(group.name),
      name: group.name,
      kind: "subject",
      group: place,
      strand: group.strand,
      count: group.tags.length,
      takesQuestions: false,
      practised: true,
    },
  ];
}

function tagOf(topic: TopicNode, groups: readonly DrawnGroup[]): Knot {
  const place = groups.findIndex(({ tags }) =>
    tags.includes(topic.canonicalTag),
  );
  return {
    id: tagKnot(topic.canonicalTag),
    name: topic.canonicalTag,
    kind: "tag",
    group: place === -1 ? null : place,
    strand: groups[place]?.strand ?? null,
    count: topic.practitionerCount,
    takesQuestions: topic.openToQuestionsCount > 0,
    practised: topic.practitionerCount > 0,
  };
}

function heldBy(
  knot: Knot,
  place: number,
  groups: readonly DrawnGroup[],
  placeOf: ReadonlyMap<string, number>,
): Tie[] {
  if (knot.kind === "subject" || knot.group === null) return [];
  const holder = placeOf.get(subjectKnot(groups[knot.group]!.name));
  return holder === undefined
    ? []
    : [{ from: holder, to: place, fibres: HELD_BY }];
}

/** Two subjects are tied when their tags are, by the people of all those links together. */
function betweenSubjects(
  knots: readonly Knot[],
  links: readonly TopicLink[],
  placeOf: ReadonlyMap<string, number>,
): Tie[] {
  const subjectPlace = new Map(
    knots.flatMap((knot, place) =>
      knot.kind === "subject" ? [[knot.group, place] as const] : [],
    ),
  );
  const holderOf = (tag: string) =>
    subjectPlace.get(knots[placeOf.get(tagKnot(tag)) ?? -1]?.group ?? null);
  const shared = new Map<
    string,
    { from: number; to: number; weight: number }
  >();
  for (const { a, b, weight } of links) {
    const one = holderOf(a);
    const other = holderOf(b);
    if (one === undefined || other === undefined || one === other) continue;
    const from = Math.min(one, other);
    const to = Math.max(one, other);
    const known = shared.get(`${from}:${to}`)?.weight ?? 0;
    shared.set(`${from}:${to}`, { from, to, weight: known + weight });
  }
  return [...shared.values()].map(({ from, to, weight }) => ({
    from,
    to,
    fibres: fibresFor(weight),
  }));
}

const fibresFor = (weight: number) =>
  Math.min(LINKED_BY.most, LINKED_BY.least + Math.round(Math.sqrt(weight)));

function withinBudget(ties: readonly Tie[]): Tie[] {
  const wanted = ties.reduce((sum, { fibres }) => sum + fibres, 0);
  const share = Math.min(1, MOST_FIBRES / wanted);
  return ties.map((tie) => ({
    ...tie,
    fibres: Math.max(FEWEST, Math.round(tie.fibres * share)),
  }));
}

/** A knot and everything one tie away from it. */
export function around({ ties }: BallGraph, place: number): Set<number> {
  return new Set([
    place,
    ...ties.flatMap(({ from, to }) => {
      if (from === place) return [to];
      return to === place ? [from] : [];
    }),
  ]);
}

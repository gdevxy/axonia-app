import {
  type BallGraph,
  subjectKnot,
  tagKnot,
} from "@/features/expertise/ui/map/ball-graph";
import type { Attention } from "@/features/expertise/ui/map/ball-light";
import type { DrawnGroup } from "@/features/expertise/ui/named-area-grouping";

/** The knot a group is reached by: its own, or for a detected group the tag it lies around. */
export function knotOf(group: DrawnGroup): string {
  return group.kind === "named"
    ? subjectKnot(group.name)
    : tagKnot(group.anchor);
}

/** The tags a chosen knot stands for, which is all of a subject's. */
export function tagsOf(
  chosen: string | null,
  groups: readonly DrawnGroup[],
): readonly string[] {
  if (chosen === null) return [];
  const group = groups.find(
    ({ kind, name }) => kind === "named" && subjectKnot(name) === chosen,
  );
  return group?.tags ?? [chosen.slice(tagKnot("").length)];
}

/** A subject lights with its tags, so a set of tags never leaves the knot that holds them dark. */
export function attentionTo(
  graph: BallGraph,
  tags: ReadonlySet<string> | null,
): Attention {
  if (tags === null) return { on: "everything" };
  const lit = new Set<number>();
  const groups = new Set<number | null>();
  graph.knots.forEach(({ kind, name, group }, place) => {
    if (kind !== "tag" || !tags.has(name)) return;
    lit.add(place);
    if (group !== null) groups.add(group);
  });
  graph.knots.forEach(({ kind, group }, place) => {
    if (kind === "subject" && groups.has(group)) lit.add(place);
  });
  return { on: "set", places: lit };
}

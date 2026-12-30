import {
  type GuildStrands,
  REST_KEY,
  type Strand,
} from "@/features/strands/domain/strands";
import { normalizeTag } from "@/lib/normalize-tag";

/** Where one subject has its own page. */
export function subjectPath(slug: string, key: string): string {
  return `/communities/${slug}/expertise/subjects/${encodeURIComponent(key)}`;
}

type Subjects = Pick<GuildStrands, "strands" | "matching">;

/** The canonical tags of the subject at this place; none for what matches no subject. */
export function tagsOfStrand(
  { strands, matching }: Subjects,
  index: number,
): readonly string[] {
  const strand = strands[index];
  return strand === undefined || strand.key === REST_KEY
    ? []
    : (matching.subjects[index] ?? []);
}

/** The place among the strands of every canonical tag that has one. */
export function strandByTag(guild: Subjects): ReadonlyMap<string, number> {
  return new Map(
    guild.strands.flatMap((_, index) =>
      tagsOfStrand(guild, index).map((tag) => [tag, index] as const),
    ),
  );
}

function mostOf(subjects: readonly number[]): number | null {
  const counts = new Map<number, number>();
  for (const subject of subjects)
    counts.set(subject, (counts.get(subject) ?? 0) + 1);
  const [best] = [...counts].sort(
    ([a, countOfA], [b, countOfB]) => countOfB - countOfA || a - b,
  );
  return best?.[0] ?? null;
}

/**
 * Ties whatever carries tags to one strand, by the rule the server threads talks with: merged spellings count as the
 * tag they stand for, and the subject most of the tags belong to wins, the first of them on a tie.
 */
export function strandMatcher(
  guild: Subjects,
): (tags: readonly string[]) => number | null {
  const canonicals = new Map(Object.entries(guild.matching.aliases));
  const subjectOf = new Map(
    guild.matching.subjects.flatMap((tags, index) =>
      tags.map((tag) => [tag, index] as const),
    ),
  );
  const drawn = namedSubjectCount(guild.strands);
  return (tags) => {
    const distinct = new Set(
      tags.map(normalizeTag).map((tag) => canonicals.get(tag) ?? tag),
    );
    const best = mostOf(
      [...distinct].flatMap((tag) => subjectOf.get(tag) ?? []),
    );
    return best === null || best >= drawn ? null : best;
  };
}

/** How many subjects have a name of their own. */
export function namedSubjectCount(strands: readonly Strand[]): number {
  return strands.filter((strand) => strand.key !== REST_KEY).length;
}

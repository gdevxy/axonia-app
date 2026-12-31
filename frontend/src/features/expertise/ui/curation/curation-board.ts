import type { ExpertiseArea } from "@/features/expertise/domain/expertise";
import type { NamedArea } from "@/features/expertise/domain/named-area";

export interface BoardTag {
  readonly name: string;
  /** The names merged into it. */
  readonly aliases: readonly string[];
  readonly people: number;
}

export interface BoardSubject {
  readonly area: NamedArea;
  readonly tags: readonly BoardTag[];
}

const isMerged = ({ aliases }: BoardTag) => aliases.length > 0;

/** Every tag of a community once: in the subject that holds it, or among those in none. */
export interface Board {
  readonly subjects: readonly BoardSubject[];
  readonly loose: readonly BoardTag[];
}

function boardTag({
  canonicalTag,
  variants,
  peopleCount,
}: ExpertiseArea): BoardTag {
  return {
    name: canonicalTag,
    aliases: variants.filter((variant) => variant !== canonicalTag),
    people: peopleCount,
  };
}

export function boardOf(
  vocabulary: readonly ExpertiseArea[],
  namedAreas: readonly NamedArea[],
): Board {
  const known = new Map(
    vocabulary.map((area) => [area.canonicalTag, boardTag(area)]),
  );
  const held = new Set(namedAreas.flatMap((area) => area.tags));
  return {
    subjects: namedAreas.map((area) => ({
      area,
      tags: area.tags.map(
        (name) => known.get(name) ?? { name, aliases: [], people: 0 },
      ),
    })),
    loose: [...known.values()].filter((tag) => !held.has(tag.name)),
  };
}

export function tagsOnBoard({ subjects, loose }: Board): BoardTag[] {
  return [...subjects.flatMap((subject) => subject.tags), ...loose];
}

/** The tags that stand for other names as well. */
export function mergedNames(board: Board | null): ReadonlySet<string> {
  const tags = board === null ? [] : tagsOnBoard(board);
  return new Set(tags.filter(isMerged).map(({ name }) => name));
}

/** The subject a tag stands in; null for one in none. */
export function subjectOf(board: Board, name: string): number | null {
  const holder = board.subjects.find(({ tags }) =>
    tags.some((tag) => tag.name === name),
  );
  return holder?.area.id ?? null;
}

/** A tag that already stands for others can take more in, but goes into no other before it is split. */
export function canMergeInto(into: string, tags: readonly BoardTag[]): boolean {
  return !tags.some((tag) => tag.name !== into && isMerged(tag));
}

/** The names a merge could keep, the one most people can be asked about first. */
export function mergeNames(tags: readonly BoardTag[]): string[] {
  return tags
    .filter(({ name }) => canMergeInto(name, tags))
    .sort((a, b) => b.people - a.people)
    .map(({ name }) => name);
}

/** What somebody looks for is part of the tag's own name or of one merged into it. */
export function isFound({ name, aliases }: BoardTag, term: string): boolean {
  const wanted = term.trim().toLowerCase();
  return [name, ...aliases].some((each) => each.toLowerCase().includes(wanted));
}

const counted = (names: readonly string[]) =>
  names.length === 1 ? names[0] : `${names.length} tags`;

/** What is picked, in words; null for nothing. */
export function pickedWords(names: readonly string[]): string | null {
  return names.length === 0 ? null : `${counted(names)} picked`;
}

/** Where tags just went, in words. */
export function movedWords(
  { subjects }: Board,
  names: readonly string[],
  subject: number | null,
): string {
  const place =
    subjects.find(({ area }) => area.id === subject)?.area.name ?? "no subject";
  return `${counted(names)} ${names.length === 1 ? "is" : "are"} in ${place}`;
}

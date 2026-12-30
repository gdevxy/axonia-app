import type { MapContributions } from "@/features/expertise/domain/expertise";
import type { GuildStrands } from "@/features/strands/domain/strands";
import { subjectPath } from "@/features/strands/domain/subjects";

export interface Hit {
  readonly id: string;
  readonly title: string;
  readonly detail: string;
  readonly to: string;
  readonly strand: { readonly index: number; readonly count: number } | null;
}

export interface HitGroup {
  readonly title: "Subjects" | "Talks" | "Library" | "People";
  readonly hits: readonly Hit[];
}

/** Shorter text matches nearly everything, so nothing is searched before it. */
export const SHORTEST_TEXT = 2;
const PER_GROUP = 6;

function folded(text: string): string {
  return text
    .toLowerCase()
    .normalize("NFD")
    .replace(/\p{Diacritic}/gu, "");
}

/** Whether every typed word stands somewhere in one of the texts. */
export function matches(
  text: string,
  within: ReadonlyArray<string | null>,
): boolean {
  const all = folded(within.filter((part) => part !== null).join(" "));
  return folded(text)
    .split(/\s+/)
    .every((word) => all.includes(word));
}

function whoKnowsPath(slug: string, tag: string): string {
  const search = new URLSearchParams({ view: "search", term: tag });
  return `/communities/${slug}/expertise?${search.toString()}`;
}

/** The strands first, then the tags that are no subject of their own. */
export function subjectHits(
  slug: string,
  text: string,
  guild: GuildStrands | undefined,
  tags: readonly string[],
): Hit[] {
  const strands = guild?.strands ?? [];
  const named = strands.flatMap((strand, index) =>
    matches(text, [strand.name])
      ? [
          {
            id: `subject-${strand.key}`,
            title: strand.name,
            detail: "Subject",
            to: subjectPath(slug, strand.key),
            strand: { index, count: strands.length },
          },
        ]
      : [],
  );
  const taken = new Set(strands.map((strand) => folded(strand.name)));
  const loose = tags
    .filter((tag) => !taken.has(folded(tag)) && matches(text, [tag]))
    .map((tag) => ({
      id: `tag-${tag}`,
      title: tag,
      detail: "Who knows about it",
      to: whoKnowsPath(slug, tag),
      strand: null,
    }));
  return [...named, ...loose].slice(0, PER_GROUP);
}

const dayOf = (iso: string) =>
  new Date(iso).toLocaleDateString("en-GB", {
    day: "numeric",
    month: "long",
    year: "numeric",
  });

interface Talk {
  readonly title: string;
  readonly at: string;
  readonly sessionId: number;
  readonly speakers: Set<string>;
  readonly tags: Set<string>;
}

function talksOf({ items, people }: MapContributions): Map<number, Talk> {
  const names = new Map(people.map((p) => [p.userId, p.displayName]));
  const talks = new Map<number, Talk>();
  for (const { evidence, userId, canonicalTag } of items) {
    const { sourceType, sourceId, sessionId, label, occurredAt } = evidence;
    if (sourceType !== "SLOT" || sessionId === null || label === null) continue;
    const talk = talks.get(sourceId) ?? {
      title: label,
      at: occurredAt,
      sessionId,
      speakers: new Set<string>(),
      tags: new Set<string>(),
    };
    const name = names.get(userId);
    if (name !== undefined) talk.speakers.add(name);
    talk.tags.add(canonicalTag);
    talks.set(sourceId, talk);
  }
  return talks;
}

/** Talks by title, speaker or tag, newest first, then sessions found by their own title. */
export function talkHits(
  slug: string,
  text: string,
  contributions: MapContributions,
  guild: GuildStrands | undefined,
): Hit[] {
  const path = (id: number) => `/communities/${slug}/sessions/${id}`;
  const talks = [...talksOf(contributions)]
    .filter(([, talk]) =>
      matches(text, [talk.title, ...talk.speakers, ...talk.tags]),
    )
    .sort(([, a], [, b]) => b.at.localeCompare(a.at))
    .map(([id, talk]) => ({
      id: `talk-${id}`,
      title: talk.title,
      detail: [dayOf(talk.at), ...talk.speakers].join(", "),
      to: path(talk.sessionId),
      strand: null,
    }));
  const covered = new Set(talks.map(({ to }) => to));
  const sessions = (guild?.sessions ?? [])
    .filter(({ id, title }) => !covered.has(path(id)) && matches(text, [title]))
    .reverse()
    .map((session) => ({
      id: `session-${session.id}`,
      title: session.title ?? "",
      detail: `Session, ${dayOf(session.at)}`,
      to: path(session.id),
      strand: null,
    }));
  return [...talks, ...sessions].slice(0, PER_GROUP);
}

/** People by name; whoever contributed leads to what they know, everybody else to the members. */
export function personHits(
  slug: string,
  found: ReadonlyArray<{ userId: string; displayName: string }>,
  { items }: MapContributions,
): Hit[] {
  return found.slice(0, PER_GROUP).map(({ userId, displayName }) => {
    const known = [
      ...new Set(
        items
          .filter((item) => item.userId === userId)
          .map((item) => item.canonicalTag),
      ),
    ];
    const [first] = known;
    return {
      id: `person-${userId}`,
      title: displayName,
      detail:
        first === undefined
          ? "Member"
          : `Knows ${known.slice(0, 3).join(", ")}`,
      to:
        first === undefined
          ? `/communities/${slug}/people`
          : whoKnowsPath(slug, first),
      strand: null,
    };
  });
}

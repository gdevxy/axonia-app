import type {
  MapContribution,
  MapContributions,
  MapPerson,
  OpenArea,
} from "@/features/expertise/domain/expertise";
import type { ThreadedSession } from "@/features/strands/domain/strands";
import { yearInZone } from "@/lib/day-in-zone";

interface SubjectTalk {
  readonly id: number;
  readonly title: string;
  readonly speakers: readonly string[];
}

export interface SubjectSession {
  readonly id: number;
  readonly column: number;
  readonly title: string | null;
  readonly at: string;
  readonly zone: string | null;
  readonly state: ThreadedSession["state"];
  /** How many talks of the session ran through the subject. */
  readonly count: number;
  /** The ones that may be named; a hidden contribution leaves the list shorter than the count. */
  readonly talks: readonly SubjectTalk[];
}

export interface SubjectYear {
  readonly year: string;
  readonly sessions: readonly SubjectSession[];
}

export interface SubjectResource {
  readonly id: number;
  readonly title: string;
  readonly type: string | null;
  readonly contributor: string | null;
}

export interface SubjectPerson {
  readonly userId: string;
  readonly name: string;
  readonly avatarUrl: string | null;
  readonly talks: number;
  /** The tag that finds this person in the search. */
  readonly tag: string;
  readonly takesQuestions: boolean;
}

export const NO_CONTRIBUTIONS: MapContributions = {
  people: [],
  items: [],
  truncated: false,
};

/** What was contributed under any of these tags. */
export function contributionsOn(
  tags: readonly string[],
  { items }: MapContributions,
): MapContribution[] {
  const wanted = new Set(tags);
  return items.filter((item) => wanted.has(item.canonicalTag));
}

function namesOf(people: readonly MapPerson[]): ReadonlyMap<string, string> {
  return new Map(people.map((person) => [person.userId, person.displayName]));
}

/** A contribution counts once, however many of the tags or people it carries. */
function bySource(
  items: readonly MapContribution[],
  sourceType: "SLOT" | "ARTIFACT",
): MapContribution[][] {
  const groups = new Map<number, MapContribution[]>();
  for (const item of items) {
    if (item.evidence.sourceType !== sourceType) continue;
    const { sourceId } = item.evidence;
    groups.set(sourceId, [...(groups.get(sourceId) ?? []), item]);
  }
  return [...groups.values()];
}

function distinct(values: ReadonlyArray<string | undefined>): string[] {
  return [
    ...new Set(values.filter((value): value is string => value !== undefined)),
  ];
}

function talksBySession(
  items: readonly MapContribution[],
  people: readonly MapPerson[],
): ReadonlyMap<number, SubjectTalk[]> {
  const names = namesOf(people);
  const sessions = new Map<number, SubjectTalk[]>();
  for (const group of bySource(items, "SLOT")) {
    const evidence = group[0]?.evidence;
    if (evidence === undefined) continue;
    const { sessionId, label, sourceId } = evidence;
    if (sessionId === null || label === null || label === "") continue;
    const speakers = distinct(group.map(({ userId }) => names.get(userId)));
    sessions.set(sessionId, [
      ...(sessions.get(sessionId) ?? []),
      { id: sourceId, title: label, speakers },
    ]);
  }
  return sessions;
}

/** The sessions one strand ran through, newest first and grouped by year. */
export function sessionsByYear(
  strand: number,
  sessions: readonly ThreadedSession[],
  items: readonly MapContribution[],
  people: readonly MapPerson[],
): SubjectYear[] {
  const talks = talksBySession(items, people);
  const years = new Map<string, SubjectSession[]>();
  sessions
    .map((session, column) => ({
      id: session.id,
      column,
      title: session.title,
      at: session.at,
      zone: session.seriesTimeZone,
      state: session.state,
      count: session.talks.find((run) => run.strand === strand)?.count ?? 0,
      talks: talks.get(session.id) ?? [],
    }))
    .filter(({ count }) => count > 0)
    .reverse()
    .forEach((session) => {
      const year = String(yearInZone(session.at, session.zone));
      years.set(year, [...(years.get(year) ?? []), session]);
    });
  return [...years].map(([year, held]) => ({ year, sessions: held }));
}

/** What was captured about the subject, newest first. */
export function resourcesOn(
  items: readonly MapContribution[],
  people: readonly MapPerson[],
): SubjectResource[] {
  const names = namesOf(people);
  return bySource(items, "ARTIFACT")
    .flatMap((group) => group.slice(0, 1))
    .sort((a, b) => b.evidence.occurredAt.localeCompare(a.evidence.occurredAt))
    .flatMap(({ evidence, userId }) =>
      evidence.label === null || evidence.label === ""
        ? []
        : [
            {
              id: evidence.sourceId,
              title: evidence.label,
              type: evidence.typeLabel,
              contributor: names.get(userId) ?? null,
            },
          ],
    );
}

/** Who spoke about the subject or takes questions on it, by name: this ranks nobody. */
export function peopleOn(
  tags: readonly string[],
  items: readonly MapContribution[],
  people: readonly MapPerson[],
  openAreas: readonly OpenArea[],
): SubjectPerson[] {
  const wanted = new Set(tags);
  const found = new Map<string, SubjectPerson>();
  const open = openAreas.filter((area) => wanted.has(area.canonicalTag));
  for (const area of open) {
    for (const { userId, displayName, avatarUrl } of area.people) {
      found.set(userId, {
        userId,
        name: displayName ?? userId,
        avatarUrl,
        talks: 0,
        tag: area.canonicalTag,
        takesQuestions: true,
      });
    }
  }
  for (const person of people) {
    const slots = items.filter(
      ({ userId, evidence }) =>
        userId === person.userId && evidence.sourceType === "SLOT",
    );
    const [first] = slots;
    if (first === undefined) continue;
    const known = found.get(person.userId);
    found.set(person.userId, {
      userId: person.userId,
      name: person.displayName,
      avatarUrl: person.avatarUrl,
      talks: new Set(slots.map(({ evidence }) => evidence.sourceId)).size,
      tag: known?.tag ?? first.canonicalTag,
      takesQuestions: known !== undefined,
    });
  }
  return [...found.values()].sort((a, b) => a.name.localeCompare(b.name));
}

import type {
  CommunityRole,
  Membership,
} from "@/features/community/domain/membership";
import type {
  MapContributions,
  OpenArea,
} from "@/features/expertise/domain/expertise";
import {
  DELETED_MEMBER,
  type MemberStatus,
  type User,
} from "@/features/identity/domain/user";
import type { Strand } from "@/features/strands/domain/strands";
import { normalizeTag } from "@/lib/normalize-tag";

export interface GuildPerson {
  readonly userId: string;
  readonly name: string;
  readonly avatarUrl: string | null;
  readonly status: MemberStatus;
  readonly unit: string;
  readonly role: CommunityRole;
  readonly joinedAt: string;
  /** The strands of the subjects this person gave a talk on, in the guild's own order. */
  readonly subjects: readonly number[];
  /** The areas this person takes questions on. */
  readonly openOn: readonly string[];
}

export type PeopleSegment = "everyone" | "open" | "new";

/** Which strands each person spoke on. A tag outside every subject names nothing and is left out. */
export function subjectsByPerson(
  { items }: MapContributions,
  strandOf: ReadonlyMap<string, number>,
): ReadonlyMap<string, readonly number[]> {
  const found = new Map<string, Set<number>>();
  for (const { userId, canonicalTag, evidence } of items) {
    const strand = strandOf.get(normalizeTag(canonicalTag));
    if (evidence.sourceType !== "SLOT" || strand === undefined) continue;
    found.set(userId, (found.get(userId) ?? new Set()).add(strand));
  }
  return new Map(
    [...found].map(([userId, strands]) => [
      userId,
      [...strands].sort((a, b) => a - b),
    ]),
  );
}

function openAreasByPerson(
  areas: readonly OpenArea[],
): ReadonlyMap<string, readonly string[]> {
  const found = new Map<string, string[]>();
  for (const { canonicalTag, people } of areas) {
    for (const { userId } of people) {
      found.set(userId, [...(found.get(userId) ?? []), canonicalTag]);
    }
  }
  return found;
}

function identityOf(
  user: User | undefined,
): Pick<GuildPerson, "name" | "avatarUrl" | "status" | "unit"> {
  if (user === undefined)
    return {
      name: DELETED_MEMBER,
      avatarUrl: null,
      status: "ERASED",
      unit: "",
    };
  return {
    name: user.displayName,
    avatarUrl: user.avatarUrl ?? null,
    status: user.memberStatus,
    unit: [user.team, user.department].filter(Boolean).join(", "),
  };
}

/** The roster with everything known about each person, in the order the roster came. */
export function guildPeople(
  members: readonly Membership[],
  users: Readonly<Record<string, User>>,
  subjects: ReadonlyMap<string, readonly number[]>,
  areas: readonly OpenArea[],
): GuildPerson[] {
  const openOn = openAreasByPerson(areas);
  return members.map(({ userId, role, joinedAt }) => {
    return {
      userId,
      ...identityOf(users[userId]),
      role,
      joinedAt,
      subjects: subjects.get(userId) ?? [],
      openOn: openOn.get(userId) ?? [],
    };
  });
}

/** Whoever joined since `from`, newest first. */
export function newFaces(
  people: readonly GuildPerson[],
  from: string,
): GuildPerson[] {
  return people
    .filter(({ joinedAt }) => Date.parse(joinedAt) >= Date.parse(from))
    .sort((a, b) => Date.parse(b.joinedAt) - Date.parse(a.joinedAt));
}

/** Everyone whose name, team, subjects or open areas hold every typed word. */
export function searchPeople(
  people: readonly GuildPerson[],
  query: string,
  subjectNames: readonly string[],
): GuildPerson[] {
  const words = query.toLowerCase().split(/\s+/).filter(Boolean);
  if (words.length === 0) return [...people];
  return people.filter(({ name, unit, subjects, openOn }) => {
    const text = [
      name,
      unit,
      ...subjects.map((strand) => subjectNames[strand] ?? ""),
      ...openOn,
    ]
      .join(" ")
      .toLowerCase();
    return words.every((word) => text.includes(word));
  });
}

export interface SpokenSubject {
  /** Its place among all the community's subjects. */
  readonly index: number;
  readonly strand: Strand;
  readonly people: number;
}

/** The subjects somebody here gave a talk on, with how many did, in the community's own order. */
export function spokenSubjects(
  people: readonly GuildPerson[],
  strands: readonly Strand[],
): SpokenSubject[] {
  return strands.flatMap((strand, index) => {
    const spoke = people.filter(({ subjects }) => subjects.includes(index));
    return spoke.length === 0 ? [] : [{ index, strand, people: spoke.length }];
  });
}

export interface LetterGroup {
  readonly letter: string;
  readonly people: readonly GuildPerson[];
}

/** The people under the first letter of their name, in the order they came. */
export function byLetter(people: readonly GuildPerson[]): LetterGroup[] {
  const groups = new Map<string, GuildPerson[]>();
  for (const person of people) {
    const [first = ""] = person.name.normalize("NFD").toUpperCase();
    const letter = /\p{L}/u.test(first) ? first : "#";
    groups.set(letter, [...(groups.get(letter) ?? []), person]);
  }
  return [...groups].map(([letter, held]) => ({ letter, people: held }));
}

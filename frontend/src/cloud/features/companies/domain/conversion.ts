import { z } from "zod";

/** Somebody who would come along into the company. */
const candidateSchema = z.object({
  userId: z.string(),
  displayName: z.string(),
  avatarUrl: z.string().nullable(),
  joinedAt: z.string(),
  owner: z.boolean(),
});
export type Candidate = z.infer<typeof candidateSchema>;

/** A community on the verge of becoming a company; its members stand newest first. */
export const conversionSchema = z.object({
  communityName: z.string(),
  visibility: z.enum(["PUBLIC", "PRIVATE"]),
  members: candidateSchema.array(),
});
export type Conversion = z.infer<typeof conversionSchema>;

export const changedMembersSchema = conversionSchema.pick({ members: true });

export type ConvertInput = Readonly<{
  companyName: string;
  seen: readonly string[];
  removed: readonly string[];
}>;

/** The members are not those the Owner saw, so nothing was converted. */
export class MembersChangedError extends Error {
  readonly members: readonly Candidate[];

  constructor(members: readonly Candidate[]) {
    super("The members changed.");
    this.name = "MembersChangedError";
    this.members = members;
  }
}

/** The answer got lost, and so did the look at what became of the community. */
export class OutcomeUnknownError extends Error {
  constructor() {
    super("The outcome of the conversion is unknown.");
    this.name = "OutcomeUnknownError";
  }
}

/** Another organization is open by now, and its state says nothing about this one. */
export class OtherOrganizationError extends OutcomeUnknownError {
  constructor() {
    super();
    this.name = "OtherOrganizationError";
  }
}

const noticeSchema = z.object({
  communityName: z.string(),
  companyName: z.string(),
});
export type CompanyNotice = z.infer<typeof noticeSchema>;
export const heldNoticeSchema = z.object({ notice: noticeSchema.nullable() });

/** Who comes along, as the Owner sees and marks it. */
export type Roster = Readonly<{
  members: readonly Candidate[];
  marked: ReadonlySet<string>;
  /** Everybody who was there when the page was opened. */
  known: ReadonlySet<string>;
  /** Everybody the list before this one showed. */
  shownBefore: ReadonlySet<string>;
}>;

const idsOf = (members: readonly Candidate[]) =>
  new Set(members.map(({ userId }) => userId));

export function rosterOf(members: readonly Candidate[]): Roster {
  const known = idsOf(members);
  return { members, marked: new Set(), known, shownBefore: known };
}

export function withMarkToggled(roster: Roster, userId: string): Roster {
  const marked = new Set(roster.marked);
  if (!marked.delete(userId)) marked.add(userId);
  return { ...roster, marked };
}

export function withChangedMembers(
  roster: Roster,
  members: readonly Candidate[],
): Roster {
  return { ...roster, members, shownBefore: idsOf(roster.members) };
}

export function isNew({ known }: Roster, userId: string): boolean {
  return !known.has(userId);
}

/** Who was not in the list before this one. */
export function arrivedLast({ members, shownBefore }: Roster): Candidate[] {
  return members.filter(({ userId }) => !shownBefore.has(userId));
}

export function removedFrom({ members, marked }: Roster): string[] {
  return members
    .map(({ userId }) => userId)
    .filter((userId) => marked.has(userId));
}

export function requestOf(roster: Roster): Omit<ConvertInput, "companyName"> {
  return {
    seen: roster.members.map(({ userId }) => userId),
    removed: removedFrom(roster),
  };
}

export function matching(
  members: readonly Candidate[],
  query: string,
): Candidate[] {
  const needle = query.trim().toLowerCase();
  return members.filter(({ displayName }) =>
    displayName.toLowerCase().includes(needle),
  );
}

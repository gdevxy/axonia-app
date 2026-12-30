import { type CollisionDetection, pointerWithin } from "@dnd-kit/core";

const TAG = "tag:";
const SUBJECT = "subject:";

/** The place of the tags that are in no subject. */
export const NO_SUBJECT = `${SUBJECT}none`;

export const tagDropId = (name: string) => `${TAG}${name}`;
export const subjectDropId = (id: number) => `${SUBJECT}${id}`;

export type Drop =
  | { readonly kind: "merge"; readonly into: string }
  /** Into a subject, or into none. */
  | { readonly kind: "put"; readonly subject: number | null };

/** What letting go over a place means; null over nothing. */
export function dropOn(overId: string | null): Drop | null {
  if (overId === null) return null;
  if (overId.startsWith(TAG))
    return { kind: "merge", into: overId.slice(TAG.length) };
  return {
    kind: "put",
    subject:
      overId === NO_SUBJECT ? null : Number(overId.slice(SUBJECT.length)),
  };
}

/** A tag lies inside its subject, so a pointer over both means the tag; over the dragged tag itself, the subject. */
export const tagBeforeSubject: CollisionDetection = (args) => {
  const under = pointerWithin(args).filter(({ id }) => id !== args.active.id);
  const tags = under.filter(({ id }) => String(id).startsWith(TAG));
  return tags.length > 0 ? tags : under;
};

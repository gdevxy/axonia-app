import { z } from "zod";

const inviteLinkSchema = z.object({ code: z.string(), expiresAt: z.string() });
export type InviteLink = z.infer<typeof inviteLinkSchema>;

export const heldLinkSchema = z.object({ link: inviteLinkSchema.nullable() });
export const madeLinkSchema = z.object({ link: inviteLinkSchema });

/** How long a new link lasts. */
const LINK_DAYS = 7;
const DAY_MS = 24 * 60 * 60 * 1000;

/** The days a link still works, the running one included; those of a new link when there is none. */
export function daysLeft(link: InviteLink | null, now: Date): number {
  if (link === null) return LINK_DAYS;
  const left = new Date(link.expiresAt).getTime() - now.getTime();
  return Math.min(LINK_DAYS, Math.ceil(left / DAY_MS));
}

/** The link while it still works. */
export function liveLink(
  link: InviteLink | null | undefined,
  now: Date,
): InviteLink | null {
  if (link === null || link === undefined) return null;
  return daysLeft(link, now) > 0 ? link : null;
}

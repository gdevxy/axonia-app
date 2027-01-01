import { plural } from "@/lib/plural";

import { daysLeft, type InviteLink } from "../domain/invite-link";

export function linkTerms(link: InviteLink | null, now: Date): string {
  return `Anyone with the link can join. Expires in ${plural(daysLeft(link, now), "day")}.`;
}

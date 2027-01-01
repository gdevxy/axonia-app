import { ApiError } from "@/lib/api-client";

import type { InvitePreview } from "../domain/invite";
import { joinErrorMessage } from "./join-refusal";

export const DEAD_LINK = "This invite link is invalid or has expired.";

/** What the link leads into, in one word. */
export function placeOf({ kind }: InvitePreview): string {
  return kind === "ENTERPRISE" ? "company" : "community";
}

export function invitationLine(invite: InvitePreview): string {
  const place = placeOf(invite);
  return invite.inviterName === null
    ? `An invitation to join this ${place}`
    : `Invitation from ${invite.inviterName} to join this ${place}`;
}

// Accept is refused whenever the caller's own active Organization is offline, which has nothing to
// do with the one they are trying to join, so the backend's detail would accuse the wrong one.
function organizationOfflineMessage(cause: unknown): string | undefined {
  if (!(cause instanceof ApiError)) return undefined;
  if (cause.code === "organization_suspended") {
    return "This axonia account is suspended. Switch to another organization to accept this invitation.";
  }
  if (cause.code === "organization_closed") {
    return "This axonia account is closed. Switch to another organization to accept this invitation.";
  }
  return undefined;
}

export function acceptErrorMessage(cause: Error): string {
  if (cause instanceof ApiError && cause.status === 404) return DEAD_LINK;
  return organizationOfflineMessage(cause) ?? joinErrorMessage(cause);
}

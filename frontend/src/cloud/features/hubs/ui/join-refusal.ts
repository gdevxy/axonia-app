import { ApiError } from "@/lib/api-client";

const LOST_ORGANIZATION = ["membership_ended", "unknown_organization"];

/** The session still stands in an organization the person is out of, or that is deleted, so every
 *  request is refused, joining another one included. Signing in again without it clears the way. */
export function standsInLostOrganization(cause: unknown): boolean {
  return (
    cause instanceof ApiError && LOST_ORGANIZATION.includes(cause.code ?? "")
  );
}

// A 409 only means "already a member" when the backend's code says so too.
export function isAlreadyMemberError(cause: unknown): boolean {
  if (!(cause instanceof ApiError)) return false;
  return cause.status === 409 && cause.code === "ALREADY_MEMBER";
}

export function joinErrorMessage(cause: Error): string {
  if (!(cause instanceof ApiError)) return cause.message;
  if (cause.code === "removed_from_organization") {
    return "An Owner removed this account. Only an Owner can let it back in.";
  }
  return cause.status === 404
    ? "This community no longer exists."
    : cause.message;
}

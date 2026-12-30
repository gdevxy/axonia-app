import { ApiError } from "@/lib/api-client";

/** The session still stands in an organization the person is out of, which refuses every request,
 *  joining another one included. Signing in again without it clears the way. */
export function isMembershipEnded(cause: unknown): boolean {
  return cause instanceof ApiError && cause.code === "membership_ended";
}

export function joinErrorMessage(cause: Error): string {
  return cause instanceof ApiError && cause.code === "removed_from_organization"
    ? "An Owner removed this account. Only an Owner can let it back in."
    : cause.message;
}

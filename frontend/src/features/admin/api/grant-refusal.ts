import { ApiError } from "@/lib/api-client";

/** The person is out of the organization, whatever the list read earlier says. */
export function isNotAMember(error: unknown): boolean {
  return error instanceof ApiError && error.code === "not_a_member";
}

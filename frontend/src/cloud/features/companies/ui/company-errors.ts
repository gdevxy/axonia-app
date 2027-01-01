import { ApiError } from "@/lib/api-client";
import { plural } from "@/lib/plural";

import { type Candidate, MembersChangedError } from "../domain/conversion";

const FAILED = "Something went wrong. Please try again.";

const OWNERS_ONLY = "Only an Owner can do this.";

export const LOGIN_FIRST = "Remove the company login first.";

const REASONS: Readonly<Record<string, string>> = {
  owned_spaces_limit:
    "This account has reached the limit of communities and companies. Deleting one makes room.",
  invite_links_off: "Invite links are switched off.",
  company_login_connected: LOGIN_FIRST,
  provisioned_company: "This company cannot be deleted here.",
};

/** The reason a company call was refused for, or undefined when it gave none this app knows. */
export function knownReason(error: unknown): string | undefined {
  return error instanceof ApiError ? REASONS[error.code ?? ""] : undefined;
}

export function companyErrorMessage(error: unknown): string {
  return knownReason(error) ?? FAILED;
}

function isRefusedToCaller(error: unknown): boolean {
  return error instanceof ApiError && error.status === 403;
}

export function ownerActionErrorMessage(error: unknown): string {
  return isRefusedToCaller(error) ? OWNERS_ONLY : companyErrorMessage(error);
}

export function deletionErrorMessage(error: unknown): string {
  if (error instanceof ApiError && error.status === 400) {
    return "The name does not match.";
  }
  return ownerActionErrorMessage(error);
}

function arrivalOf(arrived: readonly Candidate[]): string {
  const [first] = arrived;
  if (first === undefined) return "Somebody left in the meantime.";
  return arrived.length === 1
    ? `${first.displayName} joined in the meantime.`
    : `${plural(arrived.length, "person")} joined in the meantime.`;
}

/** What stopped a conversion; `arrived` is who the list now shows for the first time. */
export function conversionErrorMessage(
  error: unknown,
  arrived: readonly Candidate[],
): string {
  if (error instanceof MembersChangedError) {
    return `${arrivalOf(arrived)} Nothing has changed yet.`;
  }
  const reason = isRefusedToCaller(error)
    ? OWNERS_ONLY
    : "Something went wrong.";
  return `${reason} Nothing has changed.`;
}

import { ApiError } from "@/lib/api-client";

const FAILED = "Something went wrong. Please try again.";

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

export function ownerActionErrorMessage(error: unknown): string {
  if (error instanceof ApiError && error.status === 403) {
    return "Only an Owner can do this.";
  }
  return companyErrorMessage(error);
}

export function deletionErrorMessage(error: unknown): string {
  if (error instanceof ApiError && error.status === 400) {
    return "The name does not match.";
  }
  return ownerActionErrorMessage(error);
}

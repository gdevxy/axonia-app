import { ApiError } from "@/lib/api-client";

const FAILED = "Something went wrong. Please try again.";

export const OWNERS_ONLY = "Only an Owner can do this.";
export const REMOVED_IN_DIRECTORY =
  "Managed by directory sync. Removal happens in the directory.";
export const SWITCHED_OFF = "Switched off in the directory.";
export const LAST_OWNER_STAYS = "The last Owner cannot be removed.";

const REMOVAL: Readonly<Record<string, string>> = {
  last_owner: LAST_OWNER_STAYS,
  managed_by_directory: REMOVED_IN_DIRECTORY,
  cannot_remove_self: "The signed-in account cannot be removed.",
};

const LETTING_BACK_IN: Readonly<Record<string, string>> = {
  account_gone:
    "This account no longer exists, so it cannot be let back in. Somebody who signs up again joins as a new member.",
  managed_by_directory: `${SWITCHED_OFF} Switching on happens there.`,
};

const LEAVING: Readonly<Record<string, string>> = {
  last_owner: "The last Owner cannot leave. Another Owner is needed first.",
  managed_by_directory:
    "Managed by directory sync. Leaving happens in the directory.",
};

export function isRefusedToCaller(error: unknown): boolean {
  return error instanceof ApiError && error.status === 403;
}

function known(
  messages: Readonly<Record<string, string>>,
  error: unknown,
): string {
  if (!(error instanceof ApiError)) return FAILED;
  return messages[error.code ?? ""] ?? FAILED;
}

export function removalErrorMessage(error: unknown): string {
  return isRefusedToCaller(error) ? OWNERS_ONLY : known(REMOVAL, error);
}

export function letBackInErrorMessage(error: unknown): string {
  return isRefusedToCaller(error) ? OWNERS_ONLY : known(LETTING_BACK_IN, error);
}

export function leavingErrorMessage(error: unknown): string {
  return known(LEAVING, error);
}

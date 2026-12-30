import { curationErrorMessage } from "@/features/expertise/curation-errors";
import { ApiError } from "@/lib/api-client";

const REFUSALS = new Map([
  ["DECLARATION_LIMIT", "At most 20 areas per community."],
  ["COMMUNITY_ARCHIVED", "This community is archived."],
]);

export function declarationErrorMessage(error: unknown): string {
  const refusal =
    error instanceof ApiError ? REFUSALS.get(error.code ?? "") : undefined;
  if (refusal !== undefined) return refusal;
  return curationErrorMessage(error, "Could not add that area.");
}

export const DECLARATION_REMOVAL_FAILED = "Could not remove that area.";

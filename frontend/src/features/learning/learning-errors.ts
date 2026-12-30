import { ApiError } from "@/lib/api-client";
import { MAX_TAG_LENGTH } from "@/lib/normalize-tag";

const REFUSALS = new Map([
  ["LEARNING_INTENT_LIMIT", "At most 10 areas per community."],
  ["COMMUNITY_ARCHIVED", "This community is archived."],
  ["TAG_BLANK", "An area needs a name."],
  ["TAG_TOO_LONG", `An area can be at most ${MAX_TAG_LENGTH} characters.`],
]);

export function learningErrorMessage(error: unknown): string {
  const refusal =
    error instanceof ApiError ? REFUSALS.get(error.code ?? "") : undefined;
  return refusal ?? "Could not add that area.";
}

export const INTENT_REMOVAL_FAILED = "Could not remove that area.";

import { describe, expect, it } from "vitest";

import { declarationErrorMessage } from "@/features/expertise/declaration-errors";
import { ApiError } from "@/lib/api-client";

function apiError(code: string): ApiError {
  return new ApiError(409, "refused", code);
}

describe("declarationErrorMessage", () => {
  it("names the per-community limit", () => {
    // when
    const actual = declarationErrorMessage(apiError("DECLARATION_LIMIT"));

    // then
    expect(actual).toBe("At most 20 areas per community.");
  });

  it("names the archived community that refused the declaration", () => {
    // when
    const actual = declarationErrorMessage(apiError("COMMUNITY_ARCHIVED"));

    // then
    expect(actual).toBe("This community is archived.");
  });

  it("reuses the tag naming messages", () => {
    // when
    const actual = declarationErrorMessage(apiError("TAG_BLANK"));

    // then
    expect(actual).toBe("A tag needs a name.");
  });

  it("falls back for anything else", () => {
    // when
    const actual = declarationErrorMessage(new Error("offline"));

    // then
    expect(actual).toBe("Could not add that area.");
  });
});

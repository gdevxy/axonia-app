import { describe, expect, it } from "vitest";

import { communityErrorMessage } from "@/features/community/community-errors";
import { ApiError } from "@/lib/api-client";

describe("communityErrorMessage", () => {
  it("maps a known ProblemDetail code to a human sentence", () => {
    // given
    const error = new ApiError(409, "x", "LAST_ORGANIZER_CANNOT_LEAVE");

    // when
    const actual = communityErrorMessage(error);

    // then
    expect(actual).toMatch(/last organizer/i);
  });

  it("says who must act before the last Owner can leave", () => {
    // when
    const actual = communityErrorMessage(new ApiError(409, "x", "last_owner"));

    // then
    expect(actual).toBe(
      "The last Owner cannot leave. Another Owner is needed first.",
    );
  });

  it("says to reload when someone else saved first", () => {
    // when
    const actual = communityErrorMessage(
      new ApiError(409, "x", "CONCURRENT_UPDATE"),
    );

    // then
    expect(actual).toBe(
      "Someone else changed this at the same time. Reload the page before trying again.",
    );
  });

  it("falls back to a friendly generic message for unknown errors", () => {
    // when
    const actual = communityErrorMessage(new Error("boom"));

    // then
    expect(actual).toMatch(/something went wrong/i);
  });
});

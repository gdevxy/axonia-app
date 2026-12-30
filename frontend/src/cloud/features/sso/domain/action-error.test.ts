import { describe, expect, it } from "vitest";

import { messageOf } from "@/cloud/features/sso/domain/action-error";

describe("messageOf", () => {
  it("returns the error's own message for an Error", () => {
    expect(messageOf(new Error("could not be reached"), "fallback")).toBe(
      "could not be reached",
    );
  });

  it("returns the fallback for anything that is not an Error", () => {
    expect(messageOf("not an error", "fallback")).toBe("fallback");
  });
});

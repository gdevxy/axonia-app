import { describe, expect, it } from "vitest";

import { blockerMessage } from "@/features/privacy/ui/blocker-message";

describe("blockerMessage", () => {
  it("names the company", () => {
    // when
    const actual = blockerMessage({
      kind: "ENTERPRISE_MEMBERSHIP",
      organizationId: "northwind",
      organizationName: "Northwind",
      communityName: null,
    });

    // then
    expect(actual).toBe(
      "This account is still a member of Northwind. Once that membership ends, deletion works.",
    );
  });

  it("asks the last owner of a company for another owner or its deletion", () => {
    // when
    const actual = blockerMessage({
      kind: "SOLE_OWNER",
      organizationId: "northwind",
      organizationName: "Northwind",
      communityName: null,
    });

    // then
    expect(actual).toBe(
      "This account is the last owner of Northwind. Make somebody else an owner or delete that company first.",
    );
  });

  it("names the community its sole owner has to hand over or delete", () => {
    // when
    const actual = blockerMessage({
      kind: "SOLE_OWNER",
      organizationId: "rust-hub",
      organizationName: "Rust",
      communityName: "Rust Practitioners",
    });

    // then
    expect(actual).toBe(
      "This account is the sole owner of “Rust Practitioners”. Transfer ownership or delete that community first.",
    );
  });
});

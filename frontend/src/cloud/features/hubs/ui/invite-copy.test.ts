import { describe, expect, it } from "vitest";

import type { InvitePreview } from "../domain/invite";
import { invitationLine } from "./invite-copy";

function invite(
  kind: InvitePreview["kind"],
  inviterName: string | null,
): InvitePreview {
  return {
    id: "1",
    address: null,
    name: "Northwind",
    tagline: null,
    memberCount: null,
    communityName: null,
    kind,
    inviterName,
  };
}

describe("the line above an invitation", () => {
  it.each([
    ["HUB", "Ada", "Invitation from Ada to join this community"],
    ["HUB", null, "An invitation to join this community"],
    ["ENTERPRISE", "Ada", "Invitation from Ada to join this company"],
    ["ENTERPRISE", null, "An invitation to join this company"],
  ] as const)("in %s from %s reads: %s", (kind, inviter, expected) => {
    // when
    const actual = invitationLine(invite(kind, inviter));

    // then
    expect(actual).toBe(expected);
  });
});

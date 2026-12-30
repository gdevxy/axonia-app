/**
 * @vitest-environment jsdom
 *
 * The domain and adapter suites run under plain Node, because ADR-0002 keeps them
 * framework-free. This one is an exception: it builds the invite link from window.location.origin, which is the browser's own address,
 * and there is no such address without a document.
 */
import { describe, expect, it } from "vitest";

import {
  invitePreviewSchema,
  inviteSchema,
  inviteUrl,
} from "@/cloud/features/hubs/domain/invite";

describe("invite schemas", () => {
  it("parses a full invite", () => {
    // given
    const raw = {
      id: 11,
      code: "aB3xK9pQ2fZ",
      createdBy: "sub-1",
      creatorName: "Ada",
      expiresAt: "2026-07-15T12:00:00Z",
      maxUses: 25,
      useCount: 3,
      createdAt: "2026-07-08T12:00:00Z",
    };

    // when / then
    expect(inviteSchema.parse(raw).creatorName).toBe("Ada");
  });

  it("parses an unlimited invite with a missing creator profile", () => {
    // given
    const raw = {
      id: 12,
      code: "zZ9yX8wV7uT",
      createdBy: "sub-2",
      creatorName: null,
      expiresAt: null,
      maxUses: null,
      useCount: 0,
      createdAt: "2026-07-08T12:00:00Z",
    };

    // when / then
    expect(inviteSchema.parse(raw).maxUses).toBeNull();
  });

  it("parses an invite preview with inviter", () => {
    // given
    const raw = {
      id: "01hzid",
      address: "rust-hub",
      name: "Rust Hub",
      tagline: "For Rustaceans",
      memberCount: 42,
      badgeUrl: null,
      accentColor: "#1AA6A0",
      inviterName: "Ada",
    };

    // when / then
    expect(invitePreviewSchema.parse(raw).inviterName).toBe("Ada");
  });

  it("composes the shareable URL from the code", () => {
    // when / then — vitest runs under jsdom with a localhost origin
    expect(inviteUrl("aB3xK9pQ2fZ")).toBe(
      `${window.location.origin}/invite/aB3xK9pQ2fZ`,
    );
  });
});

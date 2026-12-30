import { renderHook } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useEdition } from "@/edition-context";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { useManagementAccess } from "@/features/community/api/use-management-access";
import { useMayInvite } from "@/features/community/api/use-may-invite";

vi.mock("@/edition-context", () => ({ useEdition: vi.fn() }));
vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: vi.fn(),
}));
vi.mock("@/features/community/api/use-management-access", () => ({
  useManagementAccess: vi.fn(),
}));

const Dialog = () => null;

function given({ kind = "HUB", invite = true, supplied = true } = {}) {
  vi.mocked(useCurrentOrganization).mockReturnValue({
    data: { kind },
  } as never);
  vi.mocked(useManagementAccess).mockReturnValue({ invite } as never);
  vi.mocked(useEdition).mockReturnValue({
    CommunityInvite: supplied ? Dialog : null,
  } as never);
}

const mayInvite = () => renderHook(() => useMayInvite("ring")).result.current;

beforeEach(() => vi.clearAllMocks());

describe("useMayInvite", () => {
  it("lets whoever may invite do so in a self-serve organization", () => {
    // given
    given();

    // when
    const allowed = mayInvite();

    // then
    expect(allowed).toBe(true);
  });

  it.each([
    {
      name: "outside a self-serve organization",
      setup: { kind: "ENTERPRISE" },
    },
    { name: "to a person who may not invite", setup: { invite: false } },
    { name: "where the edition has none", setup: { supplied: false } },
  ])("refuses $name", ({ setup }) => {
    // given
    given(setup);

    // when
    const allowed = mayInvite();

    // then
    expect(allowed).toBe(false);
  });
});

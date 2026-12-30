import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  activeOrganizationId,
  organizationScope,
} from "@/auth/active-organization";

import { openHub } from "./enter-hub";

vi.mock("@/auth/token", () => ({ getAccessToken: vi.fn() }));
vi.mock("@/auth/active-organization", async (importActual) => {
  const actual =
    await importActual<typeof import("@/auth/active-organization")>();
  return { ...actual, activeOrganizationId: vi.fn() };
});

const mockActiveOrganizationId = vi.mocked(activeOrganizationId);

beforeEach(() => {
  vi.clearAllMocks();
});

describe("openHub", () => {
  it("navigates to the root when the org is already active, letting it land by kind", () => {
    // given — the caller's token is already scoped to the org
    mockActiveOrganizationId.mockReturnValue("rust");
    const signinRedirect = vi.fn().mockResolvedValue(undefined);
    const navigate = vi.fn();

    // when
    openHub({ signinRedirect }, navigate, "rust");

    // then — no OIDC round-trip needed; RootRedirect/KindLanding resolves the destination
    expect(navigate).toHaveBeenCalledWith("/");
    expect(signinRedirect).not.toHaveBeenCalled();
  });

  it("re-authorizes scoped to the hub when a different org is active", () => {
    // given
    mockActiveOrganizationId.mockReturnValue("go-guild");
    const signinRedirect = vi.fn().mockResolvedValue(undefined);
    const navigate = vi.fn();

    // when
    openHub({ signinRedirect }, navigate, "rust");

    // then - the switcher mechanism: enterOrganization re-scopes and reloads
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: organizationScope("rust"),
      state: { returnTo: "/" },
    });
    expect(navigate).not.toHaveBeenCalled();
  });
});

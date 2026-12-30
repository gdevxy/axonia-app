import { screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { renderApp } from "@/cloud/edition.test-helpers";
import type { CurrentOrganization } from "@/features/admin/domain/current-organization";

vi.mock("@/features/community/ui/lobby/CommunityLobby", () => ({
  CommunityLobby: () => <div>community-lobby</div>,
}));

vi.mock("@/features/agent/api/use-agent-connections", () => ({
  useAuthorizationReview: () => ({
    data: {
      outcome: "READY",
      clientName: "Claude Code",
      clientHost: "claude.ai",
      requestedScopes: ["read"],
    },
    isLoading: false,
    isError: false,
  }),
  useApproveConnection: () => ({
    mutate: vi.fn(),
    reset: vi.fn(),
    isPending: false,
    isError: false,
  }),
  useDenyConnection: () => ({
    mutate: vi.fn(),
    reset: vi.fn(),
    isPending: false,
    isError: false,
  }),
}));

const signinRedirect = vi.fn();
let isAuthenticated = true;
let tokenOrganization: string | undefined = "default";

function fakeJwt(claims: Record<string, unknown>): string {
  return `h.${btoa(JSON.stringify(claims))}.s`;
}

function authState() {
  return {
    isLoading: false,
    isAuthenticated,
    activeNavigator: undefined,
    user: isAuthenticated
      ? {
          access_token: fakeJwt({ sub: "dev-user", org: tokenOrganization }),
          profile: { sub: "dev-user", preferred_username: "dev" },
        }
      : undefined,
    signinRedirect,
    signoutRedirect: vi.fn(),
    removeUser: vi.fn(),
  };
}

vi.mock("@/auth/session", () => ({
  AuthProvider: ({ children }: { children?: ReactNode }) => children,
  useAuth: () => authState() as unknown,
}));

vi.mock("@/features/identity/api/use-me", () => ({
  useMe: () => ({
    data: { id: "dev-user", displayName: "Dev User", email: null },
  }),
}));

const mockMyOrganizations = vi.hoisted(() => vi.fn());
vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: () => mockMyOrganizations() as unknown,
}));

const mockUseCurrentOrganization =
  vi.fn<() => { data: CurrentOrganization | undefined; isError: boolean }>();

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: () => mockUseCurrentOrganization() as unknown,
}));

beforeEach(() => {
  localStorage.clear();
  sessionStorage.clear();
  isAuthenticated = true;
  tokenOrganization = "default";
  mockMyOrganizations.mockReturnValue({
    data: [{ id: "acme", name: "Acme", kind: "ENTERPRISE" }],
    isError: false,
  });
  signinRedirect.mockClear();
  mockUseCurrentOrganization.mockReturnValue({
    data: { id: "rust-practitioners", name: "Rust", kind: "ENTERPRISE" },
    isError: false,
  });
});
afterEach(() => {
  localStorage.clear();
  window.history.pushState({}, "", "/");
});

describe("the consent page", () => {
  it("is reachable by a signed-in session, outside the app shell", async () => {
    // given
    window.history.pushState({}, "", "/oauth/authorize?client_id=x");
    // when
    renderApp();
    // then
    expect(
      await screen.findByRole("heading", { name: "Connect Claude Code" }),
    ).toBeVisible();
    expect(screen.queryByRole("navigation")).not.toBeInTheDocument();
  });

  it("enters the only organization of a fresh sign-in and comes back to the request", async () => {
    // given - a first sign-in on this browser holds no organization
    tokenOrganization = undefined;
    window.history.pushState({}, "", "/oauth/authorize?client_id=x&state=s-1");
    // when
    renderApp();
    // then
    expect(await screen.findByRole("status")).toHaveTextContent("Loading…");
    expect(signinRedirect).toHaveBeenCalledOnce();
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email organization:acme",
      state: { returnTo: "/oauth/authorize?client_id=x&state=s-1" },
    });
  });

  it("sends a signed-out visitor to sign in first", async () => {
    // given
    isAuthenticated = false;
    window.history.pushState({}, "", "/oauth/authorize?client_id=x");
    // when
    renderApp();
    // then - the whole URL, query string included, is what carries the client's request
    // through /auth/login and back (proven for the query string in session-client.test.ts)
    expect(await screen.findByText("Signing in…")).toBeVisible();
    expect(signinRedirect).toHaveBeenCalledOnce();
  });
});

import { screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { renderApp } from "@/cloud/edition.test-helpers";
import type { CurrentOrganization } from "@/features/admin/domain/current-organization";
import type { MyOrganization } from "@/features/admin/domain/my-organization";

vi.mock("@/features/community/ui/lobby/CommunityLobby", () => ({
  CommunityLobby: () => <div>community-lobby</div>,
}));

vi.mock("@/cloud/features/hubs/ui/DiscoverPage", () => ({
  DiscoverPage: () => <div>discover-lobby</div>,
}));

// Helper: a syntactically valid JWT whose payload is the given claims object.
function fakeJwt(claims: Record<string, unknown>): string {
  return `h.${btoa(JSON.stringify(claims))}.s`;
}

/** Default authenticated state: a token scoped to the "default" Organization. */
function authState(overrides: Record<string, unknown> = {}) {
  return {
    isLoading: false,
    isAuthenticated: true,
    activeNavigator: undefined,
    user: {
      access_token: fakeJwt({ sub: "dev-user", org: "default" }),
      profile: { sub: "dev-user", preferred_username: "dev" },
    },
    signinRedirect: vi.fn(),
    signoutRedirect: vi.fn(),
    removeUser: vi.fn(),
    ...overrides,
  };
}

const mockUseAuth = vi.fn();

vi.mock("@/auth/session", () => ({
  AuthProvider: ({ children }: { children?: ReactNode }) => children,
  useAuth: () => mockUseAuth() as unknown,
}));

vi.mock("@/features/identity/api/use-me", () => ({
  useMe: () => ({
    data: { id: "dev-user", displayName: "Dev User", email: null },
  }),
}));

vi.mock("@/cloud/features/hubs/api/use-hub-preview", () => ({
  useHubPreview: () => ({
    data: {
      slug: "rust-practitioners",
      name: "Rust Practitioners",
      tagline: null,
      memberCount: 1,
    },
    isPending: false,
    error: null,
  }),
}));

vi.mock("@/cloud/features/hubs/api/use-join-hub", () => ({
  useJoinHub: () => ({ mutate: vi.fn(), isPending: false }),
}));

// Default: an ENTERPRISE org, matching this file's baseline state. Individual tests
// override the return value to exercise the org-less / HUB / loading / error cases.
const mockUseCurrentOrganization = vi.fn<
  () => {
    data: CurrentOrganization | undefined;
    isError: boolean;
    errorUpdateCount?: number;
    isFetching?: boolean;
    refetch?: () => unknown;
  }
>(() => ({
  data: { id: "default", name: "Default Org", kind: "ENTERPRISE" },
  isError: false,
}));

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: () => mockUseCurrentOrganization() as unknown,
}));

// Membership drives the org-less landing: one org auto-enters, otherwise the lobby.
const mockUseMyOrganizations = vi.fn<
  () => { data: readonly MyOrganization[] | undefined; isError: boolean }
>(() => ({ data: [], isError: false }));

vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: () => mockUseMyOrganizations() as unknown,
}));

const rights = vi.fn();
vi.mock("@/features/privacy/api/use-data-rights", () => ({
  useDataRights: () => ({ data: rights() as unknown, errorUpdateCount: 0 }),
}));

/** An authenticated session whose token carries no `org` claim yet. */
function orglessAuthState(overrides: Record<string, unknown> = {}) {
  return authState({
    user: { access_token: fakeJwt({ sub: "u1" }), profile: { sub: "u1" } },
    ...overrides,
  });
}

// Shared baseline: a clean DOM/storage, the default authenticated ENTERPRISE state,
// and the root path (tests push their own path).
beforeEach(() => {
  localStorage.clear();
  document.documentElement.className = "";
  window.history.pushState({}, "", "/");
  mockUseAuth.mockReturnValue(authState());
  mockUseCurrentOrganization.mockReturnValue({
    data: { id: "default", name: "Default Org", kind: "ENTERPRISE" },
    isError: false,
  });
  mockUseMyOrganizations.mockReturnValue({ data: [], isError: false });
  rights.mockReturnValue({ ownsAccount: false });
  sessionStorage.clear();
});

describe("Discover guard", () => {
  it("redirects an account of the company away from /discover to /communities", () => {
    // given - default beforeEach: token org=default, current org kind ENTERPRISE
    window.history.pushState({}, "", "/discover");
    // when
    renderApp();
    // then
    expect(window.location.pathname).toBe("/communities");
    expect(screen.queryByText("discover-lobby")).not.toBeInTheDocument();
  });

  it("admits somebody who owns their account to /discover inside a company", () => {
    // given
    rights.mockReturnValue({ ownsAccount: true });
    window.history.pushState({}, "", "/discover");
    // when
    renderApp();
    // then
    expect(screen.getByText("discover-lobby")).toBeInTheDocument();
  });

  it("waits inside a company until it is known whose account it is", () => {
    // given
    rights.mockReturnValue(undefined);
    window.history.pushState({}, "", "/discover");
    // when
    renderApp();
    // then
    expect(window.location.pathname).toBe("/discover");
    expect(screen.queryByText("discover-lobby")).not.toBeInTheDocument();
  });

  it("admits an org-less session to /discover", () => {
    // given - authenticated token WITHOUT an org claim, belonging to no organization
    mockUseAuth.mockReturnValue(orglessAuthState());
    window.history.pushState({}, "", "/discover");
    // when
    renderApp();
    // then
    expect(window.location.pathname).toBe("/discover");
    expect(screen.getByText("discover-lobby")).toBeInTheDocument();
  });

  it("admits an org-less session with a real choice of organizations to /discover", () => {
    // given - org-less, belonging to two organizations
    mockUseAuth.mockReturnValue(orglessAuthState());
    mockUseMyOrganizations.mockReturnValue({
      data: [
        { id: "acme", name: "Acme" },
        { id: "globex", name: "Globex" },
      ],
      isError: false,
    });
    window.history.pushState({}, "", "/discover");
    // when
    renderApp();
    // then
    expect(screen.getByText("discover-lobby")).toBeInTheDocument();
  });

  it("re-authorizes an org-less session straight into its sole organization, skipping the lobby", () => {
    // given - an enterprise employee who belongs to no hub: one membership, no org claim yet
    const signinRedirect = vi.fn();
    mockUseAuth.mockReturnValue(orglessAuthState({ signinRedirect }));
    mockUseMyOrganizations.mockReturnValue({
      data: [{ id: "acme", name: "Acme", kind: "ENTERPRISE" }],
      isError: false,
    });
    window.history.pushState({}, "", "/discover");
    // when
    renderApp();
    // then - entered directly; the hub lobby never renders, the hand-off reads as signing in
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email organization:acme",
      state: { returnTo: "/" },
    });
    expect(screen.queryByText("discover-lobby")).not.toBeInTheDocument();
    expect(screen.getByText("Signing in…")).toBeInTheDocument();
  });

  it("re-authorizes an org-less employee into their organization rather than the lobby", () => {
    // given - org-less, belonging to two enterprise organizations
    const signinRedirect = vi.fn();
    mockUseAuth.mockReturnValue(orglessAuthState({ signinRedirect }));
    mockUseMyOrganizations.mockReturnValue({
      data: [
        { id: "acme", name: "Acme", kind: "ENTERPRISE" },
        { id: "globex", name: "Globex", kind: "ENTERPRISE" },
      ],
      isError: false,
    });
    window.history.pushState({}, "", "/discover");
    // when
    renderApp();
    // then - the first by name, and the lobby is never shown to an employee
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email organization:acme",
      state: { returnTo: "/" },
    });
    expect(screen.queryByText("discover-lobby")).not.toBeInTheDocument();
  });

  it("admits a HUB-scoped session to /discover", () => {
    // given - org-scoped token; current org is a self-serve HUB
    mockUseCurrentOrganization.mockReturnValue({
      data: { id: "rust-practitioners", name: "Rust", kind: "HUB" },
      isError: false,
    });
    window.history.pushState({}, "", "/discover");
    // when
    renderApp();
    // then
    expect(window.location.pathname).toBe("/discover");
    expect(screen.getByText("discover-lobby")).toBeInTheDocument();
  });

  it("renders neither the lobby nor a redirect while the org kind is still loading", () => {
    // given - org claim present, current-organization query pending
    mockUseCurrentOrganization.mockReturnValue({
      data: undefined,
      isError: false,
    });
    window.history.pushState({}, "", "/discover");
    // when
    renderApp();
    // then - the gate holds: still on /discover, but the lobby is not shown yet
    expect(window.location.pathname).toBe("/discover");
    expect(screen.queryByText("discover-lobby")).not.toBeInTheDocument();
  });

  it("fails closed to /communities when the org kind lookup errors on /discover", () => {
    // given - org claim present, current-organization query failed
    mockUseCurrentOrganization.mockReturnValue({
      data: undefined,
      isError: true,
    });
    window.history.pushState({}, "", "/discover");
    // when
    renderApp();
    // then
    expect(window.location.pathname).toBe("/communities");
  });

  it("says the organization could not load where it fails closed to, drawing no shell", () => {
    // given - the current-organization query failed
    mockUseCurrentOrganization.mockReturnValue({
      data: undefined,
      isError: true,
      errorUpdateCount: 1,
      isFetching: false,
      refetch: vi.fn(),
    });
    window.history.pushState({}, "", "/discover");
    // when
    renderApp();
    // then - an organization of unknown kind gets neither shell
    expect(window.location.pathname).toBe("/communities");
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load the organization.",
    );
    expect(screen.queryByTestId("global-bar")).not.toBeInTheDocument();
  });

  it("catches /home for an ENTERPRISE-scoped session and lands on /communities", () => {
    // given - default ENTERPRISE state, of somebody who may open Discover too
    rights.mockReturnValue({ ownsAccount: true });
    window.history.pushState({}, "", "/home");
    // when
    renderApp();
    // then
    expect(window.location.pathname).toBe("/communities");
  });
});

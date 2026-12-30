import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { renderApp } from "@/cloud/edition.test-helpers";
import type { CurrentOrganization } from "@/features/admin/domain/current-organization";

vi.mock("@/features/community/ui/lobby/CommunityLobby", () => ({
  CommunityLobby: () => <div>community-lobby</div>,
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
vi.mock("@/features/onboarding/api/use-onboarding", () => ({
  useOnboarding: () => ({ data: undefined }),
  useRecordVisit: () => ({ mutate: vi.fn() }),
  useAssignOnboarding: () => ({ mutate: vi.fn() }),
  useCloseOnboarding: () => ({ mutate: vi.fn() }),
}));

// Default: an ENTERPRISE org, matching the pre-Task-6 behavior every other test in
// this file relies on. Kind-aware routing tests below override the return value.
const mockUseCurrentOrganization = vi.fn<
  () => { data: CurrentOrganization | undefined; isError: boolean }
>(() => ({
  data: { id: "default", name: "Default Org", kind: "ENTERPRISE" },
  isError: false,
}));

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: () => mockUseCurrentOrganization() as unknown,
}));

// Shared baseline for every describe below: a clean DOM/storage, the default
// authenticated ENTERPRISE state, and the root path (tests push their own path).
beforeEach(() => {
  localStorage.clear();
  document.documentElement.className = "";
  window.history.pushState({}, "", "/");
  mockUseAuth.mockReturnValue(authState());
  mockUseCurrentOrganization.mockReturnValue({
    data: { id: "default", name: "Default Org", kind: "ENTERPRISE" },
    isError: false,
  });
});
afterEach(() => {
  localStorage.clear();
  document.documentElement.className = "";
});

describe("App", () => {
  it("redirects the root path to the communities directory", () => {
    renderApp();
    expect(
      within(screen.getByTestId("global-bar")).getByRole("link", {
        name: "Communities",
      }),
    ).toHaveAttribute("aria-current", "page");
  });

  it("toggles the theme from the account menu", async () => {
    const user = userEvent.setup({ delay: null });
    renderApp();
    expect(document.documentElement.classList.contains("theme-dark")).toBe(
      false,
    );
    const bar = within(screen.getByTestId("global-bar"));
    await user.click(bar.getByRole("button", { name: /account/i }));
    // The row names the theme it switches TO, not the action - "Dark theme", not
    // "Switch to dark theme" (that phrasing stays on ThemeToggle's own aria-label).
    await user.click(screen.getByRole("menuitem", { name: /dark theme/i }));
    expect(document.documentElement.classList.contains("theme-dark")).toBe(
      true,
    );
  });

  it("shows the logged-in user and can log out from the account menu", async () => {
    const user = userEvent.setup({ delay: null });
    renderApp();
    const bar = within(screen.getByTestId("global-bar"));
    expect(bar.queryByText("Dev User")).not.toBeInTheDocument();

    await user.click(bar.getByRole("button", { name: /account/i }));
    expect(screen.getByText("Dev User")).toBeInTheDocument();
    expect(
      screen.getByRole("menuitem", { name: /log out/i }),
    ).toBeInTheDocument();
  });
});

describe("App routing", () => {
  it("renders the communities route", () => {
    // given
    window.history.pushState({}, "", "/communities");
    // when
    renderApp();
    // then
    expect(
      within(screen.getByTestId("global-bar")).getByRole("link", {
        name: "Communities",
      }),
    ).toHaveAttribute("aria-current", "page");
  });

  it("renders the 404 page for an unknown authenticated route", () => {
    window.history.pushState({}, "", "/no-such-page");

    renderApp();

    expect(
      screen.getByRole("heading", { name: "Page not found" }),
    ).toBeInTheDocument();
  });
});

describe("routing restructure", () => {
  it("renders the hub preview route at /c/:address without authentication", () => {
    // given — useAuth mock returns an UNauthenticated state for this test
    mockUseAuth.mockReturnValue(
      authState({ isAuthenticated: false, user: undefined }),
    );
    window.history.pushState({}, "", "/c/rust-practitioners");
    // when
    renderApp();
    // then — no "Signing you in…" gate, the real preview page renders instead
    expect(screen.queryByText(/signing in/i)).not.toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Rust Practitioners" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: /sign in/i }),
    ).toBeInTheDocument();
  });

  it.each([
    ["/", "from /"],
    ["/home", "from /home"],
  ])("sends an org-less user to /discover %s", (path) => {
    // given — authenticated, token WITHOUT an org claim
    mockUseAuth.mockReturnValue(
      authState({
        user: {
          access_token: fakeJwt({ sub: "u1" }),
          profile: { sub: "u1" },
        },
      }),
    );
    window.history.pushState({}, "", path);
    // when
    renderApp();
    // then
    expect(window.location.pathname).toBe("/discover");
  });

  it("sends an org-scoped user from / to /communities", () => {
    // given — authenticated, access_token = fakeJwt({ sub: "u1", org: "default" })
    window.history.pushState({}, "", "/");
    // when
    renderApp();
    // then
    expect(window.location.pathname).toBe("/communities");
  });
});

describe("kind-aware landing", () => {
  it("sends an authenticated user with a HUB-kind org from / to their one community", () => {
    // given — org-scoped token; the current org is a self-serve HUB
    mockUseCurrentOrganization.mockReturnValue({
      data: { id: "rust-practitioners", name: "Rust", kind: "HUB" },
      isError: false,
    });
    window.history.pushState({}, "", "/");
    // when
    renderApp();
    // then
    expect(window.location.pathname).toBe("/communities/rust-practitioners");
  });

  it("sends an authenticated user with an ENTERPRISE-kind org from / to the communities list", () => {
    // given — org-scoped token; the current org is ENTERPRISE
    mockUseCurrentOrganization.mockReturnValue({
      data: { id: "default", name: "Default Org", kind: "ENTERPRISE" },
      isError: false,
    });
    window.history.pushState({}, "", "/");
    // when
    renderApp();
    // then
    expect(window.location.pathname).toBe("/communities");
  });

  it("preserves a /me/* deep link for a HUB-kind org under its community", () => {
    // given — a HUB org visiting the enterprise-only /me/impact path
    mockUseCurrentOrganization.mockReturnValue({
      data: { id: "rust-practitioners", name: "Rust", kind: "HUB" },
      isError: false,
    });
    window.history.pushState({}, "", "/me/impact");
    // when
    renderApp();
    // then
    expect(window.location.pathname).toBe(
      "/communities/rust-practitioners/me/impact",
    );
  });

  it("falls back to /communities from / when the organization lookup errors", () => {
    // given — org-scoped token, but the current-organization query failed
    mockUseCurrentOrganization.mockReturnValue({
      data: undefined,
      isError: true,
    });
    window.history.pushState({}, "", "/");
    // when
    renderApp();
    // then — KindLanding fails toward the previous default landing
    expect(window.location.pathname).toBe("/communities");
  });

  it("renders neither shell nor redirect on GlobalShell routes while the organization is still loading", () => {
    // given — the current-organization query is pending while visiting /communities
    mockUseCurrentOrganization.mockReturnValue({
      data: undefined,
      isError: false,
    });
    window.history.pushState({}, "", "/communities");
    // when
    renderApp();
    // then — the gate holds: still on /communities, but no shell rendered yet
    expect(window.location.pathname).toBe("/communities");
    expect(screen.queryByTestId("global-bar")).not.toBeInTheDocument();
    expect(
      screen.queryByRole("heading", { name: /communities/i }),
    ).not.toBeInTheDocument();
  });
});

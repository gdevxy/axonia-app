import { screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { renderApp } from "@/cloud/edition.test-helpers";
import type { CurrentOrganization } from "@/features/admin/domain/current-organization";

// The account menu links to an absolute /docs from every shell. Nested inside
// EnterpriseShellGate that path was rewritten to /communities/{id} for a hub session, so
// the Documentation item looked like it did nothing. docs-routing.test.tsx cannot see
// this: it mounts the docs routes without the gate.

vi.mock("@/features/community/ui/lobby/CommunityLobby", () => ({
  CommunityLobby: () => <div>community-lobby</div>,
}));

function fakeJwt(claims: Record<string, unknown>): string {
  return `h.${btoa(JSON.stringify(claims))}.s`;
}

function authState() {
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

const mockUseCurrentOrganization =
  vi.fn<() => { data: CurrentOrganization | undefined; isError: boolean }>();

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: () => mockUseCurrentOrganization() as unknown,
}));

function signedInto(kind: CurrentOrganization["kind"]) {
  mockUseCurrentOrganization.mockReturnValue({
    data: { id: "rust-practitioners", name: "Rust", kind },
    isError: false,
  });
}

beforeEach(() => {
  localStorage.clear();
  window.history.pushState({}, "", "/");
});
afterEach(() => {
  localStorage.clear();
});

describe("the documentation surface", () => {
  it("is reachable by a hub session, which the enterprise gate used to swallow", async () => {
    // given
    signedInto("HUB");
    window.history.pushState({}, "", "/docs");
    // when
    renderApp();
    // then - the index redirect lands on the first page, rather than the gate bouncing
    // the whole path to /communities/rust-practitioners
    expect(window.location.pathname).toBe("/docs/agent-overview");
    expect(
      await screen.findByRole("heading", { name: /agent overview/i, level: 1 }),
    ).toBeVisible();
  });

  it("is reachable by an enterprise session", async () => {
    // given
    signedInto("ENTERPRISE");
    window.history.pushState({}, "", "/docs");
    // when
    renderApp();
    // then
    expect(window.location.pathname).toBe("/docs/agent-overview");
    expect(
      await screen.findByRole("heading", { name: /agent overview/i, level: 1 }),
    ).toBeVisible();
  });

  it("offers a way back out of the documentation, to where the member actually was", async () => {
    // given - an authenticated session visits the communities list first, exactly
    // what the back link must return to rather than the docs page it sits on
    // recording itself
    signedInto("ENTERPRISE");
    window.history.pushState({}, "", "/communities");
    const { unmount } = renderApp();
    await screen.findByTestId("global-bar");
    unmount();
    // when - then navigates to docs cold, a separate mount exactly like a member
    // following the account menu's link from that page
    window.history.pushState({}, "", "/docs");
    renderApp();
    // then - DocsShell owns its own chrome now, so leaving is its job, and it must
    // point back at the communities list, not at the docs page it sits on
    expect(
      await screen.findByRole("link", { name: /back to the app/i }),
    ).toHaveAttribute("href", "/communities");
  });

  it.each(["HUB", "ENTERPRISE"] as const)(
    "links the API keys page for a member of a %s organization",
    async (kind) => {
      // given
      signedInto(kind);
      window.history.pushState({}, "", "/docs/connect-your-agent");
      // when
      renderApp();
      // then
      const links = await screen.findAllByRole("link", {
        name: /api keys page/i,
      });
      expect(links.map((link) => link.getAttribute("href"))).toEqual([
        "/me/api-keys",
        "/me/api-keys",
      ]);
    },
  );
});

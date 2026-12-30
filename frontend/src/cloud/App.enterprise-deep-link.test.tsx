import { act, screen } from "@testing-library/react";
import type { ReactNode } from "react";
import {
  afterEach,
  beforeEach,
  describe,
  expect,
  it,
  type MockInstance,
  vi,
} from "vitest";

import { forgetStateOfPreviousAccount } from "@/auth/account-state";
import { markAutoEnterAttempted } from "@/auth/active-organization";
import { renderApp } from "@/cloud/edition.test-helpers";
import type { MyOrganization } from "@/features/admin/domain/my-organization";
import { queryClient } from "@/lib/query-client";
import { jsonResponse, urlOf } from "@/test/fetch";

vi.mock("@/cloud/features/hubs/ui/DiscoverPage", () => ({
  DiscoverPage: () => <div>discover-lobby</div>,
}));

const signinRedirect = vi.fn();

const ACCESS_TOKEN = `h.${btoa(JSON.stringify({ sub: "u1" }))}.s`;

vi.mock("@/auth/session", () => ({
  AuthProvider: ({ children }: { children?: ReactNode }) => children,
  useAuth: () => ({
    isLoading: false,
    isAuthenticated: true,
    activeNavigator: undefined,
    user: { access_token: ACCESS_TOKEN, profile: { sub: "u1" } },
    signinRedirect,
    signoutRedirect: vi.fn(),
    removeUser: vi.fn(),
    holdsRefusals: () => false,
    currentAccessToken: () => ACCESS_TOKEN,
    signedInMomentsAgo: () => false,
  }),
}));

const mockUseMyOrganizations =
  vi.fn<
    () => { data: readonly MyOrganization[] | undefined; isError: boolean }
  >();

vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: () => mockUseMyOrganizations() as unknown,
}));

let fetchSpy: MockInstance<typeof fetch>;

beforeEach(() => {
  vi.clearAllMocks();
  queryClient.clear();
  fetchSpy = vi
    .spyOn(globalThis, "fetch")
    .mockResolvedValue(jsonResponse({}, 401));
  localStorage.clear();
  sessionStorage.clear();
  mockUseMyOrganizations.mockReturnValue({ data: [], isError: false });
});

afterEach(() => {
  fetchSpy.mockRestore();
});

/**
 * Every fresh sign-in arrives organization-less, so a deep link into the enterprise shell (a
 * bookmark, a link from a mail) lands there with a token the shell cannot use. It must never sit
 * on a blank page: it enters the member's organization and comes back to the same link, or falls
 * back to the lobby, exactly as the root does.
 */
describe("an org-less session on an enterprise deep link", () => {
  it("re-authorizes into the sole organization and returns to the same link", () => {
    // given
    mockUseMyOrganizations.mockReturnValue({
      data: [{ id: "acme", name: "Acme", kind: "ENTERPRISE" }],
      isError: false,
    });
    window.history.pushState({}, "", "/me/saved?tab=articles");

    // when
    renderApp();

    // then
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email organization:acme",
      state: { returnTo: "/me/saved?tab=articles" },
    });
    expect(screen.getByText("Signing in…")).toBeInTheDocument();
  });

  it("sends a newcomer with no organization to the lobby", () => {
    // given
    window.history.pushState({}, "", "/communities");

    // when
    renderApp();

    // then
    expect(window.location.pathname).toBe("/discover");
    expect(screen.getByText("discover-lobby")).toBeInTheDocument();
  });

  it("sends the member to the lobby once the entry was already tried", () => {
    // given
    forgetStateOfPreviousAccount("u1");
    markAutoEnterAttempted();
    mockUseMyOrganizations.mockReturnValue({
      data: [{ id: "acme", name: "Acme", kind: "ENTERPRISE" }],
      isError: false,
    });
    window.history.pushState({}, "", "/communities");

    // when
    renderApp();

    // then
    expect(signinRedirect).not.toHaveBeenCalled();
    expect(screen.getByText("discover-lobby")).toBeInTheDocument();
  });
});

/**
 * A community link is what every notification mail carries. Opened org-less, the community read
 * answers 401, the guard signs in again with the same org-less scope, and the tab loops through
 * Keycloak. The community's own organization, when the slug names one, wins the entry.
 */
describe("an org-less session on a community deep link", () => {
  const MEMBERSHIPS: readonly MyOrganization[] = [
    { id: "acme", name: "Acme", kind: "ENTERPRISE" },
    { id: "h1", name: "Rustaceans", kind: "HUB" },
  ];

  it("enters the organization the slug names and returns to the same link", () => {
    // given
    mockUseMyOrganizations.mockReturnValue({
      data: MEMBERSHIPS,
      isError: false,
    });
    window.history.pushState({}, "", "/communities/h1/sessions/42");

    // when
    renderApp();

    // then
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email organization:h1",
      state: { returnTo: "/communities/h1/sessions/42" },
    });
  });

  it("reads nothing of the community before an organization is entered", async () => {
    // given
    mockUseMyOrganizations.mockReturnValue({
      data: MEMBERSHIPS,
      isError: false,
    });
    window.history.pushState({}, "", "/communities/h1/sessions/42");

    // when
    renderApp();
    await act(() => new Promise((resolve) => setTimeout(resolve, 100)));

    // then
    const requested = fetchSpy.mock.calls.map(([input]) => urlOf(input));
    expect(requested.filter((url) => url.includes("/communities/"))).toEqual(
      [],
    );
  });
});

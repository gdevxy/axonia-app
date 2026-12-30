import { screen, waitFor } from "@testing-library/react";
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

import { renderApp } from "@/cloud/edition.test-helpers";
import type { MyOrganization } from "@/features/admin/domain/my-organization";
import { queryClient } from "@/lib/query-client";
import { jsonResponse } from "@/test/fetch";

const signinRedirect = vi.fn();

let accessToken = "";

function signInTo(organizationId: string) {
  accessToken = `h.${btoa(JSON.stringify({ sub: "u1", org: organizationId }))}.s`;
}

vi.mock("@/auth/session", () => ({
  AuthProvider: ({ children }: { children?: ReactNode }) => children,
  useAuth: () => ({
    isLoading: false,
    isAuthenticated: true,
    activeNavigator: undefined,
    user: { access_token: accessToken, profile: { sub: "u1" } },
    signinRedirect,
    signoutRedirect: vi.fn(),
    removeUser: vi.fn(),
    holdsRefusals: () => false,
    currentAccessToken: () => accessToken,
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
    .mockResolvedValue(jsonResponse({}, 404));
  localStorage.clear();
  sessionStorage.clear();
  mockUseMyOrganizations.mockReturnValue({
    data: [
      { id: "acme", name: "Acme", kind: "ENTERPRISE" },
      { id: "globex", name: "Globex", kind: "ENTERPRISE" },
    ],
    isError: false,
  });
});

afterEach(() => {
  fetchSpy.mockRestore();
});

describe("a mailed link that names an organization", () => {
  it("moves a tab signed in to another organization into the one it names", () => {
    // given
    signInTo("acme");
    window.history.pushState(
      {},
      "",
      "/communities/rust/sessions/42?org=globex",
    );

    // when
    renderApp();

    // then
    expect(screen.getByText("Signing in…")).toBeInTheDocument();
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email organization:globex",
      state: { returnTo: "/communities/rust/sessions/42?org=globex" },
    });
  });

  it("moves a tab on a settings page too", () => {
    // given
    signInTo("acme");
    window.history.pushState({}, "", "/settings/account?org=globex");

    // when
    renderApp();

    // then
    expect(signinRedirect).toHaveBeenCalledWith(
      expect.objectContaining({
        scope: "openid profile email organization:globex",
      }),
    );
  });

  it("drops the parameter once the tab is in that organization", async () => {
    // given
    signInTo("globex");
    window.history.pushState(
      {},
      "",
      "/communities/rust/sessions/42?week=2&org=globex",
    );

    // when
    renderApp();

    // then
    await waitFor(() => expect(window.location.search).toBe("?week=2"));
    expect(window.location.pathname).toBe("/communities/rust/sessions/42");
    expect(signinRedirect).not.toHaveBeenCalledWith(
      expect.objectContaining({
        scope: "openid profile email organization:globex",
      }),
    );
  });
});

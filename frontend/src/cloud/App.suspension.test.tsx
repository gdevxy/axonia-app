import { act, screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { notifyOrganizationOffline } from "@/auth/token";
import { renderApp } from "@/cloud/edition.test-helpers";

/**
 * SuspendedOrganizationGate is reachable in production only through the route table, and its own
 * unit test renders it directly - so deleting the mount used to break nothing. These render the
 * real App, which makes the mount itself the thing under test.
 *
 * Its own file rather than App.test.tsx's: that one is already at the 300-line lint cap, and the
 * mount is provable with a much smaller stub of the world than the routing suite needs.
 */

const signinRedirect = vi.fn();

vi.mock("@/auth/session", () => ({
  AuthProvider: ({ children }: { children?: ReactNode }) => children,
  useAuth: () => ({
    isLoading: false,
    isAuthenticated: true,
    activeNavigator: undefined,
    user: { access_token: "token", profile: { sub: "dev-user" } },
    signinRedirect,
    signoutRedirect: vi.fn(),
    removeUser: vi.fn(),
  }),
}));

const SUSPENDED_HEADING = /this organization’s account is suspended/i;

afterEach(() => {
  localStorage.clear();
});

describe("the suspended-organization gate is mounted on the route table", () => {
  it("replaces the authenticated app the moment the backend refuses for suspension", () => {
    // given - an ordinary signed-in screen, reached through the real route table
    window.history.pushState({}, "", "/no-such-page");
    renderApp();
    expect(
      screen.getByRole("heading", { name: "Page not found" }),
    ).toBeInTheDocument();

    // when - api-client reports the refusal exactly as it does in production
    act(() => {
      notifyOrganizationOffline("SUSPENDED");
    });

    // then - the named screen, and nothing of the app it replaced
    expect(
      screen.getByRole("heading", { name: SUSPENDED_HEADING }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("heading", { name: "Page not found" }),
    ).not.toBeInTheDocument();
  });

  it("leaves the app alone until a refusal actually arrives", () => {
    // given / when
    window.history.pushState({}, "", "/no-such-page");
    renderApp();

    // then
    expect(
      screen.queryByRole("heading", { name: SUSPENDED_HEADING }),
    ).not.toBeInTheDocument();
  });
});

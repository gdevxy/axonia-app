import { screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { renderApp } from "@/cloud/edition.test-helpers";
import { raiseCurtain } from "@/components/patterns/ceremony/curtain";

const signinRedirect = vi.fn();

const mockUseAuth = vi.fn(() => ({
  isLoading: false,
  isAuthenticated: false,
  activeNavigator: undefined,
  user: undefined,
  signinRedirect,
  signoutRedirect: vi.fn(),
  removeUser: vi.fn(),
}));

vi.mock("@/auth/session", () => ({
  AuthProvider: ({ children }: { children?: ReactNode }) => children,
  useAuth: () => mockUseAuth() as unknown,
}));

beforeEach(() => {
  sessionStorage.clear();
  signinRedirect.mockClear();
});

afterEach(() => {
  document.querySelector("[data-ceremony-curtain]")?.remove();
  window.history.pushState({}, "", "/");
});

describe("App auth gate for an anonymous visitor", () => {
  it("sends them to the Keycloak sign-in on an app route", () => {
    // given
    window.history.pushState({}, "", "/communities");

    // when
    renderApp();

    // then
    expect(screen.getByText(/signing in/i)).toBeInTheDocument();
    expect(signinRedirect).toHaveBeenCalledOnce();
  });

  it("shows them the marketing front door instead of a sign-in", () => {
    // given
    window.history.pushState({}, "", "/");

    // when
    renderApp();

    // then
    expect(
      screen.getByRole("heading", {
        name: /what a guild learns stays alive/i,
      }),
    ).toBeInTheDocument();
    expect(screen.queryByText(/signing in/i)).not.toBeInTheDocument();
    expect(signinRedirect).not.toHaveBeenCalled();
  });

  it("lifts a ceremony's arrival curtain, since no ceremony plays for them", () => {
    // given
    window.history.pushState({}, "", "/");
    raiseCurtain();

    // when
    renderApp();

    // then
    expect(document.querySelector("[data-ceremony-curtain]")).toBeNull();
  });
});

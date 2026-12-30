import { screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { renderApp } from "@/cloud/edition.test-helpers";

const renewOnce = vi.fn(() => Promise.resolve(null));

vi.mock("@/auth/core/session-client", () => ({
  renewOnce: () => renewOnce(),
  startLogin: vi.fn(),
  endSession: vi.fn(),
}));

afterEach(() => {
  vi.clearAllMocks();
  window.history.pushState({}, "", "/");
});

/**
 * The page a brokered sign-in test ends on is opened by someone the test just signed out, often in
 * a private window: there is no session to find, so asking the edge for one only logs a 401.
 */
describe("the sign-in test complete page", () => {
  it("never asks the edge for a session", async () => {
    // given
    window.history.pushState({}, "", "/sso-test-complete");

    // when
    renderApp();

    // then
    expect(
      await screen.findByRole("heading", { name: "Sign-in test complete" }),
    ).toBeInTheDocument();
    expect(renewOnce).not.toHaveBeenCalled();
  });

  it("never asks the edge for a session on the same page with a trailing slash", async () => {
    // given
    window.history.pushState({}, "", "/sso-test-complete/");

    // when
    renderApp();

    // then
    expect(
      await screen.findByRole("heading", { name: "Sign-in test complete" }),
    ).toBeInTheDocument();
    expect(renewOnce).not.toHaveBeenCalled();
  });

  it("leaves every other public page asking for one", async () => {
    // given
    window.history.pushState({}, "", "/legal/privacy");

    // when
    renderApp();

    // then
    await waitFor(() => expect(renewOnce).toHaveBeenCalled());
  });
});

import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { renderApp } from "@/cloud/edition.test-helpers";
import { queryClient } from "@/lib/query-client";
import {
  backendUnreachable,
  callsTo,
  holdNextCallTo,
} from "@/test/backend-unreachable";

vi.mock("@/auth/session", async () =>
  (await import("@/test/backend-unreachable")).signedInSession({
    sub: "dev-user",
  }),
);

const MEMBERSHIPS = "/me/organizations";

beforeEach(() => {
  queryClient.setDefaultOptions({ queries: { retry: false } });
});

afterEach(() => {
  queryClient.clear();
  vi.restoreAllMocks();
  window.history.pushState({}, "", "/");
});

function visit(path: string) {
  window.history.pushState({}, "", path);
  renderApp();
}

function settle() {
  return new Promise((resolve) => setTimeout(resolve, 200));
}

/** Holds the retry of the memberships open, asserts the failure stays with its button pending,
 *  then answers it. */
async function retryMemberships(
  fetch: ReturnType<typeof backendUnreachable>,
  message: string,
) {
  const answer = holdNextCallTo(fetch, MEMBERSHIPS);
  await userEvent.click(screen.getByRole("button", { name: "Try again" }));
  await waitFor(() => {
    expect(callsTo(fetch, MEMBERSHIPS)).toBe(2);
  });
  expect(screen.getByRole("alert")).toHaveTextContent(message);
  expect(screen.getByRole("button", { name: "Try again" })).toHaveAttribute(
    "data-pending",
    "true",
  );
  answer([]);
}

describe("Cloud for a member signed in without an organization, with the backend down", () => {
  it.each(["/discover", "/communities"])(
    "says at %s that the organizations could not load, asking once, rather than looping",
    async (path) => {
      // given
      const fetch = backendUnreachable();

      // when
      visit(path);

      // then
      expect(await screen.findByRole("alert")).toHaveTextContent(
        "Could not load this account’s organizations.",
      );
      await settle();
      expect(callsTo(fetch, MEMBERSHIPS)).toBe(1);
      expect(screen.queryByText("Signing in…")).not.toBeInTheDocument();
    },
  );

  it("opens the lobby once the organizations answer to Try again", async () => {
    // given
    const fetch = backendUnreachable();
    visit("/discover");
    await screen.findByRole("alert");

    // when
    await retryMemberships(
      fetch,
      "Could not load this account’s organizations.",
    );

    // then
    expect(
      await screen.findByText("Could not load the directory."),
    ).toBeVisible();
    expect(
      screen.queryByText("Could not load this account’s organizations."),
    ).not.toBeInTheDocument();
  });

  it("says an agent's request could not load, without asking again by itself", async () => {
    // given
    const fetch = backendUnreachable();

    // when
    visit("/oauth/authorize?client_id=x");

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not load this request.",
    );
    await settle();
    expect(callsTo(fetch, MEMBERSHIPS)).toBe(1);
    expect(screen.getByRole("button", { name: "Try again" })).toBeEnabled();
  });

  it("goes on with an agent's request once the organizations answer to Try again", async () => {
    // given
    const fetch = backendUnreachable();
    visit("/oauth/authorize?client_id=x");
    await screen.findByRole("alert");

    // when
    await retryMemberships(fetch, "Could not load this request.");

    // then
    expect(
      await screen.findByText("Agents need an organization."),
    ).toBeVisible();
  });
});

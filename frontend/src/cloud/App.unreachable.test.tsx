import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { renderApp } from "@/cloud/edition.test-helpers";
import { queryClient } from "@/lib/query-client";
import {
  backendUnreachable,
  callsTo,
  CURRENT_ORGANIZATION,
  currentOrganization,
  holdNextCallTo,
} from "@/test/backend-unreachable";

vi.mock("@/auth/session", async () =>
  (await import("@/test/backend-unreachable")).signedInSession({
    sub: "dev-user",
    org: "default",
  }),
);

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

describe("Cloud with only the organization and permissions answering", () => {
  it("says the company login could not load, offering to try again and nothing to add", async () => {
    // given
    backendUnreachable({
      [CURRENT_ORGANIZATION]: currentOrganization(),
      "/access/me": { permissions: ["sso:read", "sso:write"] },
    });

    // when
    visit("/settings/organization/login-methods");

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not load the company login.",
    );
    expect(screen.getByRole("button", { name: "Try again" })).toBeEnabled();
    expect(
      screen.queryByRole("button", { name: "Add connection" }),
    ).not.toBeInTheDocument();
    expect(screen.queryByText(/Reload to try again/)).not.toBeInTheDocument();
  });

  it("names the hub's organization in the settings rail when its community could not load", async () => {
    // given
    backendUnreachable({
      [CURRENT_ORGANIZATION]: currentOrganization("HUB"),
      "/access/me": { permissions: [] },
    });

    // when
    visit("/settings/account/profile");

    // then
    expect(
      await screen.findAllByLabelText("Organization: Axonia"),
    ).not.toHaveLength(0);
  });

  it.each([
    [
      "/settings/account/sessions",
      "Signed-in sessions",
      "Could not load the sessions.",
    ],
    ["/settings/account/ring", "Avatar ring", "Could not load the ring."],
  ])(
    "says %s could not load, with a way to try again",
    async (path, heading, message) => {
      // given
      backendUnreachable({
        [CURRENT_ORGANIZATION]: currentOrganization(),
        "/access/me": { permissions: [] },
      });

      // when
      visit(path);

      // then
      expect(await screen.findByText(message)).toBeVisible();
      expect(
        screen.getByRole("heading", { level: 1, name: heading }),
      ).toBeVisible();
      expect(screen.getByRole("button", { name: "Try again" })).toBeEnabled();
    },
  );

  it("says an agent's request could not load, offering to try again", async () => {
    // given
    backendUnreachable({
      [CURRENT_ORGANIZATION]: currentOrganization(),
      "/access/me": { permissions: [] },
    });

    // when
    visit("/oauth/authorize?client_id=x");

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not load this request.",
    );
    expect(screen.getByRole("button", { name: "Try again" })).toBeEnabled();
  });
});

describe("Cloud for a hub member whose memberships read fails", () => {
  it("keeps the lobby at /discover, the account-wide failure being for an organization-less session only", async () => {
    // given
    backendUnreachable({
      [CURRENT_ORGANIZATION]: currentOrganization("HUB"),
      "/access/me": { permissions: [] },
    });

    // when
    visit("/discover");

    // then
    expect(
      await screen.findByText("Could not load the directory."),
    ).toBeVisible();
    expect(
      screen.queryByText("Could not load this account’s organizations."),
    ).not.toBeInTheDocument();
    expect(window.location.pathname).toBe("/discover");
  });
});

describe("Cloud privacy with the data rights read failing", () => {
  const DATA_RIGHTS = "/me/data-rights";
  const PRIVACY_FAILED = "Could not load the privacy settings.";

  it("says the settings could not load under the Privacy heading, rather than leaving", async () => {
    // given
    const fetch = backendUnreachable({
      [CURRENT_ORGANIZATION]: currentOrganization(),
      "/access/me": { permissions: [] },
    });

    // when
    visit("/settings/account/privacy");

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(PRIVACY_FAILED);
    expect(
      screen.getByRole("heading", { level: 1, name: "Privacy" }),
    ).toBeVisible();
    expect(screen.getByRole("button", { name: "Try again" })).toBeEnabled();
    expect(window.location.pathname).toBe("/settings/account/privacy");
    const asked = callsTo(fetch, DATA_RIGHTS);
    await new Promise((resolve) => setTimeout(resolve, 200));
    expect(callsTo(fetch, DATA_RIGHTS)).toBe(asked);
  });

  it("opens privacy once the data rights answer to Try again", async () => {
    // given
    const fetch = backendUnreachable({
      [CURRENT_ORGANIZATION]: currentOrganization(),
      "/access/me": { permissions: [] },
    });
    visit("/settings/account/privacy");
    await screen.findByRole("alert");
    const asked = callsTo(fetch, DATA_RIGHTS);
    const answer = holdNextCallTo(fetch, DATA_RIGHTS);

    // when
    await userEvent.click(screen.getByRole("button", { name: "Try again" }));

    // then
    await waitFor(() => {
      expect(callsTo(fetch, DATA_RIGHTS)).toBe(asked + 1);
    });
    expect(screen.getByRole("button", { name: "Try again" })).toHaveAttribute(
      "data-pending",
      "true",
    );
    answer({ ownsAccount: true, canExport: true });
    expect(
      await screen.findByRole("heading", { name: "Download my data" }),
    ).toBeVisible();
    expect(screen.queryByText(PRIVACY_FAILED)).not.toBeInTheDocument();
    expect(window.location.pathname).toBe("/settings/account/privacy");
  });
});

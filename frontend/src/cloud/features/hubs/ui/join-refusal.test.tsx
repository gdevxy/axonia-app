import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import {
  lastOrganizationId,
  setStoredActiveOrganizationId,
  storedActiveOrganizationId,
} from "@/auth/active-organization";
import { renderApp } from "@/cloud/edition.test-helpers";
import { noticeStore } from "@/components/ui/notice-queue";
import { ApiError } from "@/lib/api-client";
import { queryClient } from "@/lib/query-client";
import { stubFetchRoutes } from "@/test/fetch-routes";

import { httpHubsGateway } from "../adapters/http-hubs-gateway";

const signinRedirect = vi.hoisted(() => vi.fn(() => Promise.resolve()));

vi.mock("@/auth/session", () => ({
  AuthProvider: ({ children }: { children?: ReactNode }) => children,
  useAuth: () => ({
    isAuthenticated: true,
    signinRedirect,
    user: {
      access_token: `h.${btoa('{"sub":"bob"}')}.s`,
      profile: { sub: "bob" },
    },
  }),
}));
vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: () => ({ data: [] }),
}));
vi.mock("../adapters/http-hubs-gateway", () => ({
  httpHubsGateway: {
    directory: vi.fn(),
    preview: vi.fn(),
    invitePreview: vi.fn(),
    join: vi.fn(),
    acceptInvite: vi.fn(),
  },
}));
vi.mock("./LobbyTopbar", () => ({ LobbyTopbar: () => null }));
vi.mock("./CreateHubDialog", () => ({ CreateHubDialog: () => null }));

const gateway = vi.mocked(httpHubsGateway);
const REMOVED =
  "An Owner removed this account. Only an Owner can let it back in.";

const RUST = {
  id: "hub-1",
  address: "rust",
  name: "Rust",
  tagline: null,
  memberCount: 12,
  badgeUrl: null,
  accentColor: null,
};

function refusingWith(code: string, status = 403) {
  const refusal = new ApiError(status, "the server's own words", code);
  gateway.join.mockRejectedValue(refusal);
  gateway.acceptInvite.mockRejectedValue(refusal);
}

/** The whole app, so that a refusal is only seen where the app itself shows it. */
function visit(path: string) {
  window.history.pushState({}, "", path);
  renderApp();
}

const press = async (name: string) =>
  userEvent.click(await screen.findByRole("button", { name }));

beforeEach(() => {
  vi.clearAllMocks();
  gateway.directory.mockResolvedValue([RUST]);
  gateway.preview.mockResolvedValue(RUST);
  gateway.invitePreview.mockResolvedValue({
    ...RUST,
    inviterName: null,
    kind: "HUB",
    communityName: null,
  });
  stubFetchRoutes({});
});

afterEach(() => {
  queryClient.clear();
  localStorage.clear();
  noticeStore.clear();
  vi.restoreAllMocks();
  window.history.pushState({}, "", "/");
});

describe("joining after a removal", () => {
  it.each([
    ["/invite/abc", "Accept invitation"],
    ["/c/rust", "Join this community"],
    ["/discover", "Join in one click"],
  ])("is refused with the reason from %s", async (path, action) => {
    // given
    refusingWith("removed_from_organization");
    visit(path);

    // when
    await press(action);

    // then
    expect(await screen.findByText(REMOVED)).toBeInTheDocument();
    expect(signinRedirect).not.toHaveBeenCalled();
  });

  it.each([
    ["/invite/abc", "Accept invitation", "membership_ended", 403],
    ["/c/rust", "Join this community", "membership_ended", 403],
    ["/invite/abc", "Accept invitation", "unknown_organization", 401],
    ["/c/rust", "Join this community", "unknown_organization", 401],
  ])(
    "comes back to %s without the lost organization (%s, %s)",
    async (returnTo, action, code, status) => {
      // given
      setStoredActiveOrganizationId("northwind");
      localStorage.setItem("axonia.last-organization", "northwind");
      refusingWith(code, status);
      visit(returnTo);

      // when
      await press(action);

      // then
      expect(signinRedirect).toHaveBeenCalledExactlyOnceWith({
        scope: "openid profile email",
        state: { returnTo },
      });
      expect(storedActiveOrganizationId()).toBeUndefined();
      expect(lastOrganizationId()).toBeUndefined();
    },
  );

  it("adds no notice on Discover, which the ended screen replaces", async () => {
    // given
    refusingWith("membership_ended");
    visit("/discover");

    // when
    await press("Join in one click");

    // then
    await waitFor(() =>
      expect(
        screen.getByRole("button", { name: "Join in one click" }),
      ).toBeEnabled(),
    );
    expect(gateway.join).toHaveBeenCalledOnce();
    expect(
      screen.queryByText("the server's own words"),
    ).not.toBeInTheDocument();
  });
});

describe("joining what has gone", () => {
  it.each([
    [
      "/invite/abc",
      "Accept invitation",
      "This invite link is invalid or has expired.",
    ],
    ["/c/rust", "Join this community", "This community no longer exists."],
    ["/discover", "Join in one click", "This community no longer exists."],
  ])("says so from %s", async (path, action, reason) => {
    // given
    refusingWith("not_found", 404);
    visit(path);

    // when
    await press(action);

    // then
    expect(await screen.findByText(reason)).toBeInTheDocument();
    expect(
      screen.queryByText("the server's own words"),
    ).not.toBeInTheDocument();
  });
});

it("says why the community preview refuses a join that conflicts otherwise", async () => {
  // given
  refusingWith("organization_full", 409);
  visit("/c/rust");

  // when
  await press("Join this community");

  // then
  expect(await screen.findByRole("alert")).toHaveTextContent(
    "the server's own words",
  );
  expect(signinRedirect).not.toHaveBeenCalled();
});

describe("joining while signing in is not ready", () => {
  const BUSY =
    "This membership is saved, but signing in is not ready yet. Try again in a moment.";
  const DOORS = [
    ["/invite/abc", "Accept invitation", "acceptInvite"],
    ["/c/rust", "Join this community", "join"],
    ["/discover", "Join in one click", "join"],
  ] as const;
  const busy = () => new ApiError(503, BUSY, "identity_provider_busy");
  const alreadyIn = () =>
    new ApiError(409, "Already a member of this hub", "ALREADY_MEMBER");

  const entered = () =>
    waitFor(() =>
      expect(signinRedirect).toHaveBeenCalledExactlyOnceWith({
        scope: "openid profile email organization:hub-1",
        state: { returnTo: "/" },
      }),
    );

  it.each(DOORS)(
    "says just that from %s and keeps the button",
    async (path, action, call) => {
      // given
      gateway[call].mockRejectedValue(busy());
      visit(path);

      // when
      await press(action);

      // then
      expect(await screen.findByText(BUSY)).toBeVisible();
      expect(screen.getByRole("button", { name: action })).toBeEnabled();
      expect(screen.queryByText(/fail|could not/i)).not.toBeInTheDocument();
      expect(signinRedirect).not.toHaveBeenCalled();
    },
  );

  it.each(DOORS)(
    "goes in from %s on the next press, the membership being there already",
    async (path, action, call) => {
      // given
      gateway[call]
        .mockRejectedValueOnce(busy())
        .mockRejectedValueOnce(alreadyIn());
      visit(path);
      await press(action);
      await screen.findByText(BUSY);

      // when
      await press(action);

      // then
      await entered();
      expect(screen.queryByText(/already a member/i)).not.toBeInTheDocument();
    },
  );

  it.each(DOORS)(
    "goes in from %s when the next press is a first join",
    async (path, action, call) => {
      // given
      gateway[call]
        .mockRejectedValueOnce(busy())
        .mockResolvedValueOnce({ ...RUST, kind: "HUB" } as never);
      visit(path);
      await press(action);
      await screen.findByText(BUSY);

      // when
      await press(action);

      // then
      await entered();
    },
  );
});

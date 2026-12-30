import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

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

function refusingWith(code: string) {
  const refusal = new ApiError(403, "the server's own words", code);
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
  gateway.invitePreview.mockResolvedValue({ ...RUST, inviterName: null });
  stubFetchRoutes({});
});

afterEach(() => {
  queryClient.clear();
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
    ["/invite/abc", "Accept invitation"],
    ["/c/rust", "Join this community"],
  ])(
    "signs in without the ended organization and comes back to %s",
    async (returnTo, action) => {
      // given
      refusingWith("membership_ended");
      visit(returnTo);

      // when
      await press(action);

      // then
      expect(signinRedirect).toHaveBeenCalledExactlyOnceWith({
        scope: "openid profile email",
        state: { returnTo },
      });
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

import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { pendingCeremony } from "@/features/community/api/ceremony-handoff";
import { jsonResponse, urlOf } from "@/test/fetch";
import { stubFetchRoutes } from "@/test/fetch-routes";
import { renderInQueryClient } from "@/test/query-client";
import { ThemeProvider } from "@/theme/ThemeProvider";

import { InvitePage } from "./InvitePage";

const { auth } = vi.hoisted(() => ({
  auth: {
    isAuthenticated: true,
    signinRedirect: vi.fn(() => Promise.resolve()),
  },
}));
vi.mock("@/auth/session", () => ({ useAuth: () => auth }));

const PREVIEW = "/public/invites/abc";
const ACCEPT = "POST /axonia/invites/abc/accept";
const MINE = "/axonia/me/organizations";

const NORTHWIND = {
  id: "northwind-id",
  address: null,
  name: "Northwind",
  tagline: null,
  memberCount: null,
  badgeUrl: null,
  accentColor: null,
  inviterName: "Ada",
  kind: "ENTERPRISE",
  communityName: "Platform Guild",
};
const JOINED = {
  id: "northwind-id",
  address: null,
  name: "Northwind",
  visibility: null,
  tagline: null,
  memberCount: null,
  kind: "ENTERPRISE",
  communitySlug: "platform-guild",
};
const INSIDE = [{ id: "northwind-id", name: "Northwind", kind: "ENTERPRISE" }];

function visit(routes: Record<string, unknown>, community?: string) {
  const spy = stubFetchRoutes({
    [PREVIEW]: NORTHWIND,
    [ACCEPT]: JOINED,
    [MINE]: [],
    ...routes,
  });
  renderInQueryClient(
    <ThemeProvider>
      <MemoryRouter>
        <InvitePage code="abc" community={community} />
      </MemoryRouter>
    </ThemeProvider>,
  );
  return spy;
}

const press = async (name: string) =>
  userEvent.click(await screen.findByRole("button", { name }));

const enteredAt = (returnTo: string) =>
  expect(auth.signinRedirect).toHaveBeenCalledExactlyOnceWith({
    scope: "openid profile email organization:northwind-id",
    state: { returnTo },
  });

beforeEach(() => {
  auth.isAuthenticated = true;
  auth.signinRedirect.mockClear();
  localStorage.clear();
  sessionStorage.clear();
});

afterEach(() => vi.restoreAllMocks());

describe("an invitation into a company", () => {
  it("names company, inviter and community", async () => {
    // when
    const spy = visit({}, "platform-guild");

    // then
    expect(
      await screen.findByRole("heading", { name: "Northwind" }),
    ).toBeVisible();
    expect(
      screen.getByText("Invitation from Ada to join this company"),
    ).toBeVisible();
    expect(screen.getByText("Platform Guild")).toBeVisible();
    expect(screen.queryByText(/member/)).not.toBeInTheDocument();
    expect(urlOf(spy.mock.calls[0]?.[0])).toContain(
      "/public/invites/abc?community=platform-guild",
    );
  });

  it("shows a dead link like an unknown one", async () => {
    // when
    visit({ [PREVIEW]: jsonResponse({}, 404) }, "platform-guild");

    // then
    expect(await screen.findByRole("heading")).toHaveTextContent(
      "This invite link is invalid or has expired.",
    );
    expect(screen.queryByText(/platform/i)).not.toBeInTheDocument();
  });

  it("lands in the community the link names", async () => {
    // given
    const spy = visit({}, "platform-guild");

    // when
    await press("Accept invitation");

    // then
    await vi.waitFor(() => enteredAt("/communities/platform-guild"));
    expect(pendingCeremony("platform-guild")).toBe("welcome");
    expect(spy.mock.calls.map(([input]) => urlOf(input))).toContainEqual(
      expect.stringContaining("/accept?community=platform-guild"),
    );
  });

  it("lands in the lobby when the link names none", async () => {
    // given
    visit({
      [PREVIEW]: { ...NORTHWIND, communityName: null },
      [ACCEPT]: { ...JOINED, communitySlug: null },
    });

    // when
    await press("Accept invitation");

    // then
    await vi.waitFor(() => enteredAt("/"));
    expect(screen.queryByText(/Community:/)).not.toBeInTheDocument();
  });

  it("lets somebody inside join the community it names", async () => {
    // given
    visit({ [MINE]: INSIDE }, "platform-guild");

    // when
    await press("Join this community");

    // then
    await vi.waitFor(() => enteredAt("/communities/platform-guild"));
  });

  it("takes a member of both straight to the community", async () => {
    // given
    visit(
      {
        [MINE]: INSIDE,
        [ACCEPT]: jsonResponse({ code: "ALREADY_MEMBER" }, 409),
      },
      "platform-guild",
    );

    // when
    await press("Join this community");

    // then
    await vi.waitFor(() => enteredAt("/communities/platform-guild"));
  });

  it("only offers the way in when a community it names is gone", async () => {
    // when
    visit(
      { [MINE]: INSIDE, [PREVIEW]: { ...NORTHWIND, communityName: null } },
      "archived",
    );

    // then
    expect(
      await screen.findByRole("button", { name: "Enter this company" }),
    ).toBeVisible();
  });

  it("keeps the community through the sign-in", async () => {
    // given
    auth.isAuthenticated = false;
    visit({}, "platform-guild");

    // when
    await press("Sign in with Google/GitHub to join");

    // then
    expect(auth.signinRedirect).toHaveBeenCalledWith({
      state: { returnTo: "/invite/abc?community=platform-guild" },
    });
  });
});

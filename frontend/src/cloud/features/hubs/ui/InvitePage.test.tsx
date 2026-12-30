import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";
import { pendingCeremony } from "@/features/community/api/ceremony-handoff";
import { ApiError } from "@/lib/api-client";
import { ThemeProvider } from "@/theme/ThemeProvider";

import { useAcceptInvite, useInvitePreview } from "../api/use-invites";
import { InvitePage } from "./InvitePage";

const { enterOrganizationMock, openHubMock, signinRedirect, acceptMutate } =
  vi.hoisted(() => ({
    enterOrganizationMock: vi.fn(),
    openHubMock: vi.fn(),
    signinRedirect: vi.fn(),
    acceptMutate: vi.fn(),
  }));

let authenticated = false;

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ isAuthenticated: authenticated, signinRedirect }),
}));

vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: vi.fn(),
}));

vi.mock("../api/use-invites", () => ({
  useInvitePreview: vi.fn(),
  useAcceptInvite: vi.fn(),
}));

vi.mock("./enter-hub", () => ({ openHub: openHubMock }));

vi.mock("@/auth/enter-organization", () => ({
  enterOrganization: enterOrganizationMock,
}));

const mockUseMyOrganizations = vi.mocked(useMyOrganizations);
const mockUseInvitePreview = vi.mocked(useInvitePreview);
const mockUseAcceptInvite = vi.mocked(useAcceptInvite);

const CODE = "aB3xK9pQ2fZ";

const rustHub = {
  id: "rust-hub-id",
  address: null,
  name: "Rust Hub",
  tagline: null,
  memberCount: 42,
  badgeUrl: null,
  accentColor: null,
  inviterName: "Ada",
};

function page(code: string) {
  return (
    <ThemeProvider>
      <MemoryRouter>
        <InvitePage code={code} />
      </MemoryRouter>
    </ThemeProvider>
  );
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
  authenticated = false;
  mockUseMyOrganizations.mockReturnValue({ data: undefined } as never);
  mockUseInvitePreview.mockReturnValue({
    data: rustHub,
    isPending: false,
    error: null,
  } as never);
  mockUseAcceptInvite.mockReturnValue({
    mutate: acceptMutate,
    isPending: false,
  } as never);
});

describe("InvitePage", () => {
  it("renders the inviter line and card for a valid code", () => {
    // given - a valid invite with a named inviter

    // when
    render(page(CODE));

    // then
    expect(
      screen.getByText("Invitation from Ada to join this community"),
    ).toBeInTheDocument();
    expect(screen.getByText("Rust Hub")).toBeInTheDocument();
    expect(screen.getByText("42 members")).toBeInTheDocument();
  });

  it("falls back to a neutral line when inviterName is null", () => {
    // given - the invite carries no inviter name
    mockUseInvitePreview.mockReturnValue({
      data: { ...rustHub, inviterName: null },
      isPending: false,
      error: null,
    } as never);

    // when
    render(page(CODE));

    // then
    expect(
      screen.getByText("An invitation to join this community"),
    ).toBeInTheDocument();
  });

  it("shows a neutral invalid message and leaks no community identity for a dead code", () => {
    // given - the preview query errors (unknown, revoked, expired or exhausted code)
    mockUseInvitePreview.mockReturnValue({
      data: undefined,
      isPending: false,
      error: new ApiError(404, "Not found"),
    } as never);

    // when
    render(page("dead-code"));

    // then
    expect(
      screen.getByText("This invite link is invalid or has expired."),
    ).toBeInTheDocument();
    // "/" is the one public landing a logged-out recipient can reach; "/discover"
    // is behind AuthGuard and would bounce them to sign-in.
    expect(screen.getByRole("link", { name: "Go to axonia" })).toHaveAttribute(
      "href",
      "/",
    );
    // Absence of identity, not just absence of one string: no name, no
    // inviter, no member count, and no heading but the message itself.
    expect(screen.queryByText("Rust Hub")).not.toBeInTheDocument();
    expect(screen.queryByText(/Ada/)).not.toBeInTheDocument();
    expect(screen.queryByText("42 members")).not.toBeInTheDocument();
    expect(screen.getByRole("heading")).toHaveTextContent(
      "This invite link is invalid or has expired.",
    );
    expect(document.title).toBe("axonia");
  });

  it("starts a returnTo login for an anonymous visitor", async () => {
    // given - anonymous visitor holding a valid invite link
    render(page(CODE));

    // when
    await user.click(
      screen.getByRole("button", {
        name: "Sign in with Google/GitHub to join",
      }),
    );

    // then
    expect(signinRedirect).toHaveBeenCalledWith({
      state: { returnTo: `/invite/${CODE}` },
    });
  });

  it("accepts and enters for an authenticated non-member", async () => {
    // given - authenticated visitor who is not yet a member; accept succeeds
    authenticated = true;
    acceptMutate.mockImplementation(
      (
        _code: string,
        { onSuccess }: { onSuccess: (h: typeof rustHub) => void },
      ) => {
        onSuccess(rustHub);
      },
    );
    render(page(CODE));

    // when
    await user.click(screen.getByRole("button", { name: "Accept invitation" }));

    // then
    expect(acceptMutate).toHaveBeenCalledWith(CODE, expect.any(Object));
    expect(enterOrganizationMock).toHaveBeenCalledWith(
      { isAuthenticated: true, signinRedirect },
      "rust-hub-id",
    );
    expect(pendingCeremony(rustHub.id)).toBe("welcome");
  });

  it("offers Enter instead of Accept to a visitor already a member of the hub", async () => {
    // given - authenticated visitor whose organizations already include rust-hub
    authenticated = true;
    mockUseMyOrganizations.mockReturnValue({
      data: [{ id: "rust-hub-id", name: "Rust Hub" }],
    } as never);
    render(page(CODE));

    // when
    await user.click(
      screen.getByRole("button", { name: "Enter this community" }),
    );

    // then - no accept call: straight in via the shared open mechanism
    expect(
      screen.queryByRole("button", { name: "Accept invitation" }),
    ).not.toBeInTheDocument();
    expect(acceptMutate).not.toHaveBeenCalled();
    expect(openHubMock).toHaveBeenCalledWith(
      { isAuthenticated: true, signinRedirect },
      expect.any(Function),
      "rust-hub-id",
    );
  });

  it("enters directly when the API says already a member on accept", async () => {
    // given - authenticated visitor; accept fails with 409 ALREADY_MEMBER
    authenticated = true;
    acceptMutate.mockImplementation(
      (_code: string, { onError }: { onError: (cause: unknown) => void }) => {
        onError(new ApiError(409, "Already a member", "ALREADY_MEMBER"));
      },
    );
    render(page(CODE));

    // when
    await user.click(screen.getByRole("button", { name: "Accept invitation" }));

    // then - the desired end state holds: enter, don't error
    expect(enterOrganizationMock).toHaveBeenCalledWith(
      { isAuthenticated: true, signinRedirect },
      "rust-hub-id",
    );
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
    expect(pendingCeremony(rustHub.id)).toBeNull();
  });

  // The backend refuses accept whenever the visitor's own active Organization is offline,
  // which has nothing to do with Rust Hub - a healthy, unrelated community. The message must
  // therefore name the visitor's own account, never echo ApiError.message's "This Organization
  // is suspended/closed", which reads as an accusation against the hub's card right above it.
  it.each([
    [
      "organization_suspended",
      "This Organization is suspended.",
      "This axonia account is suspended. Switch to another organization to accept this invitation.",
    ],
    [
      "organization_closed",
      "This Organization is closed.",
      "This axonia account is closed. Switch to another organization to accept this invitation.",
    ],
  ])(
    "blames the visitor's own account, not the hub, on %s",
    async (code, backendDetail, expectedMessage) => {
      // given - authenticated visitor whose own active Organization is offline
      authenticated = true;
      acceptMutate.mockImplementation(
        (_code: string, { onError }: { onError: (cause: unknown) => void }) => {
          onError(new ApiError(403, backendDetail, code));
        },
      );
      render(page(CODE));

      // when
      await user.click(
        screen.getByRole("button", { name: "Accept invitation" }),
      );

      // then
      expect(screen.getByRole("alert")).toHaveTextContent(expectedMessage);
      expect(enterOrganizationMock).not.toHaveBeenCalled();
    },
  );

  it("shows the error and does not enter when accept fails for a reason other than already-a-member", async () => {
    // given - authenticated visitor; accept fails with a non-409 error
    authenticated = true;
    acceptMutate.mockImplementation(
      (_code: string, { onError }: { onError: (cause: unknown) => void }) => {
        onError(new ApiError(500, "boom"));
      },
    );
    render(page(CODE));

    // when
    await user.click(screen.getByRole("button", { name: "Accept invitation" }));

    // then - the error surfaces and the visitor is not let in
    expect(screen.getByRole("alert")).toHaveTextContent("boom");
    expect(enterOrganizationMock).not.toHaveBeenCalled();
  });
});

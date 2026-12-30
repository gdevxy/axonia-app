import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";
import { pendingCeremony } from "@/features/community/api/ceremony-handoff";
import { ApiError } from "@/lib/api-client";
import { ThemeProvider } from "@/theme/ThemeProvider";

import { useHubPreview } from "../api/use-hub-preview";
import { useJoinHub } from "../api/use-join-hub";
import { HubPreviewPage } from "./HubPreviewPage";

const { enterOrganizationMock, openHubMock, signinRedirect, joinMutate } =
  vi.hoisted(() => ({
    enterOrganizationMock: vi.fn(),
    openHubMock: vi.fn(),
    signinRedirect: vi.fn(),
    joinMutate: vi.fn(),
  }));

let authenticated = false;

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ isAuthenticated: authenticated, signinRedirect }),
}));

vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: vi.fn(),
}));

vi.mock("../api/use-hub-preview", () => ({
  useHubPreview: vi.fn(),
}));

vi.mock("../api/use-join-hub", () => ({
  useJoinHub: vi.fn(),
}));

vi.mock("./enter-hub", () => ({ openHub: openHubMock }));

vi.mock("@/auth/enter-organization", () => ({
  enterOrganization: enterOrganizationMock,
}));

const mockUseMyOrganizations = vi.mocked(useMyOrganizations);
const mockUseHubPreview = vi.mocked(useHubPreview);
const mockUseJoinHub = vi.mocked(useJoinHub);

const rust = {
  id: "hub-1",
  address: "rust",
  name: "Rust Practitioners",
  tagline: "For Rustaceans everywhere",
  memberCount: 12,
  badgeUrl: null,
  accentColor: null,
};

function page(address: string) {
  return (
    <ThemeProvider>
      <MemoryRouter>
        <HubPreviewPage address={address} />
      </MemoryRouter>
    </ThemeProvider>
  );
}

function previewing(data: object, error: unknown = null) {
  mockUseHubPreview.mockReturnValue({
    data,
    isPending: false,
    error,
  } as never);
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
  authenticated = false;
  mockUseMyOrganizations.mockReturnValue({ data: undefined } as never);
  mockUseHubPreview.mockReturnValue({
    data: rust,
    isPending: false,
    error: null,
  } as never);
  mockUseJoinHub.mockReturnValue({
    mutate: joinMutate,
    isPending: false,
  } as never);
});

describe("HubPreviewPage", () => {
  it("renders public metadata to an anonymous visitor", () => {
    // given — anonymous visitor, a public hub

    // when
    render(page("rust"));

    // then
    expect(
      screen.getByRole("heading", { name: "Rust Practitioners" }),
    ).toBeInTheDocument();
    expect(screen.getByText("For Rustaceans everywhere")).toBeInTheDocument();
    expect(screen.getByText("12 members")).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: /sign in/i }),
    ).toBeInTheDocument();
  });

  it("starts a returnTo login for anonymous joiners", async () => {
    // given — anonymous visitor
    render(page("rust"));

    // when
    await user.click(screen.getByRole("button", { name: /sign in/i }));

    // then
    expect(signinRedirect).toHaveBeenCalledWith({
      state: { returnTo: "/c/rust" },
    });
  });

  it("joins and enters for an authenticated visitor", async () => {
    // given — authenticated non-member; the join mutation succeeds
    authenticated = true;
    joinMutate.mockImplementation(
      (_id: string, { onSuccess }: { onSuccess: (h: typeof rust) => void }) => {
        onSuccess(rust);
      },
    );
    render(page("rust"));

    // when
    await user.click(
      screen.getByRole("button", { name: "Join this community" }),
    );

    // then
    expect(joinMutate).toHaveBeenCalledWith("hub-1", expect.any(Object));
    expect(enterOrganizationMock).toHaveBeenCalledWith(
      { isAuthenticated: true, signinRedirect },
      "hub-1",
    );
    expect(pendingCeremony(rust.id)).toBe("welcome");
  });

  it("enters directly when the API says already a member", async () => {
    // given — authenticated visitor who is already a member; join returns 409
    authenticated = true;
    joinMutate.mockImplementation(
      (_id: string, { onError }: { onError: (cause: unknown) => void }) => {
        onError(new ApiError(409, "Already a member", "ALREADY_MEMBER"));
      },
    );
    render(page("rust"));

    // when
    await user.click(screen.getByRole("button", { name: /join/i }));

    // then
    expect(enterOrganizationMock).toHaveBeenCalledWith(
      { isAuthenticated: true, signinRedirect },
      "hub-1",
    );
    expect(pendingCeremony(rust.id)).toBeNull();
  });

  it("surfaces a non-membership join failure instead of entering", async () => {
    // given — authenticated visitor; the join call fails with a server error
    authenticated = true;
    joinMutate.mockImplementation(
      (_id: string, { onError }: { onError: (cause: unknown) => void }) => {
        onError(new ApiError(500, "Something broke"));
      },
    );
    render(page("rust"));

    // when
    await user.click(screen.getByRole("button", { name: /join/i }));

    // then — no silent re-enable: the failure is announced, and we stay put
    expect(enterOrganizationMock).not.toHaveBeenCalled();
    expect(screen.getByRole("alert")).toHaveTextContent("Something broke");
  });

  it("does not fetch the caller's organizations for an anonymous visitor", () => {
    // given — anonymous visitor (no token to authenticate the request)

    // when
    render(page("rust"));

    // then
    expect(mockUseMyOrganizations).toHaveBeenCalledWith({ enabled: false });
  });

  it("offers Enter instead of Join to a visitor who is already a member", async () => {
    // given — authenticated visitor whose organizations include this hub
    authenticated = true;
    mockUseMyOrganizations.mockReturnValue({
      data: [{ id: "hub-1", name: "Rust Practitioners" }],
    } as never);
    render(page("rust"));

    // when
    await user.click(
      screen.getByRole("button", { name: "Enter this community" }),
    );

    // then — no join call: straight in via the shared open mechanism
    expect(
      screen.queryByRole("button", { name: "Join this community" }),
    ).not.toBeInTheDocument();
    expect(joinMutate).not.toHaveBeenCalled();
    expect(openHubMock).toHaveBeenCalledWith(
      { isAuthenticated: true, signinRedirect },
      expect.any(Function),
      "hub-1",
    );
  });

  it("still offers Join to an authenticated non-member", () => {
    // given — authenticated visitor who belongs to other orgs only
    authenticated = true;
    mockUseMyOrganizations.mockReturnValue({
      data: [{ id: "go-guild", name: "Go Guild" }],
    } as never);

    // when
    render(page("rust"));

    // then
    expect(
      screen.getByRole("button", { name: "Join this community" }),
    ).toBeInTheDocument();
  });

  it("shows the not-found state for a private or unknown hub", () => {
    // given — the preview query errors with a 404 (unknown or private slug)
    mockUseHubPreview.mockReturnValue({
      data: undefined,
      isPending: false,
      error: new ApiError(404, "Not found"),
    } as never);

    // when
    render(page("ghost"));

    // then
    expect(
      screen.getByText("This community doesn't exist or is private."),
    ).toBeInTheDocument();
  });

  it("shows the community badge when set", () => {
    // given — the previewed hub carries a badge image
    previewing({ ...rust, badgeUrl: "https://cdn/badge.png" });

    // when
    render(page("rust"));

    // then
    expect(
      screen.getByRole("img", { name: "Rust Practitioners" }),
    ).toHaveAttribute("src", "https://cdn/badge.png");
  });

  it("falls back to accent-tinted initials without a badge", () => {
    // given — no badge, but an accent color to tint the monogram
    previewing({ ...rust, accentColor: "#1aa6a0" });

    // when
    render(page("rust"));

    // then
    expect(screen.getByText("RP")).toBeInTheDocument();
  });

  it("lets a refetch error win over a stale cached snapshot", () => {
    // given — the hub was fetched once, then turned private: the refetch errors
    // while the previous public snapshot is still in the cache (data AND error set)
    previewing(rust, new ApiError(404, "Not found"));

    // when
    render(page("rust"));

    // then — the not-found state renders, not the stale metadata
    expect(
      screen.getByText("This community doesn't exist or is private."),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("heading", { name: "Rust Practitioners" }),
    ).not.toBeInTheDocument();
  });
});

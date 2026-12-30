import { render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useCommunity } from "@/features/community/api/use-communities";
import { ChatChannelWarning } from "@/features/community/ui/ChatChannelWarning";
import { CommunityOverview } from "@/features/community/ui/CommunityOverview";
import { IdentityHero } from "@/features/community/ui/IdentityHero";

vi.mock("@/features/community/api/use-communities", () => ({
  useCommunity: vi.fn(),
}));
vi.mock("@/features/community/ui/IdentityHero", () => ({
  IdentityHero: vi.fn(() => <div>identity-hero</div>),
}));
vi.mock("@/features/community/ui/ChatChannelWarning", () => ({
  ChatChannelWarning: vi.fn(() => <div>chat-warning</div>),
}));
vi.mock("@/features/community/ui/home/GuildTime", () => ({
  GuildTime: () => <div>guild-time</div>,
}));
vi.mock("@/features/community/ui/LastSession", () => ({
  LastSession: () => <div>last-session</div>,
}));
vi.mock("@/features/community/ui/LibraryFeed", () => ({
  LibraryFeed: () => (
    <div>
      <h2>From the Library</h2>library-feed
    </div>
  ),
}));
vi.mock("@/features/community/ui/CommunityPulse", () => ({
  CommunityPulse: () => (
    <div>
      <h2>Community pulse</h2>community-pulse
    </div>
  ),
}));
vi.mock("@/features/community/ui/MostLovedFeed", () => ({
  MostLovedFeed: () => <div>most-loved-feed</div>,
}));
vi.mock("@/features/community/ui/TrendingTags", () => ({
  TrendingTags: () => <div>trending-tags</div>,
}));
vi.mock("@/features/community/ui/NewMembers", () => ({
  NewMembers: () => <div>new-members</div>,
}));

const activeCommunity = {
  id: 1,
  slug: "backend-guild",
  name: "Backend Guild",
  kindId: 1,
  kind: "Guild",
  description: "Patterns and practices.",
  status: "ACTIVE",
  memberCount: 120,
};

function renderOverview() {
  render(
    <MemoryRouter initialEntries={["/communities/backend-guild"]}>
      <Routes>
        <Route path="/communities/:slug" element={<CommunityOverview />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe("CommunityOverview", () => {
  beforeEach(() => {
    vi.mocked(useCommunity).mockReturnValue({
      errorUpdateCount: 0,
      data: activeCommunity,
    } as never);
  });

  it("composes the sessions through time, the last one, the feeds and the identity", () => {
    // when
    renderOverview();

    // then
    expect(screen.getByText("identity-hero")).toBeInTheDocument();
    expect(screen.getByText("guild-time")).toBeInTheDocument();
    expect(screen.getByText("last-session")).toBeInTheDocument();
    expect(screen.getByText("library-feed")).toBeInTheDocument();
    expect(screen.getByText("community-pulse")).toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "From the Library" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Community pulse" }),
    ).toBeInTheDocument();
  });

  it("puts the guild's own card right under its time, and the pulse last", () => {
    // when
    renderOverview();

    // then
    const words = document.body.textContent ?? "";
    const places = [
      "guild-time",
      "identity-hero",
      "chat-warning",
      "last-session",
      "library-feed",
      "most-loved-feed",
      "trending-tags",
      "new-members",
      "community-pulse",
    ].map((part) => words.indexOf(part));
    expect(places).not.toContain(-1);
    expect(places).toEqual([...places].sort((a, b) => a - b));
  });

  it("leads from the first screen to the guild's card", () => {
    // when
    renderOverview();

    // then
    const button = screen.getByRole("button", {
      name: "More about Backend Guild",
      hidden: true,
    });
    expect(
      button.compareDocumentPosition(screen.getByText("identity-hero")),
    ).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
  });

  it("passes the community and slug to the hero", () => {
    // when
    renderOverview();

    // then
    expect(vi.mocked(IdentityHero).mock.calls[0]?.[0]).toMatchObject({
      slug: "backend-guild",
      community: activeCommunity,
    });
  });

  it("gives the chat channel warning the community's slug", () => {
    // when
    renderOverview();

    // then
    expect(vi.mocked(ChatChannelWarning).mock.calls[0]?.[0]).toMatchObject({
      slug: "backend-guild",
    });
  });

  it("shows a loading state while fetching", () => {
    // given
    vi.mocked(useCommunity).mockReturnValue({
      errorUpdateCount: 0,
      data: undefined,
    } as never);

    // when
    renderOverview();

    // then
    expect(screen.getByText("Loading…")).toBeInTheDocument();
  });

  it("shows an error state when the community fails to load", () => {
    // given
    vi.mocked(useCommunity).mockReturnValue({
      errorUpdateCount: 1,
      isFetching: false,
      refetch: vi.fn(),
      data: undefined,
    } as never);

    // when
    renderOverview();

    // then
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load this community.",
    );
  });
});

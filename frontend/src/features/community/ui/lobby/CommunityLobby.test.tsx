import { act, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { handOffCeremony } from "@/features/community/api/ceremony-handoff";
import { useLobbySearch } from "@/features/community/api/use-lobby";
import {
  fullLobby,
  growing,
  joinedCallbacks,
  lobbyDefaults,
  lobbyState,
  mine,
  mutate,
  renderLobby,
} from "@/test/lobby-view";

vi.mock("@/features/community/api/use-lobby", () => ({
  useLobby: vi.fn(),
  useLobbyShelf: vi.fn(),
  useLobbySearch: vi.fn(),
  useShelfSlugs: () => new Map(),
}));
vi.mock("@/features/community/api/use-membership", () => ({
  useJoin: vi.fn(),
}));
vi.mock("@/features/identity/api/use-users", () => ({ useUsers: vi.fn() }));
vi.mock("@/features/strands/api/use-strands", () => ({
  useOrganizationRhythm: vi.fn(),
}));
vi.mock("@/features/community/api/ceremony-handoff", () => ({
  handOffCeremony: vi.fn(),
}));

const strandNames = () =>
  screen.queryByRole("navigation", { name: "Communities by sessions held" });

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  lobbyDefaults();
  user = userEvent.setup({ delay: null });
});

afterEach(() => {
  document.querySelector("[data-ceremony-curtain]")?.remove();
});

describe("CommunityLobby", () => {
  it("opens on what the organization held, then the search, then the shelves in their order", () => {
    // given
    lobbyState({ data: fullLobby() });

    // when
    renderLobby();

    // then
    const headings = screen.getAllByRole("heading", { level: 2 });
    const sequence = [
      screen.getByRole("heading", {
        level: 1,
        name: "7 sessions held, 2 communities, one memory",
      }),
      screen.getByRole("searchbox"),
      ...headings,
    ];
    sequence.slice(1).forEach((element, i) => {
      expect(
        (sequence.at(i)?.compareDocumentPosition(element) ?? 0) &
          Node.DOCUMENT_POSITION_FOLLOWING,
      ).toBeTruthy();
    });
    expect(headings.map((heading) => heading.textContent)).toEqual([
      "Joined",
      "Sessions this week",
      "Growing fast",
      "Every other community",
    ]);
  });

  it("names every community that met, each a link to it", () => {
    // given
    lobbyState({ data: fullLobby() });

    // when
    renderLobby();

    // then
    const links = within(strandNames()!).getAllByRole("link");
    expect(links.map((link) => link.getAttribute("href"))).toEqual([
      "/communities/community-1",
      "/communities/community-2",
    ]);
    expect(links[0]).toHaveTextContent("Backend Guild4 sessions");
  });

  it("says which community meets next", () => {
    // given
    const nextSession = {
      title: "Late events",
      scheduledAt: "2099-11-19T19:00:00Z",
      hasTime: true,
      zone: "Europe/Zurich",
    };
    lobbyState({
      data: fullLobby({
        shelves: [
          {
            key: "EXPLORE",
            items: [mine, { ...growing, nextSession }],
            hasMore: false,
          },
        ],
      }),
    });

    // when
    renderLobby();

    // then
    const line = screen.getByText(/^Coming up in/);
    expect(line).toHaveTextContent(/Data Guild: .* · Late events/);
    expect(within(line).getByRole("link")).toHaveAttribute(
      "href",
      "/communities/community-3",
    );
  });

  it("leaves starting a community to whoever may", () => {
    // given
    lobbyState({ data: fullLobby() });

    // when
    renderLobby(false);

    // then
    expect(
      screen.queryByRole("link", { name: "Start a community" }),
    ).not.toBeInTheDocument();
    expect(screen.getByRole("searchbox")).toBeInTheDocument();
  });

  it("collapses a small organization's discovery into one Explore grid", () => {
    // given
    lobbyState({
      data: fullLobby({
        shelves: [
          { key: "JOINED", items: [mine], hasMore: false },
          { key: "EXPLORE", items: [growing], hasMore: false },
        ],
      }),
    });

    // when
    renderLobby();

    // then
    expect(screen.getByRole("region", { name: "Explore" })).toBeInTheDocument();
  });

  it("joins from a card and departs to the welcome", async () => {
    // given
    lobbyState({ data: fullLobby() });
    renderLobby();
    const shelf = screen.getByRole("region", { name: "Every other community" });

    // when
    await user.click(within(shelf).getByRole("button", { name: /Join/ }));
    await act(async () => {
      await joinedCallbacks.get("community-1")?.();
    });

    // then
    expect(mutate).toHaveBeenCalledOnce();
    expect(handOffCeremony).toHaveBeenCalledWith("welcome", "community-1");
    expect(await screen.findByText("community home")).toBeInTheDocument();
  });

  it("trades the strands and shelves for the matches while searching", async () => {
    // given
    lobbyState({ data: fullLobby() });
    renderLobby();

    // when
    await user.type(screen.getByRole("searchbox"), "data");

    // then
    expect(strandNames()).toBeNull();
    expect(screen.queryByRole("region", { name: "Joined" })).toBeNull();
    expect(screen.getByRole("region", { name: "Matches" })).toBeInTheDocument();
    expect(useLobbySearch).toHaveBeenLastCalledWith("data");
  });

  it("restores the lobby when the search is cleared", async () => {
    // given
    lobbyState({ data: fullLobby() });
    renderLobby();
    await user.type(screen.getByRole("searchbox"), "data");

    // when
    await user.clear(screen.getByRole("searchbox"));

    // then
    expect(strandNames()).toBeInTheDocument();
    expect(screen.queryByRole("region", { name: "Matches" })).toBeNull();
  });
});

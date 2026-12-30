import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useShelfSlugs } from "@/features/community/api/use-lobby";
import { lobbyFixture } from "@/test/lobby-fixture";
import {
  fullLobby,
  lobbyDefaults,
  lobbyState,
  mockUseUsers,
  refetch,
  renderLobby,
} from "@/test/lobby-view";

vi.mock("@/features/community/api/use-lobby", () => ({
  useLobby: vi.fn(),
  useLobbyShelf: vi.fn(),
  useLobbySearch: vi.fn(),
  useShelfSlugs: vi.fn(),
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

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  lobbyDefaults();
  vi.mocked(useShelfSlugs).mockReturnValue(new Map());
  user = userEvent.setup({ delay: null });
});

describe("CommunityLobby, before and around its shelves", () => {
  it("shows the create hero and no shelves to an organization with no community", () => {
    // given
    lobbyState({ data: lobbyFixture() });

    // when
    renderLobby();

    // then
    expect(
      screen.getByRole("region", { name: "Start a community here" }),
    ).toBeInTheDocument();
    expect(screen.queryByRole("searchbox")).toBeNull();
    expect(screen.queryAllByRole("heading", { level: 2 })).toHaveLength(0);
  });

  it("resolves every face on the page through one directory read", () => {
    // given
    lobbyState({ data: fullLobby() });

    // when
    renderLobby();

    // then
    const reads = new Set(
      mockUseUsers.mock.calls
        .map(([ids]) => ids.join(","))
        .filter((ids) => ids !== ""),
    );
    expect([...reads]).toEqual(["bob,alice"]);
  });

  it("shows skeletons while the lobby loads", () => {
    // given
    lobbyState({});

    // when
    renderLobby();

    // then
    expect(screen.queryByRole("searchbox")).toBeNull();
    expect(screen.getByTestId("lobby-card-skeletons")).toBeInTheDocument();
  });

  it("offers to try again when the lobby fails to load", async () => {
    // given
    lobbyState({ errorUpdateCount: 1 });
    renderLobby();

    // when
    await user.click(screen.getByRole("button", { name: "Try again" }));

    // then
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load communities.",
    );
    expect(refetch).toHaveBeenCalled();
  });

  it("opens the threshold of the card clicked", async () => {
    // given
    lobbyState({ data: fullLobby() });
    renderLobby();

    // when
    await user.click(screen.getAllByRole("button", { name: "Data Guild" })[0]!);

    // then
    expect(
      screen.getByRole("dialog", { name: "Data Guild" }),
    ).toBeInTheDocument();
  });

  it("hands focus back to the card once its threshold closes", async () => {
    // given
    lobbyState({ data: fullLobby() });
    renderLobby();
    const card = screen.getAllByRole("button", { name: "Data Guild" })[0]!;
    await user.click(card);

    // when
    await user.keyboard("{Escape}");

    // then
    expect(screen.queryByRole("dialog")).toBeNull();
    await waitFor(() => expect(card).toHaveFocus());
  });

  it("never has a community's morph names worn twice, as its threshold opens and closes", async () => {
    // given: a guild no test above opens, since React complains about a name only once
    const complaints = vi.spyOn(console, "error").mockReturnValue();
    lobbyState({ data: fullLobby() });
    vi.mocked(useShelfSlugs).mockReturnValue(
      new Map([["OTHERS", ["community-1"]]]),
    );
    renderLobby();

    // when
    await user.click(
      screen.getAllByRole("button", { name: "Backend Guild" })[0]!,
    );
    await user.keyboard("{Escape}");
    await user.click(
      screen.getAllByRole("button", { name: "Backend Guild" })[0]!,
    );

    // then
    expect(screen.getByRole("dialog", { name: "Backend Guild" })).toBeVisible();
    expect(
      complaints.mock.calls.filter(([text]) =>
        String(text).includes("<ViewTransition name"),
      ),
    ).toEqual([]);
    complaints.mockRestore();
  });
});

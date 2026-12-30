import { render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useLobby } from "@/features/community/api/use-lobby";
import type { LobbyShelfKey } from "@/features/community/domain/lobby";

import { CommunitiesCoffee } from "./CommunitiesCoffee";

vi.mock("@/features/community/api/use-lobby", () => ({ useLobby: vi.fn() }));

function lobbyHolds(keys: ReadonlyArray<LobbyShelfKey> | undefined) {
  vi.mocked(useLobby).mockReturnValue({
    data: keys && {
      billboard: [],
      shelves: keys.map((key) => ({ key, items: [], hasMore: false })),
    },
  } as never);
}

const card = () => screen.queryByRole("complementary");

describe("CommunitiesCoffee", () => {
  beforeEach(() => vi.clearAllMocks());

  it("closes the page of somebody who joined a community", () => {
    lobbyHolds(["JOINED", "OTHERS"]);
    render(<CommunitiesCoffee />);
    expect(card()).toBeInTheDocument();
  });

  it.each([
    ["has joined none", ["EXPLORE"]],
    ["is still waiting for the lobby", undefined],
  ] as const)("is absent for somebody who %s", (_case, keys) => {
    lobbyHolds(keys);
    render(<CommunitiesCoffee />);
    expect(card()).not.toBeInTheDocument();
  });
});

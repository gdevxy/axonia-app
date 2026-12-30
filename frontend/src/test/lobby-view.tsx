import { render } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { vi } from "vitest";

import {
  useLobby,
  useLobbySearch,
  useLobbyShelf,
} from "@/features/community/api/use-lobby";
import { useJoin } from "@/features/community/api/use-membership";
import type { Lobby, LobbyItem } from "@/features/community/domain/lobby";
import { CommunityLobby } from "@/features/community/ui/lobby/CommunityLobby";
import { useUsers } from "@/features/identity/api/use-users";
import { useOrganizationRhythm } from "@/features/strands/api/use-strands";
import { lobbyFixture, lobbyItem } from "@/test/lobby-fixture";
import { inQueryClient } from "@/test/query-client";

const mockUseLobby = vi.mocked(useLobby);
export const mockUseUsers = vi.mocked(useUsers);
export const mutate = vi.fn();
export const refetch = vi.fn();
export const joinedCallbacks = new Map<string, () => void | Promise<void>>();

const featured = lobbyItem({ id: 1, name: "Backend Guild", faces: ["alice"] });
export const mine = lobbyItem({
  id: 2,
  name: "Frontend Guild",
  role: "MEMBER",
  faces: ["bob"],
});
export const growing = lobbyItem({
  id: 3,
  name: "Data Guild",
  faces: ["alice"],
});

function rhythm(communityId: number, name: string, sessions: number) {
  return {
    communityId,
    slug: `community-${communityId}`,
    name,
    months: [{ month: "2026-05", sessions }],
  };
}

export function lobbyState(state: Record<string, unknown>) {
  mockUseLobby.mockReturnValue({
    data: undefined,
    errorUpdateCount: 0,
    isFetching: false,
    refetch,
    ...state,
  } as never);
}

export function fullLobby(overrides: Partial<Lobby> = {}): Lobby {
  return lobbyFixture({
    billboard: [featured],
    shelves: [
      { key: "JOINED", items: [mine], hasMore: false },
      { key: "THIS_WEEK", items: [growing], hasMore: false },
      { key: "GROWING", items: [growing], hasMore: false },
      { key: "OTHERS", items: [featured], hasMore: false },
    ],
    ...overrides,
  });
}

export function renderLobby(canCreate = true) {
  render(
    <MemoryRouter initialEntries={["/communities"]}>
      <Routes>
        <Route
          path="/communities"
          element={<CommunityLobby canCreate={canCreate} />}
        />
        <Route path="/communities/:slug" element={<p>community home</p>} />
      </Routes>
    </MemoryRouter>,
    inQueryClient(),
  );
}

export function lobbyDefaults() {
  vi.clearAllMocks();
  joinedCallbacks.clear();
  mockUseUsers.mockReturnValue({ data: undefined } as never);
  vi.mocked(useOrganizationRhythm).mockReturnValue({
    data: [rhythm(1, "Backend Guild", 4), rhythm(2, "Frontend Guild", 3)],
    isError: false,
  } as never);
  vi.mocked(useJoin).mockImplementation((slug, onJoined) => {
    if (onJoined !== undefined) joinedCallbacks.set(slug, onJoined);
    return { mutate, isPending: false, isError: false } as never;
  });
  vi.mocked(useLobbyShelf).mockImplementation(
    (_key, firstPage: LobbyItem[], hasMore: boolean) =>
      ({
        data: { pages: [{ items: firstPage, hasMore }], pageParams: [0] },
        hasNextPage: hasMore,
        isFetchingNextPage: false,
        fetchNextPage: vi.fn(),
      }) as never,
  );
  vi.mocked(useLobbySearch).mockReturnValue({
    data: { pages: [{ content: [growing], totalElements: 1 }] },
    errorUpdateCount: 0,
    hasNextPage: false,
    isFetchingNextPage: false,
    fetchNextPage: vi.fn(),
  } as never);
}

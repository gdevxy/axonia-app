import { renderHook, waitFor } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { httpCommunityGateway } from "@/features/community/adapters/http-community-gateway";
import { useEveryMember } from "@/features/community/api/use-membership";
import { inQueryClient } from "@/test/query-client";

vi.mock("@/features/community/adapters/http-community-gateway", () => ({
  httpCommunityGateway: { listMembers: vi.fn() },
}));

const gateway = vi.mocked(httpCommunityGateway);

const MEMBER = {
  id: 9,
  communityId: 1,
  role: "MEMBER" as const,
  joinedAt: "2026-05-31T10:00:00Z",
  updatedAt: "2026-05-31T10:00:00Z",
};

describe("useEveryMember", () => {
  it("reads every page of the roster, in display-name order", async () => {
    // given - 250 members are three pages of a hundred
    const pages = ["alice", "bob", "chloe"];
    gateway.listMembers.mockImplementation((_slug, { page = 0 }) =>
      Promise.resolve({
        content: [{ ...MEMBER, userId: pages[page] ?? "" }],
        totalElements: 250,
        totalPages: 3,
        number: page,
        size: 100,
      }),
    );

    // when
    const { result } = renderHook(
      () => useEveryMember("backend-guild"),
      inQueryClient(),
    );

    // then
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(result.current.data?.content.map(({ userId }) => userId)).toEqual(
      pages,
    );
    expect(gateway.listMembers).toHaveBeenLastCalledWith("backend-guild", {
      page: 2,
      size: 100,
      sort: "display_name",
    });
  });
});

import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpCommunityGateway } from "@/features/community/adapters/http-community-gateway";
import { followsCommunityUpdates } from "@/features/community/api/query-keys";
import { useUpdateCommunity } from "@/features/community/api/use-communities";
import type { Community } from "@/features/community/domain/community";

import { httpHubsGateway } from "../adapters/http-hubs-gateway";
import { hubKeys } from "./query-keys";
import { useHubDirectory } from "./use-hub-directory";
import { useHubPreview } from "./use-hub-preview";
import { useInvitePreview, useInvites } from "./use-invites";

vi.mock("@/features/community/adapters/http-community-gateway", () => ({
  httpCommunityGateway: { update: vi.fn() },
}));
vi.mock("../adapters/http-hubs-gateway", () => ({
  httpHubsGateway: {
    directory: vi.fn(),
    preview: vi.fn(),
    listInvites: vi.fn(),
    invitePreview: vi.fn(),
  },
}));

const hubs = vi.mocked(httpHubsGateway);
const READS = [
  hubs.directory,
  hubs.preview,
  hubs.listInvites,
  hubs.invitePreview,
];

function renderHubReadsBesideARename() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  const { result } = renderHook(
    () => {
      useHubDirectory("");
      useHubPreview("rust-hub");
      useInvites("rust-hub", true);
      useInvitePreview({ code: "aB3xK9pQ2fZ", community: undefined });
      return useUpdateCommunity("rust-hub");
    },
    { wrapper },
  );
  return { client, result };
}

async function eachReadCalled(times: number) {
  await waitFor(() => {
    for (const read of READS) expect(read).toHaveBeenCalledTimes(times);
  });
}

beforeEach(() => {
  vi.clearAllMocks();
  hubs.directory.mockResolvedValue([] as never);
  hubs.preview.mockResolvedValue({} as never);
  hubs.listInvites.mockResolvedValue([] as never);
  hubs.invitePreview.mockResolvedValue({} as never);
});

describe("the hub's reads and a community update", () => {
  it("names every read the hub keys hold", () => {
    // A new key is a new read: it declares FOLLOWS_COMMUNITY_UPDATES and joins the reads below,
    // or this test says why a renamed community leaves it as it is.
    expect(Object.keys(hubKeys)).toEqual([
      "all",
      "directory",
      "preview",
      "invites",
      "invitePreview",
    ]);
  });

  it("declares that each of them follows community updates", async () => {
    // when
    const { client } = renderHubReadsBesideARename();
    await eachReadCalled(1);

    // then
    const queries = client.getQueryCache().findAll({ queryKey: hubKeys.all });
    expect(queries).toHaveLength(4);
    expect(queries.every(followsCommunityUpdates)).toBe(true);
  });

  it("refreshes each of them when the hub's community is renamed", async () => {
    // given - in a hub the community's name is the hub's public name
    vi.mocked(httpCommunityGateway).update.mockResolvedValue({
      slug: "rust-hub",
    } as Community);
    const { result } = renderHubReadsBesideARename();
    await eachReadCalled(1);

    // when
    result.current.mutate({ name: "Renamed", kindId: 1, description: "x" });

    // then
    await eachReadCalled(2);
  });
});

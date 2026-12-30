import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpHubsGateway } from "@/cloud/features/hubs/adapters/http-hubs-gateway";
import {
  useAcceptInvite,
  useCreateInvite,
  useInvites,
  useShareLink,
} from "@/cloud/features/hubs/api/use-invites";

vi.mock("@/cloud/features/hubs/adapters/http-hubs-gateway", () => ({
  httpHubsGateway: {
    directory: vi.fn(),
    preview: vi.fn(),
    create: vi.fn(),
    join: vi.fn(),
    remove: vi.fn(),
    createInvite: vi.fn(),
    listInvites: vi.fn(),
    revokeInvite: vi.fn(),
    invitePreview: vi.fn(),
    acceptInvite: vi.fn(),
  },
}));

const gateway = vi.mocked(httpHubsGateway);

const invite = {
  id: 11,
  code: "aB3xK9pQ2fZ",
  createdBy: "sub-1",
  creatorName: "Ada",
  expiresAt: null,
  maxUses: null,
  useCount: 0,
  createdAt: "2026-07-08T12:00:00Z",
};

function makeWrapper() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  return { client, wrapper };
}

beforeEach(() => {
  vi.clearAllMocks();
});

describe("useInvites", () => {
  it("lists a hub's invites", async () => {
    // given
    gateway.listInvites.mockResolvedValue([invite]);
    const { wrapper } = makeWrapper();

    // when
    const { result } = renderHook(() => useInvites("rust-hub", true), {
      wrapper,
    });

    // then
    await waitFor(() => expect(result.current.data).toHaveLength(1));
    expect(gateway.listInvites).toHaveBeenCalledWith("rust-hub");
  });
});

describe("useCreateInvite", () => {
  it("creates a link and invalidates the hub's invite list", async () => {
    // given
    gateway.createInvite.mockResolvedValue(invite);
    const { client, wrapper } = makeWrapper();
    const invalidateSpy = vi.spyOn(client, "invalidateQueries");

    // when
    const { result } = renderHook(() => useCreateInvite("rust-hub"), {
      wrapper,
    });
    result.current.mutate({ expiresInDays: 7, maxUses: null });

    // then
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.createInvite.mock.calls.at(0)).toEqual([
      "rust-hub",
      { expiresInDays: 7, maxUses: null },
    ]);
    expect(invalidateSpy).toHaveBeenCalledWith({
      queryKey: ["hubs", "invites", "rust-hub"],
    });
  });
});

describe("useAcceptInvite", () => {
  it("accepts and returns the joined hub", async () => {
    // given
    gateway.acceptInvite.mockResolvedValue({
      id: "rust-hub",
      address: "rust-hub",
      name: "Rust Hub",
      visibility: "PRIVATE" as const,
      tagline: null,
      memberCount: 2,
    });
    const { wrapper } = makeWrapper();

    // when
    const { result } = renderHook(() => useAcceptInvite(), { wrapper });
    result.current.mutate("aB3xK9pQ2fZ");

    // then
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(result.current.data?.id).toBe("rust-hub");
  });
});

describe("useShareLink", () => {
  it("reuses the newest active unlimited link", async () => {
    // given
    gateway.listInvites.mockResolvedValue([invite]);
    const { wrapper } = makeWrapper();

    // when
    const { result } = renderHook(() => useShareLink("rust-hub", true), {
      wrapper,
    });

    // then
    await waitFor(() => expect(result.current.code).toBe("aB3xK9pQ2fZ"));
    expect(gateway.createInvite).not.toHaveBeenCalled();
  });

  it("creates a 7-day unlimited link when none is reusable", async () => {
    // given
    gateway.listInvites.mockResolvedValue([]);
    gateway.createInvite.mockResolvedValue({ ...invite, code: "NEWCODE1234" });
    const { wrapper } = makeWrapper();

    // when
    const { result } = renderHook(() => useShareLink("rust-hub", true), {
      wrapper,
    });

    // then
    await waitFor(() => expect(result.current.code).toBe("NEWCODE1234"));
    expect(gateway.createInvite.mock.calls.at(0)).toEqual([
      "rust-hub",
      { expiresInDays: 7, maxUses: null },
    ]);
  });

  it("does not fetch or create while disabled", () => {
    // given
    const { wrapper } = makeWrapper();

    // when
    const { result } = renderHook(() => useShareLink("rust-hub", false), {
      wrapper,
    });

    // then
    expect(result.current.code).toBeUndefined();
    expect(gateway.listInvites).not.toHaveBeenCalled();
  });
});

import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpHubsGateway } from "@/cloud/features/hubs/adapters/http-hubs-gateway";
import { useDeleteHub } from "@/cloud/features/hubs/api/use-delete-hub";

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

beforeEach(() => {
  vi.clearAllMocks();
});

describe("useDeleteHub", () => {
  it("deletes the hub and invalidates every read it appears in", async () => {
    // given
    gateway.remove.mockResolvedValue(undefined);
    const client = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });
    const invalidateSpy = vi.spyOn(client, "invalidateQueries");
    const { result } = renderHook(() => useDeleteHub("rust-practitioners"), {
      wrapper: ({ children }: { children: ReactNode }) => (
        <QueryClientProvider client={client}>{children}</QueryClientProvider>
      ),
    });

    // when
    result.current.mutate();

    // then
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.remove.mock.calls[0]?.[0]).toBe("rust-practitioners");
    expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ["hubs"] });
    expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ["communities"] });
    expect(invalidateSpy).toHaveBeenCalledWith({
      queryKey: ["admin", "my-organizations"],
    });
    expect(invalidateSpy).toHaveBeenCalledWith({
      queryKey: ["admin", "current-organization"],
    });
  });
});

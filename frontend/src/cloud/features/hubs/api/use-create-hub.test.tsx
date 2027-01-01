import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpHubsGateway } from "@/cloud/features/hubs/adapters/http-hubs-gateway";
import { useCreateHub } from "@/cloud/features/hubs/api/use-create-hub";

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ signinRedirect: vi.fn() }),
}));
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

const hub = {
  id: "rust",
  address: "rust",
  name: "Rust",
  visibility: "PUBLIC" as const,
  tagline: null,
  memberCount: 1,
};

beforeEach(() => {
  vi.clearAllMocks();
});

describe("useCreateHub", () => {
  it("creates a hub and invalidates the hubs cache", async () => {
    // given
    gateway.create.mockResolvedValue(hub);
    const client = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });
    const invalidateSpy = vi.spyOn(client, "invalidateQueries");
    const { result } = renderHook(() => useCreateHub(), {
      wrapper: ({ children }: { children: ReactNode }) => (
        <QueryClientProvider client={client}>{children}</QueryClientProvider>
      ),
    });

    // when
    result.current.mutate({ name: "Rust", visibility: "PUBLIC" });

    // then
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.create.mock.calls[0]?.[0]).toEqual({
      name: "Rust",
      visibility: "PUBLIC",
    });
    expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ["hubs"] });
  });
});

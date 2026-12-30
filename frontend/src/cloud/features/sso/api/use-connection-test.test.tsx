import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { useMintTestTicket } from "@/cloud/features/sso/api/use-connection-test";

vi.mock("@/cloud/features/sso/adapters/http-sso-gateway", () => ({
  httpSsoGateway: { mintTestTicket: vi.fn() },
}));

const gateway = vi.mocked(httpSsoGateway);

function wrapper({ children }: { children: ReactNode }) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

beforeEach(() => {
  vi.clearAllMocks();
});

describe("useMintTestTicket", () => {
  it("mints a ticket for the connection and the route it was asked about", async () => {
    gateway.mintTestTicket.mockResolvedValue({
      ticket: "axt_abc",
      expiresAt: "2026-09-05T10:30:00Z",
    });

    const { result } = renderHook(() => useMintTestTicket(), { wrapper });
    result.current.mutate({ id: 7, alias: "acme-okta--acme-corp" });

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.mintTestTicket.mock.calls[0]).toEqual([
      7,
      "acme-okta--acme-corp",
    ]);
    expect(result.current.data?.ticket).toBe("axt_abc");
  });

  it("reports a refusal rather than swallowing it", async () => {
    gateway.mintTestTicket.mockRejectedValue(
      new Error("Too many requests. Try again later."),
    );

    const { result } = renderHook(() => useMintTestTicket(), { wrapper });
    result.current.mutate({ id: 7, alias: "acme-okta" });

    await waitFor(() => expect(result.current.isError).toBe(true));
    expect(result.current.error?.message).toContain("Too many requests");
  });
});

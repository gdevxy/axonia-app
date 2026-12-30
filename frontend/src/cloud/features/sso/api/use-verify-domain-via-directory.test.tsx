import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { ssoKeys } from "@/cloud/features/sso/api/query-keys";
import { useVerifyDomainViaDirectory } from "@/cloud/features/sso/api/use-verify-domain-via-directory";

vi.mock("@/cloud/features/sso/adapters/http-sso-gateway", () => ({
  httpSsoGateway: { verifyEmailDomainViaDirectory: vi.fn() },
}));

const gateway = vi.mocked(httpSsoGateway);

let client: QueryClient;

function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

beforeEach(() => {
  vi.clearAllMocks();
  client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
});

describe("useVerifyDomainViaDirectory", () => {
  it("proves the domain and refreshes what a connection is told to route", async () => {
    gateway.verifyEmailDomainViaDirectory.mockResolvedValue({ verified: true });
    const invalidated = vi.spyOn(client, "invalidateQueries");

    const { result } = renderHook(() => useVerifyDomainViaDirectory(), {
      wrapper,
    });
    result.current.mutate("acme.onmicrosoft.com");

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.verifyEmailDomainViaDirectory).toHaveBeenCalledWith(
      "acme.onmicrosoft.com",
    );
    expect(invalidated).toHaveBeenCalledWith({
      queryKey: ssoKeys.emailDomainClaims(),
    });
    expect(invalidated).toHaveBeenCalledWith({
      queryKey: ssoKeys.connections(),
    });
  });

  // A domain the proof may not cover resolves rather than rejects, so the caller reads the
  // verdict off the result instead of off an error state.
  it("settles a refusal as a successful call carrying an unverified verdict", async () => {
    gateway.verifyEmailDomainViaDirectory.mockResolvedValue({
      verified: false,
    });

    const { result } = renderHook(() => useVerifyDomainViaDirectory(), {
      wrapper,
    });
    result.current.mutate("acme.example");

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(result.current.data).toEqual({ verified: false });
  });
});

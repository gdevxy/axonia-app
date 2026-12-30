import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { ssoKeys } from "@/cloud/features/sso/api/query-keys";
import {
  useClaimEmailDomain,
  useEmailDomainClaims,
  useRevokeEmailDomainClaim,
  useVerifyEmailDomain,
} from "@/cloud/features/sso/api/use-email-domain-claims";

vi.mock("@/cloud/features/sso/adapters/http-sso-gateway", () => ({
  httpSsoGateway: {
    listEmailDomainClaims: vi.fn(),
    claimEmailDomain: vi.fn(),
    verifyEmailDomain: vi.fn(),
    revokeEmailDomainClaim: vi.fn(),
  },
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

const claim = {
  domain: "acme.example",
  recordName: "_axonia-verification.acme.example",
  recordValue: "axonia-domain-verification=0123456789abcdef0123456789abcdef",
  verifiedAt: null,
  proofMethod: null,
};

describe("useEmailDomainClaims", () => {
  it("reads the claims through the gateway", async () => {
    gateway.listEmailDomainClaims.mockResolvedValue([claim]);

    const { result } = renderHook(() => useEmailDomainClaims(), { wrapper });

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(result.current.data).toEqual([claim]);
  });
});

describe("useClaimEmailDomain", () => {
  it("claims the domain and refreshes what a connection is told to route", async () => {
    gateway.claimEmailDomain.mockResolvedValue(claim);
    const invalidated = vi.spyOn(client, "invalidateQueries");

    const { result } = renderHook(() => useClaimEmailDomain(), { wrapper });
    result.current.mutate("acme.example");

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.claimEmailDomain.mock.calls[0]).toEqual(["acme.example"]);
    expect(invalidated).toHaveBeenCalledWith({
      queryKey: ssoKeys.emailDomainClaims(),
    });
    expect(invalidated).toHaveBeenCalledWith({
      queryKey: ssoKeys.connections(),
    });
  });
});

describe("useVerifyEmailDomain", () => {
  it("runs the DNS check through the gateway", async () => {
    gateway.verifyEmailDomain.mockResolvedValue({ verified: true });

    const { result } = renderHook(() => useVerifyEmailDomain(), { wrapper });
    result.current.mutate("acme.example");

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.verifyEmailDomain.mock.calls[0]).toEqual(["acme.example"]);
    expect(result.current.data).toEqual({ verified: true });
  });
});

describe("useRevokeEmailDomainClaim", () => {
  it("drops the claim through the gateway", async () => {
    gateway.revokeEmailDomainClaim.mockResolvedValue(undefined);

    const { result } = renderHook(() => useRevokeEmailDomainClaim(), {
      wrapper,
    });
    result.current.mutate("acme.example");

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.revokeEmailDomainClaim.mock.calls[0]).toEqual([
      "acme.example",
    ]);
  });
});

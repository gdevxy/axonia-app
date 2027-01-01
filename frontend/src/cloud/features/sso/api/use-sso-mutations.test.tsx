import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { companyKeys } from "@/cloud/features/companies/api/query-keys";
import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { ssoKeys } from "@/cloud/features/sso/api/query-keys";
import {
  useCheckGraphConsent,
  useCheckIssuer,
  useCreateSsoConnection,
  useDeleteSsoConnection,
  useUpdateSsoConnection,
  useVerifySsoConnection,
} from "@/cloud/features/sso/api/use-sso-mutations";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { privacyKeys } from "@/features/privacy/api/query-keys";
import { inQueryClient } from "@/test/query-client";

vi.mock("@/cloud/features/sso/adapters/http-sso-gateway", () => ({
  httpSsoGateway: {
    listConnections: vi.fn(),
    getConnection: vi.fn(),
    createConnection: vi.fn(),
    updateConnection: vi.fn(),
    deleteConnection: vi.fn(),
    getSpMetadata: vi.fn(),
    verifyConnection: vi.fn(),
    checkGraphConsent: vi.fn(),
    checkIssuer: vi.fn(),
  },
}));

const gateway = vi.mocked(httpSsoGateway);

function wrapper({ children }: { children: ReactNode }) {
  const client = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  });
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

beforeEach(() => {
  vi.clearAllMocks();
});

const oidcConnection = ssoConnection();

const createBody = {
  protocol: "OIDC" as const,
  displayName: "Acme Okta",
  provider: "GENERIC_OIDC" as const,
  emailDomains: ["acme.example"],
  providerConfig: {
    oidc: {
      issuer: "https://okta.example",
      clientId: "client-1",
      clientSecret: "secret",
    },
  },
};

describe("useCreateSsoConnection", () => {
  it("calls createConnection on the gateway and reports success", async () => {
    gateway.createConnection.mockResolvedValue(oidcConnection);

    const { result } = renderHook(() => useCreateSsoConnection(), { wrapper });

    result.current.mutate(createBody);

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.createConnection.mock.calls[0]).toEqual([createBody]);
  });

  it("asks again whether the company has a login", async () => {
    // given
    gateway.createConnection.mockResolvedValue(oidcConnection);
    const client = new QueryClient();
    const invalidate = vi.spyOn(client, "invalidateQueries");
    const { result } = renderHook(
      () => useCreateSsoConnection(),
      inQueryClient(client),
    );

    // when
    result.current.mutate(createBody);

    // then
    await waitFor(() =>
      expect(invalidate).toHaveBeenCalledWith({
        queryKey: companyKeys.current(),
      }),
    );
  });
});

describe("useUpdateSsoConnection", () => {
  it("calls updateConnection on the gateway and reports success", async () => {
    gateway.updateConnection.mockResolvedValue({
      ...oidcConnection,
      displayName: "Acme Okta v2",
    });
    const updateBody = {
      displayName: "Acme Okta v2",
      emailDomains: ["acme.example"],
      provider: "GENERIC_OIDC" as const,
      providerConfig: {
        oidc: {
          issuer: "https://okta.example",
          clientId: "client-1",
          clientSecret: "secret",
        },
      },
    };

    const { result } = renderHook(() => useUpdateSsoConnection(), { wrapper });

    result.current.mutate({ id: 1, body: updateBody });

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.updateConnection.mock.calls[0]).toEqual([1, updateBody]);
  });
});

describe("useDeleteSsoConnection", () => {
  it("calls deleteConnection on the gateway and reports success", async () => {
    gateway.deleteConnection.mockResolvedValue(undefined);

    const { result } = renderHook(() => useDeleteSsoConnection(), { wrapper });

    result.current.mutate(1);

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.deleteConnection.mock.calls[0]).toEqual([1]);
  });

  it("asks again what the person may do and whether the company has a login", async () => {
    // given
    gateway.deleteConnection.mockResolvedValue(undefined);
    const client = new QueryClient();
    const invalidate = vi.spyOn(client, "invalidateQueries");
    const { result } = renderHook(
      () => useDeleteSsoConnection(),
      inQueryClient(client),
    );

    // when
    result.current.mutate(1);

    // then
    await waitFor(() =>
      expect(invalidate).toHaveBeenCalledWith({
        queryKey: privacyKeys.dataRights(),
      }),
    );
    expect(invalidate).toHaveBeenCalledWith({
      queryKey: companyKeys.current(),
    });
  });
});

describe("useVerifySsoConnection", () => {
  it("calls verifyConnection on the gateway and reports success", async () => {
    gateway.verifyConnection.mockResolvedValue({
      ...oidcConnection,
      health: "UNHEALTHY",
      healthDetail: "IdP metadata unreachable",
    });

    const { result } = renderHook(() => useVerifySsoConnection(), { wrapper });

    result.current.mutate(1);

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.verifyConnection.mock.calls[0]).toEqual([1]);
  });
});

describe("useCheckGraphConsent", () => {
  it("calls checkGraphConsent on the gateway and reports success", async () => {
    gateway.checkGraphConsent.mockResolvedValue({
      ...oidcConnection,
      provider: "ENTRA",
      graphConsent: "GRANTED",
    });

    const { result } = renderHook(() => useCheckGraphConsent(), { wrapper });

    result.current.mutate(1);

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.checkGraphConsent.mock.calls[0]).toEqual([1]);
  });
});

describe("useCheckIssuer", () => {
  it("calls checkIssuer on the gateway and reports success", async () => {
    gateway.checkIssuer.mockResolvedValue({
      ...oidcConnection,
      issuerReachable: false,
    });

    const { result } = renderHook(() => useCheckIssuer(), { wrapper });

    result.current.mutate(1);

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.checkIssuer.mock.calls[0]).toEqual([1]);
  });
});

describe("what a connection write refreshes", () => {
  it("invalidates the one connection as well as the list", async () => {
    const client = new QueryClient({
      defaultOptions: {
        queries: { retry: false },
        mutations: { retry: false },
      },
    });
    const invalidate = vi.spyOn(client, "invalidateQueries");
    gateway.checkIssuer.mockResolvedValue({
      ...oidcConnection,
      id: 7,
    });

    const { result } = renderHook(() => useCheckIssuer(), {
      wrapper: ({ children }: { children: ReactNode }) => (
        <QueryClientProvider client={client}>{children}</QueryClientProvider>
      ),
    });
    result.current.mutate(7);

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(invalidate).toHaveBeenCalledWith({
      queryKey: ssoKeys.connections(),
    });
    expect(invalidate).toHaveBeenCalledWith({
      queryKey: ssoKeys.connection(7),
    });
  });
});

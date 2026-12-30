import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import {
  useSpMetadata,
  useSsoConnections,
} from "@/cloud/features/sso/api/use-sso-connections";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";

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
  },
}));

const gateway = vi.mocked(httpSsoGateway);

function wrapper({ children }: { children: ReactNode }) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

beforeEach(() => {
  vi.clearAllMocks();
});

const oidcConnection = ssoConnection();

const spMetadata = {
  entityId: "https://keycloak.example/realms/axonia",
  metadataUrl:
    "https://keycloak.example/realms/axonia/protocol/saml/descriptor",
};

describe("useSsoConnections", () => {
  it("returns the parsed connection list from the gateway", async () => {
    gateway.listConnections.mockResolvedValue([oidcConnection]);

    const { result } = renderHook(() => useSsoConnections(), { wrapper });

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(result.current.data?.[0]?.displayName).toBe("Acme Okta");
  });
});

describe("useSpMetadata", () => {
  it("returns the parsed SP metadata from the gateway", async () => {
    gateway.getSpMetadata.mockResolvedValue(spMetadata);

    const { result } = renderHook(() => useSpMetadata(), { wrapper });

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(result.current.data?.entityId).toBe(
      "https://keycloak.example/realms/axonia",
    );
  });
});

import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import {
  useRefreshSsoConnection,
  useSsoConnection,
} from "@/cloud/features/sso/api/use-sso-connection";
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

const oidcConnection = ssoConnection({ id: 7 });

describe("useSsoConnection", () => {
  it("returns the parsed connection for the given id", async () => {
    gateway.getConnection.mockResolvedValue(oidcConnection);

    const { result } = renderHook(() => useSsoConnection(7), { wrapper });

    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(gateway.getConnection).toHaveBeenCalledWith(7);
    expect(result.current.data?.displayName).toBe("Acme Okta");
  });

  it("keys the query on the connection id", async () => {
    gateway.getConnection.mockResolvedValue(oidcConnection);
    const client = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });
    const localWrapper = ({ children }: { children: ReactNode }) => (
      <QueryClientProvider client={client}>{children}</QueryClientProvider>
    );

    const { result } = renderHook(() => useSsoConnection(7), {
      wrapper: localWrapper,
    });
    await waitFor(() => expect(result.current.isSuccess).toBe(true));

    expect(client.getQueryData(["admin", "sso-connection", 7])).toBeDefined();
  });
});

describe("useRefreshSsoConnection", () => {
  // The sign-in test's verdict is written by another browser entirely, so the console is never
  // told. Without this the administrator's tab keeps painting the outcome it was rendered with,
  // for as long as the tab stays open: the shared client disables refetch on focus.
  it("refetches the connection it is given", async () => {
    gateway.getConnection.mockResolvedValue(oidcConnection);
    const client = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });
    const localWrapper = ({ children }: { children: ReactNode }) => (
      <QueryClientProvider client={client}>{children}</QueryClientProvider>
    );
    const { result } = renderHook(
      () => ({
        query: useSsoConnection(7),
        refresher: useRefreshSsoConnection(7),
      }),
      { wrapper: localWrapper },
    );
    await waitFor(() => expect(result.current.query.isSuccess).toBe(true));

    act(() => {
      result.current.refresher.refresh();
    });

    await waitFor(() => expect(gateway.getConnection).toHaveBeenCalledTimes(2));
  });

  it("leaves every other connection's cache alone", async () => {
    gateway.getConnection.mockResolvedValue(oidcConnection);
    const client = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });
    const localWrapper = ({ children }: { children: ReactNode }) => (
      <QueryClientProvider client={client}>{children}</QueryClientProvider>
    );
    const { result } = renderHook(
      () => ({
        other: useSsoConnection(9),
        refresher: useRefreshSsoConnection(7),
      }),
      { wrapper: localWrapper },
    );
    await waitFor(() => expect(result.current.other.isSuccess).toBe(true));

    act(() => {
      result.current.refresher.refresh();
    });

    expect(
      client.getQueryState(["admin", "sso-connection", 9])?.isInvalidated,
    ).toBe(false);
  });
});

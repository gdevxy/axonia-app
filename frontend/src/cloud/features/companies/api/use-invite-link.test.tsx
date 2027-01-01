import { QueryClient } from "@tanstack/react-query";
import { act, renderHook, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { ApiError } from "@/lib/api-client";
import { deferred } from "@/test/deferred";
import { inQueryClient } from "@/test/query-client";

import { httpCompaniesGateway } from "../adapters/http-companies-gateway";
import type { InviteLink } from "../domain/invite-link";
import { companyKeys } from "./query-keys";
import {
  useInviteLink,
  useMakeInviteLink,
  useReadyInviteLink,
} from "./use-invite-link";

vi.mock("../adapters/http-companies-gateway", () => ({
  httpCompaniesGateway: { inviteLink: vi.fn(), makeInviteLink: vi.fn() },
}));

const gateway = vi.mocked(httpCompaniesGateway);
const link = (code: string): InviteLink => ({
  code,
  expiresAt: "2099-01-01T00:00:00Z",
});
const nextTask = () =>
  act(() => new Promise((resolve) => setTimeout(resolve, 5)));

let client: QueryClient;

beforeEach(() => {
  client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
});

afterEach(() => vi.resetAllMocks());

describe("the invite link of an earlier visit", () => {
  it("is forgotten once nothing shows it", async () => {
    // given
    gateway.inviteLink.mockResolvedValueOnce(link("revoked"));
    const first = renderHook(() => useInviteLink(), inQueryClient(client));
    await waitFor(() =>
      expect(first.result.current.data?.code).toBe("revoked"),
    );
    first.unmount();
    await nextTask();
    gateway.inviteLink.mockReturnValue(deferred<InviteLink>().promise);

    // when
    const { result } = renderHook(() => useInviteLink(), inQueryClient(client));

    // then
    expect(result.current.data).toBeUndefined();
  });

  it("is not kept when it was made after the surface had gone", async () => {
    // given
    const made = deferred<InviteLink>();
    gateway.makeInviteLink.mockReturnValue(made.promise);
    const { result, unmount } = renderHook(
      () => useMakeInviteLink(),
      inQueryClient(client),
    );
    act(() => result.current.mutate());
    unmount();

    // when
    made.resolve(link("late"));
    await nextTask();

    // then
    expect(client.getQueryData(companyKeys.inviteLink())).toBeUndefined();
  });
});

describe("the link a surface shows at once", () => {
  it("stays when a read begun before it was made answers none", async () => {
    // given
    const late = deferred<InviteLink | null>();
    const made = deferred<InviteLink>();
    gateway.inviteLink.mockResolvedValueOnce(null);
    gateway.makeInviteLink.mockReturnValue(made.promise);
    const { result } = renderHook(
      () => useReadyInviteLink(),
      inQueryClient(client),
    );
    await waitFor(() => expect(gateway.makeInviteLink).toHaveBeenCalled());
    gateway.inviteLink.mockReturnValue(late.promise);
    act(() => {
      void client.invalidateQueries({ queryKey: companyKeys.inviteLink() });
    });
    made.resolve(link("new"));
    await waitFor(() => expect(result.current.link?.code).toBe("new"));

    // when
    late.resolve(null);
    await nextTask();

    // then
    expect(result.current.link?.code).toBe("new");
  });

  it("goes when it can no longer be read", async () => {
    // given
    gateway.inviteLink.mockResolvedValueOnce(link("revoked"));
    const { result } = renderHook(
      () => useReadyInviteLink(),
      inQueryClient(client),
    );
    await waitFor(() => expect(result.current.link?.code).toBe("revoked"));
    gateway.inviteLink.mockRejectedValue(
      new ApiError(409, "x", "invite_links_off"),
    );

    // when
    await act(() =>
      client.invalidateQueries({ queryKey: companyKeys.inviteLink() }),
    );

    // then
    await waitFor(() => expect(result.current.error).not.toBeNull());
    expect(result.current.link).toBeUndefined();
  });
});

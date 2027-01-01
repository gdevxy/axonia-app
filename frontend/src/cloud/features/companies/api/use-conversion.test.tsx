import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, renderHook, waitFor } from "@testing-library/react";
import type { PropsWithChildren } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { hubKeys } from "@/cloud/features/hubs/api/query-keys";
import { accessKeys, adminKeys } from "@/features/admin/api/query-keys";
import { communityKeys } from "@/features/community/api/query-keys";
import { jsonResponse } from "@/test/fetch";
import { stubFetchRoutes } from "@/test/fetch-routes";

import { CIRCLE, GUILD } from "../conversion.test-helpers";
import { companyKeys } from "./query-keys";
import { useConvertCommunity } from "./use-conversion";

const CONVERTED = {
  id: "guild-id",
  name: "Northwind",
  communitySlug: "guild-id",
};
const INPUT = { companyName: "Northwind", seen: [], removed: [] };
const ORGANIZATION = adminKeys.currentOrganization();
const FOLLOWING = [
  ORGANIZATION,
  adminKeys.myOrganizations(),
  accessKeys.me(),
  communityKeys.lobby(),
  hubKeys.directory(""),
  hubKeys.invites("guild-id"),
  companyKeys.inviteLink(),
];

function convertingWith(answer: unknown) {
  stubFetchRoutes({ "POST /axonia/hubs/guild-id/conversion": answer });
  const client = new QueryClient();
  for (const key of FOLLOWING) client.setQueryData(key, {});
  client.setQueryData(companyKeys.conversion("guild-id"), {});
  client.setQueryData(ORGANIZATION, {
    id: "guild-id",
    name: "Platform Guild",
    kind: "HUB",
  });
  const { result } = renderHook(() => useConvertCommunity(GUILD), {
    wrapper: ({ children }: PropsWithChildren) => (
      <QueryClientProvider client={client}>{children}</QueryClientProvider>
    ),
  });
  act(() => result.current.convert(INPUT));
  const stale = (key: readonly unknown[]) =>
    client.getQueryState(key)?.isInvalidated;
  return { client, result, stale };
}

afterEach(() => vi.restoreAllMocks());

describe("useConvertCommunity", () => {
  it("knows the company at once, so its lobby opens without waiting", async () => {
    // when
    const { client, result } = convertingWith(CONVERTED);

    // then
    await waitFor(() => expect(result.current.company).toBeDefined());
    expect(client.getQueryData(ORGANIZATION)).toEqual({
      id: "guild-id",
      name: "Northwind",
      kind: "ENTERPRISE",
    });
  });

  it("leaves another organization that is held by now as it is", async () => {
    // given
    const { client, result } = convertingWith(CONVERTED);

    // when
    client.setQueryData(ORGANIZATION, CIRCLE);

    // then
    await waitFor(() => expect(result.current.company).toBeDefined());
    expect(client.getQueryData(ORGANIZATION)).toEqual(CIRCLE);
  });

  it("leaves what is held alone when nothing was converted", async () => {
    // when
    const { client, result, stale } = convertingWith(() =>
      jsonResponse({}, 400),
    );

    // then
    await waitFor(() => expect(result.current.error).not.toBeNull());
    expect(FOLLOWING.map(stale)).toEqual(FOLLOWING.map(() => false));
    expect(client.getQueryData(ORGANIZATION)).toMatchObject({ kind: "HUB" });
  });

  it("has the organization read again when the community is gone", async () => {
    // when
    const { result, stale } = convertingWith(() => jsonResponse({}, 404));

    // then
    await waitFor(() => expect(result.current.error).not.toBeNull());
    expect(stale(ORGANIZATION)).toBe(true);
    expect(stale(communityKeys.lobby())).toBe(false);
  });
});

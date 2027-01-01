import { QueryClient } from "@tanstack/react-query";
import { act, render } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";

import { cloudEdition } from "@/cloud/edition";
import { companyKeys } from "@/cloud/features/companies/api/query-keys";
import {
  CIRCLE,
  GUILD,
} from "@/cloud/features/companies/conversion.test-helpers";
import { hubKeys } from "@/cloud/features/hubs/api/query-keys";
import { accessKeys, adminKeys } from "@/features/admin/api/query-keys";
import { communityKeys } from "@/features/community/api/query-keys";
import { signInScopedTo, signOutOfTest } from "@/test/access-token";
import { stubFetchRoutes } from "@/test/fetch-routes";
import { inQueryClient } from "@/test/query-client";

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ signinRedirect: vi.fn() }),
}));

const ORGANIZATION = adminKeys.currentOrganization();
const COMPANY = { ...GUILD, name: "Northwind", kind: "ENTERPRISE" };
const FOLLOWING = [
  accessKeys.me(),
  adminKeys.myOrganizations(),
  communityKeys.lobby(),
  hubKeys.directory(""),
  hubKeys.invites("guild-id"),
  companyKeys.inviteLink(),
];

/** A tab that holds `first`, and then reads `next`. */
async function readingThen(first: unknown, next: unknown) {
  signInScopedTo("guild-id");
  stubFetchRoutes({ "/axonia/organizations/current": next });
  const client = new QueryClient({
    defaultOptions: { queries: { staleTime: Infinity } },
  });
  for (const key of FOLLOWING) client.setQueryData(key, []);
  client.setQueryData(companyKeys.conversion("guild-id"), {});
  client.setQueryData(ORGANIZATION, first);
  const { LinkedOrganizationGate } = cloudEdition;
  render(
    <MemoryRouter>
      <LinkedOrganizationGate>a page</LinkedOrganizationGate>
    </MemoryRouter>,
    inQueryClient(client),
  );
  await act(async () => {
    client.setQueryData(ORGANIZATION, next);
    // The cache tells its observers in a task of its own.
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
  return (key: readonly unknown[]) => client.getQueryState(key)?.isInvalidated;
}

afterEach(() => {
  vi.restoreAllMocks();
  signOutOfTest();
});

describe("the gate around every signed-in page of the Cloud", () => {
  it("has everything read again once the community is a company", async () => {
    // when
    const stale = await readingThen(GUILD, COMPANY);

    // then
    expect(FOLLOWING.map(stale)).toEqual(FOLLOWING.map(() => true));
  });

  it("does not ask who would come along again", async () => {
    // when
    const stale = await readingThen(GUILD, COMPANY);

    // then
    expect(stale(companyKeys.conversion("guild-id"))).toBe(false);
  });

  it.each([
    ["a new name", GUILD, { ...GUILD, name: "Platform Circle" }],
    ["another organization", CIRCLE, COMPANY],
    ["a company that was one", COMPANY, { ...COMPANY, memberCount: 4 }],
  ])("leaves what is held alone for %s", async (_, first, next) => {
    // when
    const stale = await readingThen(first, next);

    // then
    expect(FOLLOWING.map(stale)).toEqual(FOLLOWING.map(() => false));
  });
});

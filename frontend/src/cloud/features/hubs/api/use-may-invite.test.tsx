import { renderHook } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useMayInviteColleagues } from "@/cloud/features/companies/api/use-company";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { useManagementAccess } from "@/features/community/api/use-management-access";

import { useMayInvite } from "./use-may-invite";

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: vi.fn(),
}));
vi.mock("@/features/community/api/use-management-access", () => ({
  useManagementAccess: vi.fn(),
}));
vi.mock("@/cloud/features/companies/api/use-company", () => ({
  useMayInviteColleagues: vi.fn(),
}));

beforeEach(() => vi.clearAllMocks());

describe("useMayInvite", () => {
  it.each([
    { kind: "HUB", policy: true, company: false, expected: true },
    { kind: "HUB", policy: false, company: true, expected: false },
    { kind: "ENTERPRISE", policy: false, company: true, expected: true },
    { kind: "ENTERPRISE", policy: true, company: false, expected: false },
  ])(
    "answers $expected in $kind with policy $policy and company $company",
    ({ kind, policy, company, expected }) => {
      // given
      vi.mocked(useCurrentOrganization).mockReturnValue({
        data: { kind },
      } as never);
      vi.mocked(useManagementAccess).mockReturnValue({
        invite: policy,
      } as never);
      vi.mocked(useMayInviteColleagues).mockReturnValue(company);

      // when
      const actual = renderHook(() => useMayInvite("ring")).result.current;

      // then
      expect(actual).toBe(expected);
    },
  );
});

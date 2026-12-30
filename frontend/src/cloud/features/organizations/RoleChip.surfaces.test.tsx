import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, within } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { activeOrganizationId } from "@/auth/active-organization";
import { useAuth } from "@/auth/session";
import { getAccessToken } from "@/auth/token";
import { MembershipList } from "@/cloud/features/organizations/MembershipList";
import { useAccessMe } from "@/features/admin/api/use-access-me";
import { useAdminUsers } from "@/features/admin/api/use-admin-users";
import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { UsersPage } from "@/features/admin/ui/UsersPage";
import { useUsers } from "@/features/identity/api/use-users";
import { permissionState } from "@/test/permissions";

// The two surfaces a member can open side by side. The spec's reason for reusing RoleChip on
// the profile is that the chip's hue is hashed from the role id, so one role carries one colour
// on both: a guarantee neither surface's own suite can see, since it is about the key each one
// hands the chip. The id and name below are picked to hash into different palette slots, so a
// surface passing the name instead of the id fails this rather than passing by coincidence.
const ROLE_ID = 7;
const ROLE_NAME = "Owner";

vi.mock("@/auth/session", () => ({ useAuth: vi.fn() }));
vi.mock("@/auth/token", () => ({ getAccessToken: vi.fn() }));
vi.mock("@/auth/active-organization", async (importActual) => {
  const actual =
    await importActual<typeof import("@/auth/active-organization")>();
  return { ...actual, activeOrganizationId: vi.fn() };
});
vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: vi.fn(),
}));
vi.mock("@/features/admin/api/use-access-me", () => ({
  useAccessMe: vi.fn(),
}));
vi.mock("@/features/admin/api/use-admin-users", () => ({
  useAdminUsers: vi.fn(),
}));
vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));
vi.mock("@/features/identity/api/use-users");
vi.mock("@/features/admin/ui/UserDetailDrawer", () => ({
  UserDetailDrawer: () => <div>user-detail-drawer</div>,
}));

function withQueryClient({ children }: Readonly<{ children: ReactNode }>) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(useAuth).mockReturnValue({
    user: { profile: {} },
    signinRedirect: vi.fn(),
  } as unknown as ReturnType<typeof useAuth>);
  vi.mocked(getAccessToken).mockReturnValue("token");
  vi.mocked(activeOrganizationId).mockReturnValue("acme");
  vi.mocked(useMyOrganizations).mockReturnValue({
    data: [{ id: "acme", name: "Acme Corp", kind: "ENTERPRISE" }],
  } as unknown as ReturnType<typeof useMyOrganizations>);
  vi.mocked(useAccessMe).mockReturnValue({
    data: { permissions: [], roles: [{ id: ROLE_ID, name: ROLE_NAME }] },
  } as unknown as ReturnType<typeof useAccessMe>);
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
  vi.mocked(useUsers).mockReturnValue({ data: undefined } as never);
  vi.mocked(useAdminUsers).mockReturnValue({
    data: {
      content: [
        {
          userId: "u1",
          displayName: "Alice",
          email: "alice@example.com",
          joinedAt: null,
          lastActiveAt: null,
          effectiveRoles: [
            {
              role: ROLE_NAME,
              via: "DIRECT",
              bindingId: 1,
              roleId: ROLE_ID,
              permissions: [],
            },
          ],
          memberStatus: "PRESENT",
          signedIn: true,
        },
      ],
      totalElements: 1,
      totalPages: 1,
      number: 0,
      size: 20,
    },
    isPending: false,
  } as never);
});

describe("the role chip across the two surfaces that draw it", () => {
  it("gives one role one colour on the profile and on the admin roster", () => {
    const profile = render(<MembershipList returnTo="/" />, {
      wrapper: withQueryClient,
    });
    const roster = render(<UsersPage />);

    const profileHue = within(profile.container)
      .getByText(ROLE_NAME)
      .style.getPropertyValue("--k");
    const rosterHue = within(roster.container)
      .getByText(ROLE_NAME)
      .style.getPropertyValue("--k");

    expect(profileHue).not.toBe("");
    expect(rosterHue).toBe(profileHue);
  });
});

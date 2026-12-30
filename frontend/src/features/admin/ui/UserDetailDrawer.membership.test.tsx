import { render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { usePermissions } from "@/features/admin/api/use-permissions";
import type { AdminUser } from "@/features/admin/domain/admin-user";
import { UserDetailDrawer } from "@/features/admin/ui/UserDetailDrawer";
import { openSlots } from "@/open-slots";
import { inEdition } from "@/test/edition-fixtures";
import { permissionState } from "@/test/permissions";

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));
vi.mock("@/features/admin/api/use-held-permissions", () => ({
  useHeldPermissions: () => new Set(),
}));
vi.mock("@/features/admin/api/use-revoke-role", () => ({
  useRevokeRole: () => ({ mutate: vi.fn(), isPending: false }),
}));
vi.mock("@/features/admin/ui/GrantRoleControl", () => ({
  GrantRoleControl: () => <p>grant a role</p>,
}));

const BOB: AdminUser = {
  userId: "bob",
  displayName: "Bob Lee",
  email: null,
  joinedAt: null,
  lastActiveAt: null,
  memberStatus: "PRESENT",
  signedIn: true,
  effectiveRoles: [],
};

function renderDrawer(user: AdminUser = BOB) {
  render(<UserDetailDrawer user={user} isOpen onClose={vi.fn()} />, {
    wrapper: inEdition({
      ...openSlots,
      MemberRemoval: ({ userId, name }) => (
        <p>
          removal of {name} ({userId})
        </p>
      ),
    }),
  });
}

beforeEach(() => {
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
});

describe("UserDetailDrawer, the membership", () => {
  it("offers an Owner the edition's removal", () => {
    // when
    renderDrawer();

    // then
    expect(screen.getByText("removal of Bob Lee (bob)")).toBeInTheDocument();
  });

  it("offers nothing to anybody else", () => {
    // given
    vi.mocked(usePermissions).mockReturnValue(
      permissionState((code) => code !== "organization:delete"),
    );

    // when
    renderDrawer();

    // then
    expect(screen.queryByText(/removal of/)).not.toBeInTheDocument();
  });

  it("offers nothing for a person no account is known for yet", () => {
    // when
    renderDrawer({ ...BOB, userId: null, signedIn: false });

    // then
    expect(screen.queryByText(/removal of/)).not.toBeInTheDocument();
  });

  it("offers a role to a person who is here", () => {
    // when
    renderDrawer();

    // then
    expect(screen.getByText("grant a role")).toBeInTheDocument();
  });

  it("offers no role to a deactivated person, whose roles stay revocable", () => {
    // when
    renderDrawer({
      ...BOB,
      memberStatus: "DEACTIVATED",
      effectiveRoles: [
        {
          role: "Admin",
          via: "DIRECT",
          bindingId: 3,
          roleId: 2,
          permissions: [],
        },
      ],
    });

    // then
    expect(screen.queryByText("grant a role")).not.toBeInTheDocument();
    expect(screen.getByText("Admin")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Revoke" })).toBeEnabled();
    expect(screen.getByText("removal of Bob Lee (bob)")).toBeInTheDocument();
  });
});

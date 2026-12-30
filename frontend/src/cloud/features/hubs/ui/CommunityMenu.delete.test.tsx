import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { renderInEdition } from "@/cloud/edition.test-helpers";
import type { ManagementAccess } from "@/features/community/api/use-management-access";
import type { Community } from "@/features/community/domain/community";
import { CommunityMenu } from "@/features/community/ui/CommunityMenu";

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
});

const { useCurrentOrganizationMock, usePermissionsMock } = vi.hoisted(() => ({
  useCurrentOrganizationMock: vi.fn(
    (): { data: { kind: string } | undefined } => ({ data: undefined }),
  ),
  usePermissionsMock: vi.fn((): { can: (permission: string) => boolean } => ({
    can: () => false,
  })),
}));

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: useCurrentOrganizationMock,
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: usePermissionsMock,
}));

// Leave community's own behaviour lives in CommunityMenu.leave.test.tsx; here
// it stays ready and non-hub so it never interferes with these assertions.
vi.mock("@/features/community/api/use-leave-community", () => ({
  useLeaveCommunity: () => ({
    isReady: true,
    isHub: false,
    isPending: false,
    error: null,
    leave: vi.fn(),
  }),
}));

vi.mock("@/features/community/api/use-communities", () => ({
  useArchiveCommunity: vi.fn(() => ({
    isPending: false,
    error: null,
    mutate: vi.fn(),
  })),
}));

vi.mock("@/cloud/features/hubs/api/use-delete-hub", () => ({
  useDeleteHub: vi.fn(() => ({
    isPending: false,
    error: null,
    mutate: vi.fn(),
  })),
}));

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ signinRedirect: vi.fn() }),
}));

const community: Community = {
  id: 1,
  slug: "backend-guild",
  name: "Backend Guild",
  kindId: 1,
  kind: "Guild",
  description: "Patterns and practices.",
  status: "ACTIVE",
  memberCount: 120,
  mentoringEnabled: false,
  createdAt: "2026-05-31T10:00:00Z",
  updatedAt: "2026-05-31T10:00:00Z",
};

function fullAccess(overrides?: Partial<ManagementAccess>): ManagementAccess {
  return {
    editCommunity: true,
    lookAndFeel: true,
    members: true,
    contributionPolicy: true,
    archive: true,
    managementPolicy: true,
    curation: true,
    health: true,
    invite: true,
    communication: true,
    credit: true,
    audience: true,
    any: true,
    member: true,
    isLoading: false,
    ...overrides,
  };
}

function menu() {
  return (
    <MemoryRouter>
      <CommunityMenu
        community={community}
        slug="backend-guild"
        access={fullAccess()}
      />
    </MemoryRouter>
  );
}

function renderMenu() {
  return renderInEdition(menu());
}

async function openMenu() {
  await user.click(screen.getByRole("button", { name: /community actions/i }));
}

describe("CommunityMenu delete in the Cloud", () => {
  afterEach(() => {
    useCurrentOrganizationMock.mockReturnValue({ data: undefined });
    usePermissionsMock.mockReturnValue({ can: () => false });
  });

  it("offers Delete for a hub org owner, withholds Archive, and opens its dialog", async () => {
    // given
    useCurrentOrganizationMock.mockReturnValue({ data: { kind: "HUB" } });
    usePermissionsMock.mockReturnValue({ can: () => true });

    // when
    renderMenu();
    await openMenu();

    // then
    const deleteItem = screen.getByRole("menuitem", { name: "Delete" });
    expect(deleteItem).toBeInTheDocument();
    expect(screen.queryByRole("menuitem", { name: "Archive" })).toBeNull();

    // when opened
    await user.click(deleteItem);

    // then
    expect(screen.getByRole("alertdialog")).toBeInTheDocument();
  });

  it("keeps the deletion dialog open while the organization it removes refetches away", async () => {
    // given
    useCurrentOrganizationMock.mockReturnValue({ data: { kind: "HUB" } });
    usePermissionsMock.mockReturnValue({ can: () => true });
    const { rerender } = renderMenu();
    await openMenu();
    await user.click(screen.getByRole("menuitem", { name: "Delete" }));

    // when - the deletion's invalidation empties the current organization
    useCurrentOrganizationMock.mockReturnValue({ data: undefined });
    rerender(menu());

    // then - the dialog outlives the refetch, so its success handler can still send the caller on
    expect(screen.getByRole("alertdialog")).toBeInTheDocument();
  });

  it("withholds both Archive and Delete for a hub org without the permission", async () => {
    // given - a member of a hub org who lacks organization:delete
    useCurrentOrganizationMock.mockReturnValue({ data: { kind: "HUB" } });
    usePermissionsMock.mockReturnValue({ can: () => false });

    // when
    renderMenu();
    await openMenu();

    // then
    expect(screen.queryByRole("menuitem", { name: "Archive" })).toBeNull();
    expect(screen.queryByRole("menuitem", { name: "Delete" })).toBeNull();
  });
});

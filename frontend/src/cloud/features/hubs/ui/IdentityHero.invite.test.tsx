import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";

import { renderInEdition } from "@/cloud/edition.test-helpers";
import type { CommunityDialogProps } from "@/edition";
import {
  type ManagementAccess,
  useManagementAccess,
} from "@/features/community/api/use-management-access";
import {
  useMembers,
  useMyMembership,
} from "@/features/community/api/use-membership";
import type { Community } from "@/features/community/domain/community";
import { IdentityHero } from "@/features/community/ui/IdentityHero";
import { useUsers } from "@/features/identity/api/use-users";

const { useCurrentOrganizationMock } = vi.hoisted(() => ({
  useCurrentOrganizationMock: vi.fn(),
}));

vi.mock("@/features/community/ui/HeroAmbientField", () => ({
  HeroAmbientField: () => null,
}));

vi.mock("@/features/community/ui/JoinAction", () => ({
  JoinAction: () => <div>join-action</div>,
}));
vi.mock("@/features/community/ui/CommunityMenu", () => ({
  CommunityMenu: () => <div>community-menu</div>,
}));
vi.mock("@/features/community/api/use-membership", () => ({
  useMyMembership: vi.fn(),
  useMembers: vi.fn(),
}));
vi.mock("@/features/community/api/use-management-access", () => ({
  useManagementAccess: vi.fn(),
}));
vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: useCurrentOrganizationMock,
}));
vi.mock("@/cloud/features/companies/api/use-company", () => ({
  useCompany: () => ({ data: undefined }),
  useIsOwner: () => false,
  useMayInviteColleagues: () => false,
}));
// The dialog's own behaviour is InviteDialog.test.tsx's; here it only has to be the Cloud's,
// opened for the community shown.
vi.mock("@/cloud/features/hubs/ui/InviteDialog", () => ({
  InviteDialog: ({ community, isOpen }: CommunityDialogProps) =>
    isOpen ? (
      <div role="dialog" aria-label="invite-dialog">
        {community.name}
      </div>
    ) : null,
}));
vi.mock("@/features/identity/api/use-users", () => ({
  useUsers: vi.fn(),
}));

function accessWithInvite(invite: boolean): ManagementAccess {
  return {
    editCommunity: false,
    lookAndFeel: false,
    members: false,
    contributionPolicy: false,
    archive: false,
    managementPolicy: false,
    curation: false,
    health: false,
    invite,
    communication: false,
    credit: false,
    audience: false,
    any: invite,
    member: true,
    isLoading: false,
  };
}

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

function renderHero({
  organizationKind,
  access,
}: Readonly<{ organizationKind: string; access: ManagementAccess }>) {
  vi.mocked(useManagementAccess).mockReturnValue(access);
  useCurrentOrganizationMock.mockReturnValue({
    data: { kind: organizationKind },
  });
  vi.mocked(useMyMembership).mockReturnValue({
    data: null,
    isError: false,
  } as never);
  vi.mocked(useMembers).mockReturnValue({ data: { content: [] } } as never);
  vi.mocked(useUsers).mockReturnValue({ data: {} } as never);
  return renderInEdition(
    <MemoryRouter>
      <IdentityHero community={community} slug="backend-guild" />
    </MemoryRouter>,
  );
}

describe("IdentityHero in the Cloud", () => {
  it("offers Invite people in a hub org when the invite axis is open", () => {
    // when
    renderHero({
      organizationKind: "HUB",
      access: accessWithInvite(true),
    });

    // then
    expect(
      screen.getByRole("button", { name: /invite people/i }),
    ).toBeInTheDocument();
  });

  it("opens the Cloud's invite for the community shown from the share glyph", async () => {
    // given
    const user = userEvent.setup({ delay: null });
    renderHero({
      organizationKind: "HUB",
      access: accessWithInvite(true),
    });

    // when
    await user.click(screen.getByRole("button", { name: /invite people/i }));

    // then
    expect(
      screen.getByRole("dialog", { name: "invite-dialog" }),
    ).toHaveTextContent("Backend Guild");
  });

  it("withholds Invite people in a hub org when the invite axis is closed", () => {
    // when
    renderHero({
      organizationKind: "HUB",
      access: accessWithInvite(false),
    });

    // then
    expect(screen.queryByRole("button", { name: /invite people/i })).toBeNull();
  });

  it("withholds Invite people in an enterprise org even when the invite axis is open", () => {
    // when - the kind gate wins over the policy axis
    renderHero({
      organizationKind: "ENTERPRISE",
      access: accessWithInvite(true),
    });

    // then
    expect(screen.queryByRole("button", { name: /invite people/i })).toBeNull();
  });
});

import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";

import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { CommunityShell } from "@/features/community/ui/CommunityShell";
import { ThemeProvider } from "@/theme/ThemeProvider";

vi.mock("@/features/strands/api/use-guild-nerve", () => ({
  useGuildPlace: vi.fn(),
}));
vi.mock("@/features/community/ui/VisitingBar", () => ({
  VisitingFrame: (props: { children: unknown }) => props.children,
}));
vi.mock("@/features/community/api/use-communities", () => ({
  useCommunity: vi.fn(() => ({
    isLoading: false,
    isError: false,
    data: {
      id: 1,
      slug: "backend-guild",
      name: "Backend Guild",
      kindId: 1,
      memberCount: 120,
    },
  })),
  useCommunities: () => ({ data: { content: [] } }),
}));

const noAccess = {
  editCommunity: false,
  lookAndFeel: false,
  members: false,
  contributionPolicy: false,
  archive: false,
  managementPolicy: false,
  curation: false,
  health: false,
  invite: false,
  communication: false,
  credit: false,
  audience: false,
  any: false,
  member: true,
  isLoading: false,
};

vi.mock("@/features/community/api/use-management-access", () => ({
  useManagementAccess: vi.fn(() => noAccess),
}));

// Defaults to a pending/enterprise-like org so any test that forgets to opt in
// still exercises the plain (non-hub) shell rather than erroring on missing data.
vi.mock("@/features/mentoring/api/use-mentoring", () => ({
  useHasMentoring: () => false,
}));

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: vi.fn(() => ({ data: undefined })),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(() => ({ can: () => false, isLoading: false })),
}));
// The notification bell in the shell top bars; no QueryClientProvider here, so its query is stubbed.
vi.mock("@/features/communication/api/use-unread-count", () => ({
  useUnreadCount: () => ({ data: 0 }),
}));

// The onboarding affordance in both top bars; no QueryClientProvider here, so its query is stubbed.
vi.mock("@/features/onboarding/api/use-onboarding", () => ({
  useOnboarding: () => ({ data: undefined }),
  useRecordVisit: () => ({ mutate: vi.fn() }),
  useAssignOnboarding: () => ({ mutate: vi.fn() }),
  useCloseOnboarding: () => ({ mutate: vi.fn() }),
}));

// Both chips share the "Switch community" accessible label (see
// CommunitySwitcher.tsx), so the hub's identity chip is mocked to a
// distinguishable stub rather than asserted on by label.
vi.mock("@/features/community/ui/CommunityIdentityChip", () => ({
  CommunityIdentityChip: ({ current }: { current: { name: string } }) => (
    <div data-testid="hub-switcher">{current.name}</div>
  ),
}));

// AccountMenu (rendered inside the shell) needs auth + /me.
vi.mock("@/auth/session", () => ({
  useAuth: () => ({
    user: {
      profile: {
        preferred_username: "alice",
        sub: "sub-1",
        email: "alice@example.com",
      },
    },
    signoutRedirect: vi.fn(),
  }),
}));

vi.mock("@/features/identity/api/use-me", () => ({
  useMe: () => ({
    data: {
      id: "sub-1",
      displayName: "Alice Anderson",
      email: "alice@example.com",
    },
  }),
}));

function renderShell(location = "/communities/backend-guild") {
  render(
    <ThemeProvider>
      <MemoryRouter initialEntries={[location]}>
        <Routes>
          <Route path="/communities/:slug" element={<CommunityShell />}>
            <Route index element={<p>overview-panel</p>} />
            <Route path="me/expertise" element={<p>my-expertise-panel</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ThemeProvider>,
  );
}

function mockKind(kind: "HUB" | "ENTERPRISE") {
  vi.mocked(useCurrentOrganization).mockReturnValue({
    data: { id: "backend-guild", name: "Backend Guild", kind },
  } as never);
}

const bar = () => within(screen.getByTestId("community-bar"));

async function ownPages() {
  const user = userEvent.setup({ delay: null });
  await user.click(bar().getByRole("button", { name: "Account" }));
  return within(screen.getByRole("menu"));
}

describe("CommunityShell by organization kind", () => {
  it("names a hub's one community and leads to no list of communities", () => {
    // given
    mockKind("HUB");

    // when
    renderShell();

    // then
    expect(screen.getAllByTestId("hub-switcher")).toHaveLength(1);
    expect(
      screen.queryByRole("link", { name: "All communities" }),
    ).not.toBeInTheDocument();
  });

  it("leads an organization's member back to all of its communities", () => {
    // given
    mockKind("ENTERPRISE");

    // when
    renderShell();

    // then
    expect(
      bar().getByRole("link", { name: "All communities" }),
    ).toHaveAttribute("href", "/communities");
  });

  it("keeps a hub member's own pages under the community", async () => {
    // given
    mockKind("HUB");
    renderShell();

    // when
    const menu = await ownPages();

    // then
    expect(menu.getByRole("menuitem", { name: "My impact" })).toHaveAttribute(
      "href",
      "/communities/backend-guild/me/impact",
    );
    expect(
      menu.getByRole("menuitem", { name: "My expertise" }),
    ).toHaveAttribute("href", "/communities/backend-guild/me/expertise");
  });

  it("keeps an organization member's own pages above every community", async () => {
    // given
    mockKind("ENTERPRISE");
    renderShell();

    // when
    const menu = await ownPages();

    // then
    expect(menu.getByRole("menuitem", { name: "My impact" })).toHaveAttribute(
      "href",
      "/me/impact",
    );
  });

  it("lights no place on the member's own expertise page", () => {
    // given
    mockKind("HUB");

    // when
    renderShell("/communities/backend-guild/me/expertise");

    // then
    expect(screen.getByText("my-expertise-panel")).toBeInTheDocument();
    expect(bar().queryByRole("link", { current: "page" })).toBeNull();
  });
});

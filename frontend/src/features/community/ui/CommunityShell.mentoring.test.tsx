import { render, screen, within } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";

import { CommunityShell } from "@/features/community/ui/CommunityShell";
import { ThemeProvider } from "@/theme/ThemeProvider";

// The Mentoring rail entry, shown only for a community that switched mentoring on.

const mentoring = vi.hoisted(() => ({
  enabled: false,
  member: true,
}));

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
      mentoringEnabled: mentoring.enabled,
    },
  })),
  useCommunities: () => ({ data: { content: [] } }),
}));

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: vi.fn(() => ({ data: undefined })),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(() => ({ can: () => false, isLoading: false })),
}));

// No QueryClientProvider here, so the bell and onboarding queries are stubbed.
vi.mock("@/features/communication/api/use-unread-count", () => ({
  useUnreadCount: () => ({ data: 0 }),
}));

vi.mock("@/features/onboarding/api/use-onboarding", () => ({
  useOnboarding: () => ({ data: undefined }),
  useRecordVisit: () => ({ mutate: vi.fn() }),
  useAssignOnboarding: () => ({ mutate: vi.fn() }),
  useCloseOnboarding: () => ({ mutate: vi.fn() }),
}));

vi.mock("@/features/community/api/use-management-access", () => ({
  useManagementAccess: vi.fn(() => ({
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
    member: mentoring.member,
    isLoading: false,
  })),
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

function renderShell(location: string) {
  render(
    <ThemeProvider>
      <MemoryRouter initialEntries={[location]}>
        <Routes>
          <Route path="/communities/:slug" element={<CommunityShell />}>
            <Route index element={<p>overview-panel</p>} />
            <Route path="people" element={<p>people-panel</p>} />
            <Route path="mentoring" element={<p>mentoring-panel</p>} />
            <Route path="me/mentoring/:id" element={<p>journal-panel</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ThemeProvider>,
  );
}

const mentoringLink = () =>
  screen.queryByRole("link", { name: "Mentoring", hidden: true });

describe("CommunityShell mentoring page", () => {
  it.each([
    { why: "mentoring is off", enabled: false, member: true },
    { why: "for a visitor", enabled: true, member: false },
  ])("is not offered $why", ({ enabled, member }) => {
    // given
    mentoring.enabled = enabled;
    mentoring.member = member;

    // when
    renderShell("/communities/backend-guild/people");

    // then
    expect(screen.getByText("people-panel")).toBeInTheDocument();
    expect(mentoringLink()).toBeNull();
  });

  it("stands beside the members, and lights People", () => {
    // given
    mentoring.enabled = true;
    mentoring.member = true;

    // when
    renderShell("/communities/backend-guild/mentoring");

    // then
    expect(mentoringLink()).toHaveAttribute(
      "href",
      "/communities/backend-guild/mentoring",
    );
    expect(mentoringLink()).toHaveAttribute("aria-current", "page");
    expect(
      within(screen.getByRole("navigation", { name: "Community" })).getByRole(
        "link",
        { name: "People" },
      ),
    ).toHaveAttribute("aria-current", "page");
  });
});

import { render, screen, within } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";

import { useCommunityCrumbs } from "@/features/community/ui/community-chrome";
import { CommunityShell } from "@/features/community/ui/CommunityShell";
import { ThemeProvider } from "@/theme/ThemeProvider";

vi.mock("@/features/strands/api/use-guild-nerve", () => ({
  useGuildPlace: vi.fn(),
}));
vi.mock("@/features/community/ui/VisitingBar", () => ({
  VisitingFrame: (props: { name: string; children: unknown }) => (
    <>
      <p>visiting-frame {props.name}</p>
      {props.children}
    </>
  ),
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

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: vi.fn(() => ({ data: undefined })),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(() => ({ can: () => false, isLoading: false })),
}));

vi.mock("@/features/communication/api/use-unread-count", () => ({
  useUnreadCount: () => ({ data: 4 }),
}));

// The onboarding affordance in both top bars; no QueryClientProvider here, so its query is stubbed.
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

// Mirrors SessionDetailPage/OccurrencePreviewPage: the page registers its own
// crumb once loaded. Without it, this stub's crumb would be indistinguishable
// from a still-loading page, which Breadcrumb (correctly, per the hub-org
// test) renders as the trail's un-linked current step rather than as a link -
// exactly the ambiguity a parent crumb cannot resolve on its own.
function Panel() {
  useCommunityCrumbs([{ label: "Weekly sync" }]);
  return <p>panel</p>;
}

function renderAt(path: string, routePath: string) {
  render(
    <ThemeProvider>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/communities/:slug" element={<CommunityShell />}>
            <Route path={routePath} element={<Panel />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ThemeProvider>,
  );
}

// Only SessionDetailPage.tsx:92 reaches this: on its loading and not-found
// branches it registers no crumb at all. OccurrencePreviewPage.tsx:51 always
// registers one, defaulting to the literal "Session" - this stub mirrors the
// SessionDetailPage case, the one that actually produces the empty-crumb state.
function renderAtBeforeCrumb(path: string, routePath: string) {
  render(
    <ThemeProvider>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/communities/:slug" element={<CommunityShell />}>
            <Route path={routePath} element={<p>panel</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ThemeProvider>,
  );
}

describe("CommunityShell section ownership", () => {
  it("frames every page with the Visiting bar, named after the community", () => {
    // when
    renderAt("/communities/backend-guild/sessions/41", "sessions/:sessionId");

    // then
    const frame = screen.getByText("visiting-frame Backend Guild");
    expect(frame.compareDocumentPosition(screen.getByText("panel"))).toBe(
      Node.DOCUMENT_POSITION_FOLLOWING,
    );
  });

  // Both halves of one declaration, asserted together on purpose: a fix that lands only the crumb
  // leaves the bar saying the session is somewhere else.
  it.each([
    ["a session", "sessions/41", "sessions/:sessionId"],
    [
      "an occurrence preview",
      "series/7/occurrences/2026-08-13",
      "series/:seriesId/occurrences/:date",
    ],
  ])(
    "names Sessions as the parent of %s and keeps it lit",
    (_, path, route) => {
      // when
      renderAt(`/communities/backend-guild/${path}`, route);

      // then
      const crumbs = within(
        screen.getByRole("navigation", { name: "Breadcrumb" }),
      );
      expect(crumbs.getByRole("link", { name: "Sessions" })).toHaveAttribute(
        "href",
        "/communities/backend-guild/schedule",
      );
      expect(crumbs.getByText("Weekly sync")).toHaveAttribute(
        "aria-current",
        "page",
      );
      expect(litPlace()).toHaveTextContent("Sessions");
    },
  );

  // Before the page has a crumb of its own (loading, or SessionDetailPage's not-found branch), a
  // bare parent would read as the current page.
  it("draws no trail before the page has a crumb of its own", () => {
    // when
    renderAtBeforeCrumb(
      "/communities/backend-guild/sessions/41",
      "sessions/:sessionId",
    );

    // then
    expect(
      screen.queryByRole("navigation", { name: "Breadcrumb" }),
    ).not.toBeInTheDocument();
    expect(litPlace()).toHaveTextContent("Sessions");
  });
});

function litPlace() {
  return within(
    screen.getByRole("navigation", { name: "Community" }),
  ).getByRole("link", { current: "page" });
}

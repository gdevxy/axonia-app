import { render, renderHook, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactNode } from "react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  organizationSettingsGroups,
  visibleGroups,
} from "@/components/patterns/settings-nav";
import {
  forgetAppLocation,
  useRememberAppLocation,
} from "@/components/patterns/settings-return";
import { SettingsShell } from "@/components/patterns/SettingsShell";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { ThemeProvider } from "@/theme/ThemeProvider";

vi.mock("@/auth/session", () => ({
  useAuth: () => ({
    user: { profile: { preferred_username: "alice", sub: "sub-1" } },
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
vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: vi.fn(() => ({ data: { kind: "ENTERPRISE" } })),
}));
// AccountMenu needs this to decide whether to offer Organization settings; not what these tests are about.
vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: () => ({ can: () => true, isLoading: false }),
}));
// The notification bell; no QueryClientProvider here, so its query is stubbed.
vi.mock("@/features/communication/api/use-unread-count", () => ({
  useUnreadCount: () => ({ data: 4 }),
}));
vi.mock("@/features/onboarding/api/use-onboarding", () => ({
  useOnboarding: () => ({ data: undefined }),
  useRecordVisit: () => ({ mutate: vi.fn() }),
  useCloseOnboarding: () => ({ mutate: vi.fn() }),
}));
// The bar's tenant identity: OrganizationSwitcher reads the membership list directly, not `useCurrentOrganization`, so it needs its own real stub.
vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: () => ({
    data: [{ id: "default", name: "Acme Engineering", badgeUrl: null }],
  }),
}));
// The HUB branch of the same chip (CommunityIdentityChip, fed by the caller's own one-community list) - a stub community, only exercised by the HUB-kind tests below.
const acmeHub = {
  id: 1,
  slug: "acme-hub",
  name: "Acme Hub",
  kindId: 1,
  memberCount: 42,
};
vi.mock("@/features/community/api/use-communities", () => ({
  useCommunities: () => ({ data: { content: [acmeHub] } }),
}));

vi.mock("@/features/mentoring/api/use-mentoring", () => ({
  useHasMentoring: () => false,
}));

const mockUseCurrentOrganization = vi.mocked(useCurrentOrganization);
function renderShell(
  options: Readonly<{
    base?: string;
    backTo?: string;
    backTabLabel?: string;
    initialPath?: string;
  }> = {},
) {
  const {
    base = "/settings/organization",
    backTo = "/communities",
    backTabLabel = "Communities",
    initialPath = "/settings/organization/users",
  } = options;
  const groups = visibleGroups(organizationSettingsGroups("ENTERPRISE", []), {
    can: () => true,
  });
  return render(
    <ThemeProvider>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route
            element={
              <SettingsShell
                base={base}
                title="Organization settings"
                backTo={backTo}
                backTabLabel={backTabLabel}
                groups={groups}
              />
            }
          >
            <Route path={`${base}/users`} element={<p>Users page</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ThemeProvider>,
  );
}

const bar = () => within(screen.getByTestId("settings-bar"));
const side = () => within(screen.getByTestId("settings-side"));

/** Puts the member somewhere in the app, as having been there before opening settings. */
function rememberVisit(path: string) {
  renderHook(() => useRememberAppLocation(), {
    wrapper: ({ children }: Readonly<{ children: ReactNode }>) => (
      <MemoryRouter initialEntries={[path]}>{children}</MemoryRouter>
    ),
  }).unmount();
}

describe("SettingsShell", () => {
  beforeEach(() => {
    localStorage.clear();
    forgetAppLocation();
    mockUseCurrentOrganization.mockReturnValue({
      data: { kind: "ENTERPRISE" },
    } as never);
  });

  it("lists the settings sections beside the page", () => {
    renderShell();
    const rail = side();
    // The full ordered link set, not just an absent "Communities" tautology: this fails the
    // moment anything other than the catalogue's own sections leaks in (a stray primary destination, or the way out returning as a card).
    const names = rail.getAllByRole("link").map((link) => link.textContent);
    expect(names).toEqual([
      "General",
      "Vocabulary",
      "Notifications",
      "Users",
      "Member names",
      "Roles",
      "Group access",
      "Directory sync",
      "Data export",
    ]);
    expect(rail.getByRole("link", { name: "Users" })).toHaveAttribute(
      "href",
      "/settings/organization/users",
    );
    expect(
      rail.queryByText("Organization", { selector: "p" }),
    ).not.toBeInTheDocument();
    // No header text is drawn (chrome: "none"), but the landmark still carries the group's
    // name so it stays distinguishable from the other <nav> regions in the rail.
    expect(
      rail.getByRole("navigation", { name: "Organization" }),
    ).toBeInTheDocument();
    expect(
      rail.getByText("People & access", { selector: "p" }),
    ).toBeInTheDocument();
  });

  it("is left from the bar, never from the list of sections", () => {
    // when
    renderShell();

    // then
    expect(
      bar().getByRole("link", { name: "Back to the app" }),
    ).toHaveAttribute("href", "/communities");
    expect(bar().getByText("Organization settings")).toBeInTheDocument();
    expect(side().queryByRole("link", { name: /^Back to/ })).toBeNull();
  });

  it("goes back to what the member was doing, not to a fixed list", () => {
    rememberVisit("/communities/acme/events?tab=past");
    renderShell();
    expect(
      bar().getByRole("link", { name: "Back to the app" }),
    ).toHaveAttribute("href", "/communities/acme/events?tab=past");
    // The tab bar keeps the fixed destination: a tab names a place, the arrow means back.
    const tabs = within(screen.getByTestId("settings-tabs"));
    expect(tabs.getByRole("link", { name: "Communities" })).toHaveAttribute(
      "href",
      "/communities",
    );
  });

  it("names the surface, and nothing the list already says", () => {
    // Deliberately not a breadcrumb: settings is reached from the account menu, not by
    // drilling down, so a trail would invent a parent - and the lit section plus the page's own heading already name the section twice over.
    renderShell();
    expect(bar().getByText("Organization settings")).toBeInTheDocument();
    expect(screen.queryByRole("navigation", { name: "Breadcrumb" })).toBeNull();
    expect(bar().queryByText("Users")).toBeNull();
  });

  it("falls back to the surface's own destination when there is no history", () => {
    // A hub's settings sit under its own community, so a cold open - a bookmark, a reload, a legacy /admin/* path - lands there rather than at the top-level list.
    renderShell({
      base: "/communities/acme-hub/settings/organization",
      backTo: "/communities/acme-hub",
      backTabLabel: "Community",
      initialPath: "/communities/acme-hub/settings/organization/users",
    });
    expect(
      bar().getByRole("link", { name: "Back to the app" }),
    ).toHaveAttribute("href", "/communities/acme-hub");
  });

  it("carries the account menu in the bar", async () => {
    const user = userEvent.setup({ delay: null });
    renderShell();
    await user.click(bar().getByRole("button", { name: "Account" }));
    expect(screen.getByText("Alice Anderson")).toBeInTheDocument();
  });

  it("names the organization in the bar", () => {
    // when
    renderShell();

    // then
    expect(
      bar().getByLabelText("Organization: Acme Engineering"),
    ).toBeInTheDocument();
  });

  it("shows a hub's community identity instead of the organization switcher", () => {
    mockUseCurrentOrganization.mockReturnValue({
      data: { kind: "HUB" },
    } as never);
    renderShell();
    expect(bar().getByLabelText("Community: Acme Hub")).toBeInTheDocument();
    expect(bar().queryByLabelText(/^Organization:/)).not.toBeInTheDocument();
  });

  it("renders the routed section", () => {
    renderShell();
    expect(screen.getByText("Users page")).toBeInTheDocument();
  });

  it("marks the mobile Settings tab active on a section page, not the way out", () => {
    renderShell();
    const tabs = within(screen.getByTestId("settings-tabs"));
    expect(tabs.getByRole("link", { name: "Communities" })).not.toHaveAttribute(
      "aria-current",
    );
    expect(tabs.getByRole("link", { name: "Settings" })).toHaveAttribute(
      "aria-current",
      "page",
    );
  });

  it("does not light the back tab for every page under a hub's own community, an ancestor of the whole settings surface", () => {
    renderShell({
      base: "/communities/acme-hub/settings/organization",
      backTo: "/communities/acme-hub",
      initialPath: "/communities/acme-hub/settings/organization/users",
    });
    const tabs = within(screen.getByTestId("settings-tabs"));
    expect(tabs.getByRole("link", { name: "Communities" })).not.toHaveAttribute(
      "aria-current",
    );
    expect(tabs.getByRole("link", { name: "Settings" })).toHaveAttribute(
      "aria-current",
      "page",
    );
  });
});

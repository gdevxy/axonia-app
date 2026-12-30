import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";

import { useManagementAccess } from "@/features/community/api/use-management-access";
import { CommunityShell } from "@/features/community/ui/CommunityShell";
import { useGuildPlace } from "@/features/strands/api/use-guild-nerve";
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

// The shell reads the organization to tell a hub: enterprise-like here.
vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: vi.fn(() => ({ data: undefined })),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(() => ({ can: () => false, isLoading: false })),
}));

// The notification bell in both top bars; no QueryClientProvider here, so its query is stubbed.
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

// AccountMenu (now rendered inside the shell) needs auth + /me.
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

// Registers both destinations regardless of which the caller visits: cheaper than
// building a one-off tree per test, and a route neither the location nor an
// assertion reaches has no effect on the other.
function renderShell(location = "/communities/backend-guild") {
  render(
    <ThemeProvider>
      <MemoryRouter initialEntries={[location]}>
        <Routes>
          <Route path="/communities/:slug" element={<CommunityShell />}>
            <Route index element={<p>overview-panel</p>} />
            <Route path="expertise" element={<p>expertise-panel</p>} />
            <Route path="expertise/curation" element={<p>curation-panel</p>} />
            <Route path="settings/policy" element={<p>policy-panel</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ThemeProvider>,
  );
}

const bar = () => within(screen.getByTestId("community-bar"));
const places = () =>
  within(screen.getByRole("navigation", { name: "Community" }));
const tabs = () => within(screen.getByTestId("community-tabs"));
const labels = (found: ReturnType<typeof places>) =>
  found.getAllByRole("link").map((link) => link.textContent);

describe("CommunityShell", () => {
  it("carries the community, its places and the routed page", () => {
    // when
    renderShell();

    // then
    expect(
      bar().getByRole("button", { name: /switch community/i }),
    ).toBeInTheDocument();
    expect(
      bar().getByRole("link", { name: "All communities" }),
    ).toHaveAttribute("href", "/communities");
    expect(labels(places())).toEqual([
      "Home",
      "Sessions",
      "Subjects",
      "Library",
      "Ideas",
      "People",
    ]);
    expect(places().getByRole("link", { name: "Sessions" })).toHaveAttribute(
      "href",
      "/communities/backend-guild/schedule",
    );
    expect(screen.getByText("overview-panel")).toBeInTheDocument();
  });

  it("marks only the place that is open", () => {
    // when
    renderShell();

    // then
    expect(
      places()
        .getAllByRole("link", { current: "page" })
        .map((link) => link.textContent),
    ).toEqual(["Home"]);
  });

  it("opens the account menu from the bar", async () => {
    // given
    const user = userEvent.setup({ delay: null });
    renderShell();

    // when
    await user.click(bar().getByRole("button", { name: "Account" }));

    // then
    expect(screen.getByText("Alice Anderson")).toBeInTheDocument();
  });

  // A badge nobody sees does nothing: the bell belongs in every shell, not only on the list.
  it("carries the notification bell", () => {
    // when
    renderShell();

    // then
    expect(
      bar().getByRole("button", { name: "Notifications, 4 unread" }),
    ).toBeInTheDocument();
  });

  it("offers the first four places at the foot of a phone and the rest behind More", async () => {
    // given
    const user = userEvent.setup({ delay: null });
    renderShell();

    expect(labels(tabs())).toEqual(["Home", "Sessions", "Subjects", "Library"]);

    // when
    await user.click(tabs().getByRole("button", { name: "More" }));

    // then
    const sheet = within(await screen.findByRole("dialog"));
    expect(labels(sheet)).toEqual(["Ideas", "People"]);
    expect(sheet.getByRole("link", { name: "Ideas" })).toHaveAttribute(
      "href",
      "/communities/backend-guild/backlog",
    );
  });

  it("leaves Health out for a plain member", () => {
    // when
    renderShell();

    // then
    expect(places().queryByRole("link", { name: "Health" })).toBeNull();
  });

  it("offers Health to whoever may read it", () => {
    // given
    vi.mocked(useManagementAccess).mockReturnValueOnce({
      ...noAccess,
      health: true,
      any: true,
    });

    // when
    renderShell();

    // then
    expect(places().getByRole("link", { name: "Health" })).toHaveAttribute(
      "href",
      "/communities/backend-guild/health",
    );
  });

  it("offers Curation beside the subjects to whoever may curate", () => {
    // given
    vi.mocked(useManagementAccess).mockReturnValueOnce({
      ...noAccess,
      curation: true,
      any: true,
    });

    // when
    renderShell("/communities/backend-guild/expertise/curation");

    // then
    const pages = within(
      screen.getByRole("navigation", { name: "In this place" }),
    );
    expect(pages.getByRole("link", { name: "Curation" })).toHaveAttribute(
      "aria-current",
      "page",
    );
    expect(pages.getByRole("link", { name: "Subjects" })).not.toHaveAttribute(
      "aria-current",
    );
    expect(places().getByRole("link", { name: "Subjects" })).toHaveAttribute(
      "aria-current",
      "page",
    );
  });

  it("leaves Curation out for a plain member", () => {
    // when
    renderShell("/communities/backend-guild/expertise");

    // then
    expect(screen.queryByRole("link", { name: "Curation" })).toBeNull();
  });

  it("lets the keyboard skip the bar", async () => {
    // given
    const user = userEvent.setup({ delay: null });
    renderShell();

    // when
    await user.tab();
    await user.keyboard("{Enter}");

    // then
    expect(screen.getByRole("main")).toHaveFocus();
  });

  it("shows the community's picture on its pages and none on its settings", () => {
    // when
    renderShell();
    renderShell("/communities/backend-guild/settings/policy");

    // then
    expect(vi.mocked(useGuildPlace).mock.calls.map(([slug]) => slug)).toEqual(
      expect.arrayContaining(["backend-guild", ""]),
    );
    expect(vi.mocked(useGuildPlace)).toHaveBeenLastCalledWith("");
  });
});

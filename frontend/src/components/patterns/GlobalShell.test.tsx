import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";

import { GlobalShell } from "@/components/patterns/GlobalShell";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { permissionState } from "@/test/permissions";
import { ThemeProvider } from "@/theme/ThemeProvider";

// AccountMenu (now rendered inside the shell) needs auth + /me.
const mentoring = vi.hoisted(() => ({ mine: false }));
vi.mock("@/features/mentoring/api/use-mentoring", () => ({
  useHasMentoring: () => mentoring.mine,
}));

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
vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

// A write hook with a query client behind it.
vi.mock("@/features/identity/api/use-time-zone", () => ({
  useReportObservedZone: () => undefined,
}));

// No QueryClientProvider here, so both OrganizationSwitcher's and AccountMenu's queries are stubbed.
vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: () => ({ data: undefined }),
}));
vi.mock("@/features/admin/ui/OrganizationSwitcher", () => ({
  OrganizationSwitcher: () => null,
}));
vi.mock("@/features/communication/api/use-unread-count", () => ({
  useUnreadCount: () => ({ data: 2 }),
}));
vi.mock("@/features/onboarding/api/use-onboarding", () => ({
  useOnboarding: () => ({ data: undefined }),
  useRecordVisit: () => ({ mutate: vi.fn() }),
  useCloseOnboarding: () => ({ mutate: vi.fn() }),
}));

const mockUsePermissions = vi.mocked(usePermissions);

function renderShell() {
  return render(
    <ThemeProvider>
      <MemoryRouter initialEntries={["/communities"]}>
        <Routes>
          <Route element={<GlobalShell />}>
            <Route path="/communities" element={<p>Page body</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </ThemeProvider>,
  );
}

afterEach(() => {
  mentoring.mine = false;
});

const bar = () => within(screen.getByTestId("global-bar"));

describe("GlobalShell", () => {
  it("keeps only destinations in the bar", () => {
    // given
    mockUsePermissions.mockReturnValue(permissionState(() => true));

    // when
    renderShell();

    // then
    const places = within(bar().getByRole("navigation", { name: "Primary" }));
    expect(places.getAllByRole("link").map((link) => link.textContent)).toEqual(
      ["Communities", "My impact", "My expertise", "Saved"],
    );
    expect(places.getByRole("link", { name: "Communities" })).toHaveAttribute(
      "aria-current",
      "page",
    );
  });

  it("offers My mentoring in the bar only with mentoring of one's own", () => {
    // given
    mockUsePermissions.mockReturnValue(permissionState(() => true));
    mentoring.mine = true;

    // when
    renderShell();

    // then
    expect(bar().getByRole("link", { name: "My mentoring" })).toHaveAttribute(
      "href",
      "/me/mentoring",
    );
  });

  it("carries the bell and the account menu once, in the bar", async () => {
    // given
    const user = userEvent.setup({ delay: null });
    mockUsePermissions.mockReturnValue(permissionState(() => true));
    renderShell();

    // when
    await user.click(bar().getByRole("button", { name: "Account" }));

    // then
    expect(screen.getByText("Alice Anderson")).toBeInTheDocument();
    expect(
      bar().getByRole("button", {
        name: "Notifications, 2 unread",
        hidden: true,
      }),
    ).toBeInTheDocument();
  });

  // A literal `getAllByRole("link")` assertion can never include
  // "Me": it is a `kind: "menu"` tab, rendered as a <button> that opens a
  // sheet, not a NavLink - the same distinction the mobile bar has always
  // drawn between a destination and a collapsed group. Querying both roles
  // in DOM order keeps the same intent (the three-tab bar, in this order)
  // without asserting something ShellTabBar cannot produce.
  it("offers Communities, Me and Settings on the mobile bar", () => {
    mockUsePermissions.mockReturnValue(permissionState(() => true));
    renderShell();
    const tabs = screen.getByTestId("global-tabs");
    const labels = [...tabs.querySelectorAll("a, button")].map(
      (el) => el.textContent,
    );
    expect(labels).toEqual(["Communities", "Me", "Settings"]);
  });

  it("shows Communities as a link and Me as a sheet-opening button on the mobile bar", () => {
    mockUsePermissions.mockReturnValue(permissionState(() => true));
    renderShell();
    const tabs = within(screen.getByTestId("global-tabs"));
    expect(tabs.getByRole("link", { name: "Communities" })).toHaveAttribute(
      "href",
      "/communities",
    );
    expect(tabs.getByRole("button", { name: "Me" })).toBeInTheDocument();
  });

  it("opens the Me sheet with the Activity destinations, ungated", async () => {
    const user = userEvent.setup({ delay: null });
    mockUsePermissions.mockReturnValue(permissionState(() => false));
    renderShell();
    const tabs = within(screen.getByTestId("global-tabs"));
    await user.click(tabs.getByRole("button", { name: "Me" }));

    const sheet = within(screen.getByRole("dialog"));
    expect(sheet.getByRole("link", { name: /my impact/i })).toHaveAttribute(
      "href",
      "/me/impact",
    );
    expect(sheet.getByRole("link", { name: /my expertise/i })).toHaveAttribute(
      "href",
      "/me/expertise",
    );
    expect(sheet.getByRole("link", { name: /saved/i })).toHaveAttribute(
      "href",
      "/me/saved",
    );
  });

  it("lists My mentoring in the Activity destinations only with mentoring of one's own", async () => {
    const user = userEvent.setup({ delay: null });
    mockUsePermissions.mockReturnValue(permissionState(() => false));
    mentoring.mine = true;
    renderShell();
    const tabs = within(screen.getByTestId("global-tabs"));
    await user.click(tabs.getByRole("button", { name: "Me" }));

    const sheet = within(screen.getByRole("dialog"));
    expect(sheet.getByRole("link", { name: /my mentoring/i })).toHaveAttribute(
      "href",
      "/me/mentoring",
    );
  });

  it("points the Settings tab at account settings", () => {
    mockUsePermissions.mockReturnValue(permissionState(() => true));
    renderShell();
    const tabs = within(screen.getByTestId("global-tabs"));
    expect(tabs.getByRole("link", { name: "Settings" })).toHaveAttribute(
      "href",
      "/settings/account",
    );
  });

  it("names each piece of its chrome once, for morphs to hold still", () => {
    // given
    mockUsePermissions.mockReturnValue(permissionState(() => true));

    // when
    const { container } = renderShell();

    // then
    for (const part of ["header", "tabs"]) {
      const named = container.querySelectorAll(`[data-shell-chrome="${part}"]`);
      expect(named).toHaveLength(1);
      expect(
        (named[0] as HTMLElement).style.getPropertyValue("--shell-chrome"),
      ).toBe(`shell-${part}-global`);
    }
  });
});

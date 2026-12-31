import { render, screen, within } from "@testing-library/react";
import { MemoryRouter, Routes } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { useDataRights } from "@/features/privacy/api/use-data-rights";
import type { DataRights } from "@/features/privacy/domain/data-rights";
import { openSlots } from "@/open-slots";
import { SettingsRoutes } from "@/routes/settings-routes";
import {
  signInOrgless,
  signInScopedTo,
  signOutOfTest,
} from "@/test/access-token";
import { forceMobileViewport, restoreViewport } from "@/test/viewport";
import { ThemeProvider } from "@/theme/ThemeProvider";

vi.mock("@/features/privacy/ui/PrivacySettingsPage", () => ({
  PrivacySettingsPage: ({ personal }: { personal?: boolean }) => (
    <p>{personal === true ? "Personal privacy page" : "Member privacy page"}</p>
  ),
}));
vi.mock("@/features/identity/ui/AccountProfilePage", () => ({
  AccountProfilePage: () => <p>Profile page</p>,
}));
vi.mock("@/features/communication/ui/NotificationPreferencesPage", () => ({
  NotificationPreferencesPage: () => <p>Notification preferences page</p>,
}));
const signinRedirect = vi.fn();
vi.mock("@/features/privacy/api/use-data-rights", () => ({
  useDataRights: vi.fn(),
}));
vi.mock("@/auth/session", () => ({
  useAuth: () => ({
    user: { profile: { preferred_username: "alice", sub: "sub-1" } },
    signinRedirect,
    signoutRedirect: vi.fn(),
  }),
}));
const mockUseMyOrganizations = vi.fn();
vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: () => mockUseMyOrganizations() as unknown,
}));
vi.mock("@/features/identity/api/use-me", () => ({
  useMe: () => ({
    data: { id: "sub-1", displayName: "Alice Anderson", email: null },
  }),
}));
vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: vi.fn(),
}));
vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: () => ({ can: () => true, isLoading: false }),
}));
vi.mock("@/features/communication/api/use-unread-count", () => ({
  useUnreadCount: () => ({ data: 0 }),
}));
vi.mock("@/features/onboarding/api/use-onboarding", () => ({
  useOnboarding: () => ({ data: undefined }),
  useRecordVisit: () => ({ mutate: vi.fn() }),
  useCloseOnboarding: () => ({ mutate: vi.fn() }),
}));
vi.mock("@/features/admin/ui/OrganizationSwitcher", () => ({
  OrganizationSwitcher: () => null,
}));
vi.mock("@/features/community/api/use-communities", () => ({
  useCommunities: () => ({ data: undefined }),
}));

const mockUseCurrentOrganization = vi.mocked(useCurrentOrganization);

const mockUseDataRights = vi.mocked(useDataRights);

const ORGLESS = { data: undefined, isError: false };

function enter(kind: "HUB" | "ENTERPRISE", rights: DataRights) {
  signInScopedTo("org-1");
  mockUseCurrentOrganization.mockReturnValue({
    data: { id: "org-1", name: "Acme", kind },
  } as never);
  mockUseDataRights.mockReturnValue({ data: rights } as never);
}

beforeEach(() => {
  forceMobileViewport();
  sessionStorage.clear();
  signinRedirect.mockClear();
  mockUseMyOrganizations.mockReturnValue({ data: [], isError: false });
  signInOrgless();
  mockUseCurrentOrganization.mockReturnValue(ORGLESS as never);
  mockUseDataRights.mockReturnValue(ORGLESS as never);
});

afterEach(() => {
  restoreViewport();
  signOutOfTest();
});

function renderAt(path: string) {
  return render(
    <ThemeProvider>
      <MemoryRouter initialEntries={[path]}>
        <Routes>{SettingsRoutes({ base: "", edition: openSlots })}</Routes>
      </MemoryRouter>
    </ThemeProvider>,
  );
}

function accountRows(): string[] {
  return within(screen.getByRole("main"))
    .getAllByRole("link")
    .map((link) => link.textContent);
}

describe("account settings for a person with no organization", () => {
  it("lists Privacy and nothing held per organization", () => {
    // when
    renderAt("/settings/account");

    // then
    expect(accountRows()).toEqual(["Privacy"]);
  });

  it("opens the privacy page in its personal form", () => {
    // when
    renderAt("/settings/account/privacy");

    // then
    expect(screen.getByText("Personal privacy page")).toBeInTheDocument();
  });

  it("sends the profile path back to the account overview", () => {
    // when
    renderAt("/settings/account/profile");

    // then
    expect(screen.queryByText("Profile page")).not.toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Account" }),
    ).toBeInTheDocument();
  });

  it("sends the notification preferences path back to the account overview", () => {
    // when
    renderAt("/settings/account/notifications");

    // then
    expect(
      screen.queryByText("Notification preferences page"),
    ).not.toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Account" }),
    ).toBeInTheDocument();
  });

  it("sends the organization surface to account settings", () => {
    // when
    renderAt("/settings/organization");

    // then
    expect(
      screen.getByRole("heading", { name: "Account" }),
    ).toBeInTheDocument();
  });

  it("leads back to the Discover lobby", () => {
    // when
    renderAt("/settings/account");

    // then
    expect(
      within(screen.getByTestId("settings-tabs")).getByRole("link", {
        name: "Discover",
      }),
    ).toHaveAttribute("href", "/discover");
  });

  it("shows no notification bell", () => {
    // when
    renderAt("/settings/account");

    // then
    expect(
      screen.queryByRole("button", { name: /Notifications/ }),
    ).not.toBeInTheDocument();
  });
});

describe("a settings deep link signed in with no organization yet", () => {
  it.each(["/settings/account/profile", "/settings/organization/general"])(
    "sends %s to the account overview without entering an organization",
    (path) => {
      // given
      mockUseMyOrganizations.mockReturnValue({
        data: [{ id: "acme", name: "Acme", kind: "ENTERPRISE" }],
        isError: false,
      });

      // when
      renderAt(path);

      // then
      expect(signinRedirect).not.toHaveBeenCalled();
      expect(
        screen.getByRole("heading", { name: "Account" }),
      ).toBeInTheDocument();
    },
  );
});

describe("account settings for a person in an organization", () => {
  it("lists Privacy for a hub member, beside what the hub holds", () => {
    // given
    enter("HUB", { ownsAccount: true, canExport: true });

    // when
    renderAt("/settings/account");

    // then
    expect(accountRows()).toEqual([
      "Profile",
      "API keys",
      "Notifications",
      "Privacy",
    ]);
  });

  it("opens the privacy page in its member form for a hub member", () => {
    // given
    enter("HUB", { ownsAccount: true, canExport: true });

    // when
    renderAt("/settings/account/privacy");

    // then
    expect(screen.getByText("Member privacy page")).toBeInTheDocument();
  });

  it("offers no Privacy row to an account that belongs to a company", () => {
    // given
    enter("ENTERPRISE", { ownsAccount: false, canExport: false });

    // when
    renderAt("/settings/account");

    // then
    expect(accountRows()).toEqual(["Profile", "API keys", "Notifications"]);
  });

  it("keeps Privacy listed when the read of those rights failed, so its retry stays reachable", () => {
    // given
    enter("ENTERPRISE", { ownsAccount: false, canExport: false });
    mockUseDataRights.mockReturnValue({
      data: undefined,
      errorUpdateCount: 1,
    } as never);

    // when
    renderAt("/settings/account");

    // then
    expect(accountRows()).toContain("Privacy");
  });

  it("lists no Privacy while those rights are still loading", () => {
    // given
    enter("ENTERPRISE", { ownsAccount: false, canExport: false });
    mockUseDataRights.mockReturnValue({
      data: undefined,
      errorUpdateCount: 0,
    } as never);

    // when
    renderAt("/settings/account");

    // then
    expect(accountRows()).toEqual(["Profile", "API keys", "Notifications"]);
  });

  it("lists Privacy inside a company for somebody who owns the account", () => {
    // given
    enter("ENTERPRISE", { ownsAccount: true, canExport: false });

    // when
    renderAt("/settings/account");

    // then
    expect(accountRows()).toContain("Privacy");
  });
});

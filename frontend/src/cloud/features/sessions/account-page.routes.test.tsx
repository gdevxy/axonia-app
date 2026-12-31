import { render, screen, within } from "@testing-library/react";
import { MemoryRouter, Routes } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import type { EditionSlots } from "@/edition";
import { EditionProvider } from "@/edition-context";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { openSlots } from "@/open-slots";
import { SettingsRoutes } from "@/routes/settings-routes";
import { signInOrgless, signInScopedToForEachTest } from "@/test/access-token";
import { permissionState } from "@/test/permissions";
import { forceMobileViewport, restoreViewport } from "@/test/viewport";
import { ThemeProvider } from "@/theme/ThemeProvider";

import { sessionsAccountPage } from "./account-page";

vi.mock("@/cloud/features/sessions/ui/SignedInSessionsPage", () => ({
  SignedInSessionsPage: () => <p>Sessions page</p>,
}));

vi.mock("@/features/privacy/api/use-data-rights", () => ({
  useDataRights: () => ({ data: { ownsAccount: false, canExport: false } }),
}));
// SettingsShell always renders AccountMenu (mobile top bar), which needs auth + /me.
vi.mock("@/auth/session", () => ({
  useAuth: () => ({
    user: { profile: { preferred_username: "alice", sub: "sub-1" } },
    signoutRedirect: vi.fn(),
  }),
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
  usePermissions: vi.fn(),
}));
// The notification bell in the shell top bars; no QueryClientProvider here, so its query is stubbed.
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
const mockUsePermissions = vi.mocked(usePermissions);

signInScopedToForEachTest("org-1");

beforeEach(() => {
  forceMobileViewport();
  mockUseCurrentOrganization.mockReturnValue({
    data: { id: "org-1", name: "Default Org", kind: "ENTERPRISE" },
  } as never);
  mockUsePermissions.mockReturnValue(permissionState(() => true));
});

afterEach(restoreViewport);

const EDITION: EditionSlots = {
  ...openSlots,
  accountPages: [sessionsAccountPage],
};

function renderRoutes(base: string, path: string) {
  return render(
    <EditionProvider edition={EDITION}>
      <ThemeProvider>
        <MemoryRouter initialEntries={[path]}>
          <Routes>{SettingsRoutes({ base, edition: EDITION })}</Routes>
        </MemoryRouter>
      </ThemeProvider>
    </EditionProvider>,
  );
}

describe("the account sessions destination", () => {
  it("routes to it for a member reading their own account", () => {
    renderRoutes("", "/settings/account/sessions");
    expect(screen.getByText("Sessions page")).toBeInTheDocument();
  });

  it("routes to it for a member nested under their community", () => {
    renderRoutes(
      "/communities/:slug",
      "/communities/acme-hub/settings/account/sessions",
    );
    expect(screen.getByText("Sessions page")).toBeInTheDocument();
  });
});

describe("the sessions row in the account rail", () => {
  it("is listed for a member reading their own account", () => {
    renderRoutes("", "/settings/account");
    const main = within(screen.getByRole("main"));
    expect(main.getByRole("link", { name: "Sessions" })).toHaveAttribute(
      "href",
      "/settings/account/sessions",
    );
  });
});

// The person who most needs the row, after losing a laptop, may have joined nothing yet: a social
// sign-in holds no organization, and the open rail keeps only Privacy for them.
describe("the sessions row for a person with no organization", () => {
  beforeEach(() => {
    signInOrgless();
    mockUseCurrentOrganization.mockReturnValue({
      data: undefined,
      isError: false,
    } as never);
  });

  it("stands in the Account group ahead of Privacy", () => {
    renderRoutes("", "/settings/account");

    const rows = within(screen.getByRole("main"))
      .getAllByRole("link")
      .map((link) => link.textContent);
    expect(rows).toEqual(["Sessions", "Privacy"]);
  });

  it("opens the page rather than sending the person back", () => {
    renderRoutes("", "/settings/account/sessions");

    expect(screen.getByText("Sessions page")).toBeInTheDocument();
  });
});

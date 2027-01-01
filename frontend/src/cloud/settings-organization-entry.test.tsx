import { MemoryRouter, Routes } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { cloudEdition } from "@/cloud/edition";
import { renderInEdition } from "@/cloud/edition.test-helpers";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { SettingsRoutes } from "@/routes/settings-routes";
import { signInOrgless, signOutOfTest } from "@/test/access-token";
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
  useDataRights: () => ({ data: { ownsAccount: false, canExport: false } }),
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
// The account menu avatar's ring, which the Cloud decorates it with; no QueryClientProvider here,
// so its lookup is stubbed.
vi.mock("@/cloud/features/ring/api/use-worn-ring", () => ({
  useWornRing: () => undefined,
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

vi.mock("@/cloud/features/companies/api/use-company", () => ({
  useCompany: () => ({ data: undefined }),
  useIsOwner: () => false,
  useMayInviteColleagues: () => false,
}));

const mockUseCurrentOrganization = vi.mocked(useCurrentOrganization);

const ORGLESS = { data: undefined, isError: false };

beforeEach(() => {
  forceMobileViewport();
  sessionStorage.clear();
  signinRedirect.mockClear();
  mockUseMyOrganizations.mockReturnValue({ data: [], isError: false });
  signInOrgless();
  mockUseCurrentOrganization.mockReturnValue(ORGLESS as never);
});

afterEach(() => {
  restoreViewport();
  signOutOfTest();
});

function renderAt(path: string) {
  return renderInEdition(
    <ThemeProvider>
      <MemoryRouter initialEntries={[path]}>
        <Routes>{SettingsRoutes({ base: "", edition: cloudEdition })}</Routes>
      </MemoryRouter>
    </ThemeProvider>,
  );
}

describe("a settings deep link signed in with no organization yet", () => {
  it.each(["/settings/account/profile", "/settings/organization/general"])(
    "enters the sole organization and comes back to %s",
    (path) => {
      // given
      mockUseMyOrganizations.mockReturnValue({
        data: [{ id: "acme", name: "Acme", kind: "ENTERPRISE" }],
        isError: false,
      });

      // when
      renderAt(path);

      // then
      expect(signinRedirect).toHaveBeenCalledWith({
        scope: "openid profile email organization:acme",
        state: { returnTo: path },
      });
    },
  );
});

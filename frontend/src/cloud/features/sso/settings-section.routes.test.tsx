import { render, screen, within } from "@testing-library/react";
import { MemoryRouter, Routes } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import {
  useSpMetadata,
  useSsoConnections,
} from "@/cloud/features/sso/api/use-sso-connections";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import type { EditionSlots } from "@/edition";
import { EditionProvider } from "@/edition-context";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { openSlots } from "@/open-slots";
import { SettingsRoutes } from "@/routes/settings-routes";
import { signInScopedToForEachTest } from "@/test/access-token";
import { permissionState } from "@/test/permissions";
import { forceMobileViewport, restoreViewport } from "@/test/viewport";
import { ThemeProvider } from "@/theme/ThemeProvider";

import { ssoSettingsSection } from "./settings-section";

// LoginMethodsPage is rendered for real here (unlike app-routes.settings.test.tsx, which
// mocks it out): the point of this file is that the login-methods leaf and its own
// `:connectionId` child both resolve through the real catalogue and route registration.

vi.mock("@/cloud/features/sso/api/use-sso-connections", () => ({
  useSsoConnections: vi.fn(),
  useSpMetadata: vi.fn(),
}));
vi.mock("@/cloud/features/companies/ui/InviteLinksSwitch", () => ({
  InviteLinksSwitch: () => <p>invite links switch</p>,
}));
// SettingsShell mounts the onboarding chip, and there is no QueryClientProvider here.
vi.mock("@/features/onboarding/api/use-onboarding", () => ({
  useOnboarding: () => ({ data: undefined }),
  useRecordVisit: () => ({ mutate: vi.fn() }),
  useCloseOnboarding: () => ({ mutate: vi.fn() }),
}));
vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useCreateSsoConnection: () => ({ mutate: vi.fn(), isPending: false }),
  useUpdateSsoConnection: () => ({ mutate: vi.fn(), isPending: false }),
  useDeleteSsoConnection: () => ({ mutate: vi.fn(), isPending: false }),
  useVerifySsoConnection: () => ({ mutate: vi.fn(), isPending: false }),
  useCheckGraphConsent: () => ({ mutate: vi.fn(), isPending: false }),
  useCheckIssuer: () => ({ mutate: vi.fn(), isPending: false }),
  useUpdateConnectionDetails: () => ({ mutate: vi.fn(), isPending: false }),
}));
// The detail route mounts the connection page for real, and its sections read the Organization's
// domain claims. Those have their own tests; here they only have to answer.
vi.mock("@/cloud/features/sso/api/use-sso-connection", () => ({
  useSsoConnection: () => ({
    data: ssoConnection({ displayName: "Acme Okta" }),
    isPending: false,
    isError: false,
  }),
}));
vi.mock("@/cloud/features/sso/api/use-email-domain-claims", () => ({
  useEmailDomainClaims: () => ({ data: [], isPending: false }),
  useClaimEmailDomain: () => ({ mutate: vi.fn(), isPending: false }),
  useVerifyEmailDomain: () => ({ mutate: vi.fn(), isPending: false }),
  useRevokeEmailDomainClaim: () => ({ mutate: vi.fn(), isPending: false }),
}));
vi.mock("@/cloud/features/sso/api/use-verify-domain-via-directory", () => ({
  useVerifyDomainViaDirectory: () => ({ mutate: vi.fn(), isPending: false }),
}));
vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));
vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: vi.fn(),
}));
vi.mock("@/features/admin/ui/OrganizationSwitcher", () => ({
  OrganizationSwitcher: () => null,
}));
vi.mock("@/features/privacy/api/use-data-rights", () => ({
  useDataRights: () => ({ data: { ownsAccount: false, canExport: false } }),
}));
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
vi.mock("@/features/communication/api/use-unread-count", () => ({
  useUnreadCount: () => ({ data: 0 }),
}));

const mockUseSsoConnections = vi.mocked(useSsoConnections);
const mockUseSpMetadata = vi.mocked(useSpMetadata);
const mockUsePermissions = vi.mocked(usePermissions);
const mockUseCurrentOrganization = vi.mocked(useCurrentOrganization);

signInScopedToForEachTest("org-1");

beforeEach(() => {
  mockUseSsoConnections.mockReturnValue({
    data: [],
    isPending: false,
    isError: false,
  } as never);
  mockUseSpMetadata.mockReturnValue({
    data: undefined,
    isPending: false,
  } as never);
  mockUsePermissions.mockReturnValue(permissionState(() => true));
  mockUseCurrentOrganization.mockReturnValue({
    data: { id: "org-1", name: "Default Org", kind: "ENTERPRISE" },
  } as never);
});

const EDITION: EditionSlots = {
  ...openSlots,
  settingsSections: [ssoSettingsSection],
};

afterEach(restoreViewport);

function renderSettingsAt(path: string) {
  return render(
    <EditionProvider edition={EDITION}>
      <ThemeProvider>
        <MemoryRouter initialEntries={[path]}>
          <Routes>{SettingsRoutes({ base: "", edition: EDITION })}</Routes>
        </MemoryRouter>
      </ThemeProvider>
    </EditionProvider>,
  );
}

describe("the login-methods detail route", () => {
  it("serves a connection's own route", () => {
    renderSettingsAt("/settings/organization/login-methods/7");

    expect(screen.getByRole("heading", { name: "Acme Okta" })).toBeVisible();
  });

  it("still serves the index", () => {
    renderSettingsAt("/settings/organization/login-methods");

    expect(
      screen.getByRole("heading", { name: "Company login" }),
    ).toBeVisible();
  });

  it("takes the address login methods had under admin to the same page", () => {
    renderSettingsAt("/admin/login-methods");

    expect(
      screen.getByRole("heading", { name: "Company login" }),
    ).toBeVisible();
  });

  it("lists the page on the organization overview the edition's catalogue builds", () => {
    // The phone lands on the overview; the desktop shell goes on to the first section.
    forceMobileViewport();
    renderSettingsAt("/settings/organization");

    expect(
      within(screen.getByRole("main")).getByRole("link", {
        name: "Company login",
      }),
    ).toHaveAttribute("href", "/settings/organization/login-methods");
  });
});

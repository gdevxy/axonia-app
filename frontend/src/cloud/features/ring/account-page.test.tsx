import { screen, within } from "@testing-library/react";
import { MemoryRouter, Routes } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { cloudEdition } from "@/cloud/edition";
import { renderInEdition } from "@/cloud/edition.test-helpers";
import { useCurrentOrganization } from "@/features/admin/api/use-current-organization";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { SettingsRoutes } from "@/routes/settings-routes";
import { signInOrgless, signInScopedToForEachTest } from "@/test/access-token";
import { permissionState } from "@/test/permissions";
import { forceMobileViewport, restoreViewport } from "@/test/viewport";
import { ThemeProvider } from "@/theme/ThemeProvider";

vi.mock("./ui/RingPage", () => ({ RingPage: () => <p>Ring page</p> }));

vi.mock("@/features/privacy/api/use-data-rights", () => ({
  useDataRights: () => ({ data: { ownsAccount: true, canExport: true } }),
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
// No QueryClientProvider here, so every query of the shell's top bar is stubbed.
vi.mock("@/features/communication/api/use-unread-count", () => ({
  useUnreadCount: () => ({ data: 0 }),
}));
vi.mock("./api/use-worn-ring", () => ({ useWornRing: () => undefined }));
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

function renderAt(path: string, base = "") {
  renderInEdition(
    <ThemeProvider>
      <MemoryRouter initialEntries={[path]}>
        <Routes>{SettingsRoutes({ base, edition: cloudEdition })}</Routes>
      </MemoryRouter>
    </ThemeProvider>,
  );
}

function rows(): Array<string | null> {
  return within(screen.getByRole("main"))
    .getAllByRole("link")
    .map((link) => link.textContent);
}

signInScopedToForEachTest("rust-hub");

beforeEach(() => {
  forceMobileViewport();
  vi.mocked(useCurrentOrganization).mockReturnValue({
    data: { id: "rust-hub", name: "Rust", kind: "HUB" },
  } as never);
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
});

afterEach(restoreViewport);

describe("the avatar ring in account settings", () => {
  it("is listed among the account's own pages", () => {
    renderAt("/settings/account");

    expect(rows()).toEqual([
      "Profile",
      "API keys",
      "Notifications",
      "Avatar ring",
      "Sessions",
      "Privacy",
    ]);
  });

  it.each(["ring", "axonian", "standing"])(
    "opens at settings/account/%s, where a former address still leads",
    (path) => {
      renderAt(`/settings/account/${path}`);

      expect(screen.getByText("Ring page")).toBeInTheDocument();
    },
  );

  it("opens nested under a community", () => {
    renderAt(
      "/communities/rust/settings/account/axonian",
      "/communities/:slug",
    );

    expect(screen.getByText("Ring page")).toBeInTheDocument();
  });
});

describe("the avatar ring of a person with no organization", () => {
  beforeEach(() => {
    signInOrgless();
    vi.mocked(useCurrentOrganization).mockReturnValue({
      data: undefined,
      isError: false,
    } as never);
  });

  it("is listed", () => {
    renderAt("/settings/account");

    expect(rows()).toEqual(["Avatar ring", "Sessions", "Privacy"]);
  });

  it("opens", () => {
    renderAt("/settings/account/ring");

    expect(screen.getByText("Ring page")).toBeInTheDocument();
  });
});

import { act } from "@testing-library/react";
import type { ReactNode } from "react";
import {
  afterEach,
  beforeEach,
  describe,
  expect,
  it,
  type MockInstance,
  vi,
} from "vitest";

import { renderApp } from "@/cloud/edition.test-helpers";
import type { CurrentOrganization } from "@/features/admin/domain/current-organization";
import { curated } from "@/features/community/domain/management-policy";
import { urlOf } from "@/test/fetch";

// This file exists to answer one carried-forward question from the settings routing task:
// AccountMenu always links to the bare, unprefixed /settings/account and /settings/organization
// - never a hub-prefixed path - because it is rendered from both the enterprise shell and a
// hub's CommunityShell alike. EnterpriseShellGate's hub-nesting rule was provisionally
// extended from /me/ to also cover /admin/ and /settings/, on the assumption that this would
// fold a HUB session's click into its community's URL. The test below disproved that for
// /settings/ (the settings subtree sits outside the gate entirely, by the structural rule
// that keeps it out of GlobalShell's rail), and code review found /admin/ equally dead
// (no /admin/* route remains inside the gate's own children either - movedRoutes redirects
// it from outside, same as /settings/). The gate's condition was reduced back to /me/ only;
// this suite is what proves both the removal is safe and the one remaining branch is real.
//
// The second describe block below is unrelated: it covers the real first hop of the
// /communities/kinds legacy redirect through the actual EnterpriseShellGate-wrapped route
// (app-routes.tsx), which the settings-routes unit tests cannot reach since they mount
// SettingsRoutes in isolation without the gate.

vi.mock("@/features/mentoring/api/use-mentoring", () => ({
  useHasMentoring: () => false,
}));

vi.mock("@/features/strands/ui/OrganizationPlace", async () => {
  const { Outlet } = await import("react-router-dom");
  return { OrganizationPlace: Outlet };
});

vi.mock("@/features/community/ui/lobby/CommunityLobby", () => ({
  CommunityLobby: () => <div>community-lobby</div>,
}));

function fakeJwt(claims: Record<string, unknown>): string {
  return `h.${btoa(JSON.stringify(claims))}.s`;
}

function authState(overrides: Record<string, unknown> = {}) {
  return {
    isLoading: false,
    isAuthenticated: true,
    activeNavigator: undefined,
    user: {
      access_token: fakeJwt({ sub: "dev-user", org: "default" }),
      profile: { sub: "dev-user", preferred_username: "dev" },
    },
    signinRedirect: vi.fn(),
    signoutRedirect: vi.fn(),
    removeUser: vi.fn(),
    ...overrides,
  };
}

const mockUseAuth = vi.fn();

vi.mock("@/auth/session", () => ({
  AuthProvider: ({ children }: { children?: ReactNode }) => children,
  useAuth: () => mockUseAuth() as unknown,
}));

vi.mock("@/features/identity/api/use-me", () => ({
  useMe: () => ({
    data: { id: "dev-user", displayName: "Dev User", email: null },
  }),
}));

const mockUseCurrentOrganization = vi.fn<
  () => { data: CurrentOrganization | undefined; isError: boolean }
>(() => ({
  data: { id: "rust-practitioners", name: "Rust", kind: "HUB" },
  isError: false,
}));

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: () => mockUseCurrentOrganization() as unknown,
}));

vi.mock("@/features/admin/api/use-access-me", () => ({
  useAccessMe: () => ({
    data: { permissions: ["community_kind:read"], roles: [] },
  }),
}));

vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: () => ({ data: [] }),
}));

vi.mock("@/cloud/features/companies/api/use-company", () => ({
  useCompany: () => ({ data: { companyLogin: true }, errorUpdateCount: 0 }),
  useIsOwner: () => false,
  useMayInviteColleagues: () => false,
}));
vi.mock("@/cloud/features/companies/api/use-company-notice", () => ({
  useCompanyNotice: () => ({ data: null }),
  useCloseCompanyNotice: () => ({ mutate: vi.fn() }),
}));

// Everything the two trees below reach that is not already stubbed above. A real App render
// pulls the whole shell in with the page, and every unstubbed query in it goes to the
// deployed API on every gate run. Each override names one hook and leaves the rest of its
// module real, so a module gaining an export does not silently become undefined here.
vi.mock("@/features/communication/api/use-unread-count", () => ({
  useUnreadCount: () => ({ data: 0 }),
}));
// The account menu avatar's ring, which the Cloud decorates it with.
vi.mock("@/cloud/features/ring/api/use-worn-ring", async (importActual) => ({
  ...(await importActual<
    typeof import("@/cloud/features/ring/api/use-worn-ring")
  >()),
  useWornRing: () => undefined,
}));
vi.mock("@/features/privacy/api/use-data-rights", () => ({
  useDataRights: () => ({ data: { ownsAccount: true, canExport: true } }),
}));
vi.mock("@/features/expertise/api/use-self-view", () => ({
  useSelfView: () => ({ data: undefined, isLoading: false }),
}));
vi.mock("@/features/community/api/use-communities", async (importActual) => ({
  ...(await importActual<
    typeof import("@/features/community/api/use-communities")
  >()),
  useCommunities: () => ({ data: undefined, isLoading: false, isError: false }),
  useCommunity: () => ({ data: undefined, isPending: false, isError: false }),
}));
vi.mock("@/features/community/api/use-membership", async (importActual) => ({
  ...(await importActual<
    typeof import("@/features/community/api/use-membership")
  >()),
  useMyMembership: () => ({ data: undefined, isError: false }),
}));
vi.mock(
  "@/features/community/api/use-management-policy",
  async (importActual) => ({
    ...(await importActual<
      typeof import("@/features/community/api/use-management-policy")
    >()),
    useManagementPolicyQuery: () => ({ data: curated(), isLoading: false }),
  }),
);
vi.mock("@/features/identity/api/use-time-zone", async (importActual) => ({
  ...(await importActual<
    typeof import("@/features/identity/api/use-time-zone")
  >()),
  useReportObservedZone: () => undefined,
}));
vi.mock("@/features/onboarding/api/use-onboarding", () => ({
  useOnboarding: () => ({ data: undefined }),
  useRecordVisit: () => ({ mutate: vi.fn() }),
  useAssignOnboarding: () => ({ mutate: vi.fn() }),
  useCloseOnboarding: () => ({ mutate: vi.fn() }),
}));

// The kinds redirect test below lands on VocabularyPage, which renders CommunityKindManager
// for the caller's one permitted tab - stubbed so the suite makes no network call of its own.
vi.mock("@/features/community/api/use-community-kinds", () => ({
  useCommunityKinds: () => ({ data: [] }),
  useCreateKind: () => ({ mutate: vi.fn(), isPending: false }),
  useUpdateKind: () => ({ mutate: vi.fn(), isPending: false }),
  useDeleteKind: () => ({ mutateAsync: vi.fn(), isPending: false }),
}));

let fetchSpy: MockInstance<typeof fetch>;

beforeEach(() => {
  fetchSpy = vi
    .spyOn(globalThis, "fetch")
    .mockImplementation(() => new Promise(() => {}));
  localStorage.clear();
  window.history.pushState({}, "", "/");
  mockUseAuth.mockReturnValue(authState());
  mockUseCurrentOrganization.mockReturnValue({
    data: { id: "rust-practitioners", name: "Rust", kind: "HUB" },
    isError: false,
  });
});
afterEach(async () => {
  // Queries start in effects after the render settles, so the check waits one macrotask.
  await act(() => new Promise((resolve) => setTimeout(resolve, 0)));
  const requested = fetchSpy.mock.calls.map(([input]) => urlOf(input));
  fetchSpy.mockRestore();
  localStorage.clear();
  expect(requested).toEqual([]);
});

describe("a HUB session following AccountMenu's absolute settings link", () => {
  it("does NOT fold /settings/account into its community's URL - the settings subtree sits outside EnterpriseShellGate, so the hub-nesting rule never runs for it", () => {
    // given - AccountMenu's own link is unprefixed, exactly as a HUB member would use it
    window.history.pushState({}, "", "/settings/account");
    // when
    renderApp();
    // then - EnterpriseShellGate is never mounted for this route (it is a sibling of the
    // gate, not a child), so no redirect fires. The bare URL stays unprefixed rather than
    // folding into "/communities/rust-practitioners/settings/account"; it goes one hop
    // further than that, to "/settings/account/profile" - jsdom's default test viewport
    // is desktop width, and F3's landing behaviour opens the first real section directly
    // rather than the overview list there.
    expect(window.location.pathname).toBe("/settings/account/profile");
  });

  it("still preserves a /me/* deep link under the community, unaffected by the above", () => {
    // given - the pre-existing rule this task was told not to break
    window.history.pushState({}, "", "/me/impact");
    // when
    renderApp();
    // then
    expect(window.location.pathname).toBe(
      "/communities/rust-practitioners/me/impact",
    );
  });
});

describe("the /communities/kinds legacy redirect", () => {
  it("chains through the moved /admin/kinds path to the new organization settings section", () => {
    // given - an ENTERPRISE session, so EnterpriseShellGate renders GlobalShell rather
    // than bouncing away, and the first hop (app-routes.tsx's own /communities/kinds ->
    // /admin/kinds redirect) is exercised for real rather than re-declared inline.
    mockUseCurrentOrganization.mockReturnValue({
      data: { id: "default", name: "Default Org", kind: "ENTERPRISE" },
      isError: false,
    });
    window.history.pushState({}, "", "/communities/kinds");
    // when
    renderApp();
    // then - both hops land on the settings destination the redirect table names.
    expect(window.location.pathname).toBe(
      "/settings/organization/vocabulary/community-types",
    );
  });
});

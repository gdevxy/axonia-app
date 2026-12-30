import { renderHook } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import type { MyOrganization } from "@/features/admin/domain/my-organization";

import { useAutoEnterOrganization } from "./auto-enter-organization";

const signinRedirect = vi.fn();

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ signinRedirect }) as unknown,
}));

const mockUseMyOrganizations = vi.fn<
  () => {
    data: readonly MyOrganization[] | undefined;
    isError: boolean;
    errorUpdateCount?: number;
  }
>();

vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: () => mockUseMyOrganizations() as unknown,
}));

function org(id: string): MyOrganization {
  return { id, name: id };
}

function enterprise(id: string): MyOrganization {
  return { id, name: id, kind: "ENTERPRISE" };
}

function hub(id: string): MyOrganization {
  return { id, name: id, kind: "HUB" };
}

beforeEach(() => {
  vi.clearAllMocks();
  localStorage.clear();
  sessionStorage.clear();
  mockUseMyOrganizations.mockReturnValue({ data: [], isError: false });
});

describe("useAutoEnterOrganization", () => {
  it("re-authorizes into the caller's only organization", () => {
    // given
    mockUseMyOrganizations.mockReturnValue({
      data: [org("acme")],
      isError: false,
    });

    // when
    const { result } = renderHook(() => useAutoEnterOrganization(true));

    // then - entering, so the caller never sees the lobby flash past
    expect(result.current.entering).toBe(true);
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email organization:acme",
      state: { returnTo: "/" },
    });
  });

  it("persists the organization so the post-redirect bootstrap stays scoped to it", () => {
    // given
    mockUseMyOrganizations.mockReturnValue({
      data: [org("acme")],
      isError: false,
    });

    // when
    renderHook(() => useAutoEnterOrganization(true));

    // then
    expect(localStorage.getItem("axonia.active-organization")).toBe("acme");
  });

  it("holds render while the membership lookup is still pending", () => {
    // given
    mockUseMyOrganizations.mockReturnValue({ data: undefined, isError: false });

    // when
    const { result } = renderHook(() => useAutoEnterOrganization(true));

    // then
    expect(result.current.entering).toBe(true);
    expect(signinRedirect).not.toHaveBeenCalled();
  });

  it("leaves the choice to the caller when they belong to several hubs", () => {
    // given
    mockUseMyOrganizations.mockReturnValue({
      data: [hub("acme"), hub("globex")],
      isError: false,
    });

    // when
    const { result } = renderHook(() => useAutoEnterOrganization(true));

    // then - a real choice between hubs exists, so the lobby is the right screen
    expect(result.current.entering).toBe(false);
    expect(signinRedirect).not.toHaveBeenCalled();
  });

  it("enters the first enterprise organization rather than showing an employee the lobby", () => {
    // given - the membership list arrives sorted by name, so the first is the first
    mockUseMyOrganizations.mockReturnValue({
      data: [enterprise("acme"), enterprise("globex")],
      isError: false,
    });

    // when
    const { result } = renderHook(() => useAutoEnterOrganization(true));

    // then - the lobby is a place to discover and create hubs, which is not what an
    // enterprise member signs in to do; DiscoverGate already refuses it to the same
    // member one moment later, once their token names an organization
    expect(result.current.entering).toBe(true);
    expect(signinRedirect).toHaveBeenCalledWith(
      expect.objectContaining({
        scope: "openid profile email organization:acme",
      }),
    );
  });

  it("enters the organization the link names ahead of the enterprise", () => {
    // given
    mockUseMyOrganizations.mockReturnValue({
      data: [enterprise("globex"), hub("rustaceans")],
      isError: false,
    });

    // when
    renderHook(() =>
      useAutoEnterOrganization(true, "/communities/rustaceans", "rustaceans"),
    );

    // then
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email organization:rustaceans",
      state: { returnTo: "/communities/rustaceans" },
    });
  });

  it("keeps the usual pick when the named organization is not a membership", () => {
    // given
    mockUseMyOrganizations.mockReturnValue({
      data: [enterprise("globex"), hub("rustaceans")],
      isError: false,
    });

    // when
    renderHook(() =>
      useAutoEnterOrganization(true, "/communities/platform", "platform"),
    );

    // then
    expect(signinRedirect).toHaveBeenCalledWith(
      expect.objectContaining({
        scope: "openid profile email organization:globex",
      }),
    );
  });

  it("prefers the enterprise organization over the hubs the same member belongs to", () => {
    // given - a member of both their employer and two communities of their own
    mockUseMyOrganizations.mockReturnValue({
      data: [hub("brewers"), enterprise("globex"), hub("rustaceans")],
      isError: false,
    });

    // when
    const { result } = renderHook(() => useAutoEnterOrganization(true));

    // then
    expect(result.current.entering).toBe(true);
    expect(signinRedirect).toHaveBeenCalledWith(
      expect.objectContaining({
        scope: "openid profile email organization:globex",
      }),
    );
  });

  it("keeps a member out of an organization whose kind it cannot read", () => {
    // given - kind is null when the RLS-scoped decoration read cannot see the registry row
    mockUseMyOrganizations.mockReturnValue({
      data: [org("acme"), org("globex")],
      isError: false,
    });

    // when
    const { result } = renderHook(() => useAutoEnterOrganization(true));

    // then - fails closed to the lobby rather than guessing which one is a workplace
    expect(result.current.entering).toBe(false);
    expect(signinRedirect).not.toHaveBeenCalled();
  });

  it("shows the lobby when the caller belongs to no organization at all", () => {
    // given - beforeEach: an empty membership list

    // when
    const { result } = renderHook(() => useAutoEnterOrganization(true));

    // then - discovering or creating a hub is the only sensible next move
    expect(result.current.entering).toBe(false);
    expect(signinRedirect).not.toHaveBeenCalled();
  });

  it("says the membership lookup failed, rather than holding a blank screen", () => {
    // given
    mockUseMyOrganizations.mockReturnValue({
      data: undefined,
      isError: true,
      errorUpdateCount: 1,
    });

    // when
    const { result } = renderHook(() => useAutoEnterOrganization(true));

    // then
    expect(result.current.entering).toBe(false);
    expect(result.current.failure).toBeDefined();
    expect(signinRedirect).not.toHaveBeenCalled();
  });

  it("stays failed while the memberships are asked for again, never holding", () => {
    // given - TanStack puts a query with no data back to pending for the retry
    mockUseMyOrganizations.mockReturnValue({
      data: undefined,
      isError: false,
      errorUpdateCount: 1,
    });

    // when
    const { result } = renderHook(() => useAutoEnterOrganization(true));

    // then
    expect(result.current.entering).toBe(false);
    expect(result.current.failure).toBeDefined();
  });

  it("stays out of the way of an already org-scoped session", () => {
    // given - a HUB-scoped session reaching the lobby through the switcher
    mockUseMyOrganizations.mockReturnValue({
      data: [org("acme")],
      isError: false,
    });

    // when
    const { result } = renderHook(() => useAutoEnterOrganization(false));

    // then
    expect(result.current.entering).toBe(false);
    expect(signinRedirect).not.toHaveBeenCalled();
  });

  it("keeps holding the render after the redirect fires, so the lobby never flashes", () => {
    // given - the sole org has been entered; the browser has not left the page yet
    mockUseMyOrganizations.mockReturnValue({
      data: [org("acme")],
      isError: false,
    });
    const { result, rerender } = renderHook(() =>
      useAutoEnterOrganization(true),
    );

    // when - anything re-renders the gate while the redirect is still in flight
    rerender();

    // then - still entering; the one-shot flag must not read as "someone else's attempt"
    expect(result.current.entering).toBe(true);
    expect(signinRedirect).toHaveBeenCalledTimes(1);
  });

  it("fires at most once per session, so a token that comes back org-less cannot loop", () => {
    // given - Keycloak grants the scope but issues no org claim (membership it does not
    // agree with), landing the caller right back here org-less
    mockUseMyOrganizations.mockReturnValue({
      data: [org("acme")],
      isError: false,
    });
    renderHook(() => useAutoEnterOrganization(true));
    expect(signinRedirect).toHaveBeenCalledTimes(1);

    // when - the app re-mounts after the round-trip
    const { result } = renderHook(() => useAutoEnterOrganization(true));

    // then - no second redirect; the caller lands in the lobby and picks manually
    expect(signinRedirect).toHaveBeenCalledTimes(1);
    expect(result.current.entering).toBe(false);
  });
});

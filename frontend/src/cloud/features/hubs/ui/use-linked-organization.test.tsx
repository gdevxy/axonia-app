import { renderHook } from "@testing-library/react";
import type { PropsWithChildren } from "react";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import type { MyOrganization } from "@/features/admin/domain/my-organization";
import {
  signInOrgless,
  signInScopedTo,
  signOutOfTest,
} from "@/test/access-token";

import { useLinkedOrganization } from "./use-linked-organization";

const signinRedirect = vi.fn();
vi.mock("@/auth/session", () => ({
  useAuth: () => ({ signinRedirect }) as unknown,
}));

const mockUseMyOrganizations = vi.fn<
  (options: { enabled: boolean }) => {
    data: readonly MyOrganization[] | undefined;
    errorUpdateCount: number;
  }
>();
vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: (options: { enabled: boolean }) =>
    mockUseMyOrganizations(options) as unknown,
}));

function memberOf(...ids: string[]) {
  mockUseMyOrganizations.mockReturnValue({
    data: ids.map((id) => ({ id, name: id, kind: "ENTERPRISE" as const })),
    errorUpdateCount: 0,
  });
}

const LINK = "/communities/guild/sessions/7?org=globex#notes";

function renderAt(linkedId: string | undefined, path = LINK) {
  return renderHook(
    () => ({
      entry: useLinkedOrganization(linkedId, path),
      location: useLocation(),
    }),
    {
      wrapper: ({ children }: PropsWithChildren) => (
        <MemoryRouter initialEntries={[path]}>{children}</MemoryRouter>
      ),
    },
  );
}

function renderFollowingLinks(firstLinkedId: string | undefined) {
  return renderHook(
    ({ linkedId }: { linkedId: string | undefined }) =>
      useLinkedOrganization(linkedId, LINK),
    {
      initialProps: { linkedId: firstLinkedId },
      wrapper: ({ children }: PropsWithChildren) => (
        <MemoryRouter initialEntries={[LINK]}>{children}</MemoryRouter>
      ),
    },
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  sessionStorage.clear();
  localStorage.clear();
  memberOf();
});

afterEach(signOutOfTest);

describe("useLinkedOrganization", () => {
  it("enters the organization the link names when the session is in another one", () => {
    // given
    signInScopedTo("acme");
    memberOf("acme", "globex");

    // when
    const { result } = renderAt("globex");

    // then
    expect(result.current.entry.switching).toBe(true);
    expect(signinRedirect).toHaveBeenCalledOnce();
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: "openid profile email organization:globex",
      state: { returnTo: LINK },
    });
    expect(localStorage.getItem("axonia.active-organization")).toBe("globex");
  });

  it("tries each linked organization once per tab, so a failed entry never loops", () => {
    // given - an entry that came back still in the old organization
    signInScopedTo("acme");
    memberOf("acme", "globex");
    renderAt("globex").unmount();
    signinRedirect.mockClear();

    // when
    const { result } = renderAt("globex");

    // then
    expect(result.current.entry.switching).toBe(false);
    expect(signinRedirect).not.toHaveBeenCalled();
  });

  it("holds the page while the memberships load", () => {
    // given
    signInScopedTo("acme");
    mockUseMyOrganizations.mockReturnValue({
      data: undefined,
      errorUpdateCount: 0,
    });

    // when
    const { result } = renderAt("globex");

    // then
    expect(result.current.entry.switching).toBe(true);
    expect(signinRedirect).not.toHaveBeenCalled();
  });

  it("renders the page when the memberships cannot be read", () => {
    // given
    signInScopedTo("acme");
    mockUseMyOrganizations.mockReturnValue({
      data: undefined,
      errorUpdateCount: 1,
    });

    // when
    const { result } = renderAt("globex");

    // then
    expect(result.current.entry.switching).toBe(false);
  });

  it("leaves the session alone when the caller is not a member of the linked organization", () => {
    // given
    signInScopedTo("acme");
    memberOf("acme");

    // when
    const { result } = renderAt("globex");

    // then
    expect(result.current.entry.switching).toBe(false);
    expect(signinRedirect).not.toHaveBeenCalled();
    expect(result.current.location.search).toBe("?org=globex");
  });

  it("drops the parameter once the session is in the linked organization", () => {
    // given
    signInScopedTo("globex");

    // when
    const { result } = renderAt(
      "globex",
      "/communities/guild?week=2&org=globex#notes",
    );

    // then
    expect(result.current.entry.switching).toBe(false);
    expect(signinRedirect).not.toHaveBeenCalled();
    expect(mockUseMyOrganizations).toHaveBeenCalledWith({ enabled: false });
    expect(result.current.location.pathname).toBe("/communities/guild");
    expect(result.current.location.search).toBe("?week=2");
    expect(result.current.location.hash).toBe("#notes");
  });

  it("re-arms the entry once the tab has arrived, so a later link may enter again", () => {
    // given
    signInScopedTo("acme");
    memberOf("acme", "globex");
    renderAt("globex").unmount();
    signInScopedTo("globex");
    renderAt("globex").unmount();
    signInScopedTo("acme");
    signinRedirect.mockClear();

    // when
    renderAt("globex");

    // then
    expect(signinRedirect).toHaveBeenCalledOnce();
  });

  it("does nothing when the link names no organization", () => {
    // given
    signInScopedTo("acme");

    // when
    const { result } = renderAt(undefined, "/communities/guild");

    // then
    expect(result.current.entry.switching).toBe(false);
    expect(mockUseMyOrganizations).toHaveBeenCalledWith({ enabled: false });
    expect(result.current.location.search).toBe("");
  });

  it("leaves an org-less session to the auto-enter", () => {
    // given
    signInOrgless();
    memberOf("globex");

    // when
    const { result } = renderAt("globex");

    // then
    expect(result.current.entry.switching).toBe(false);
    expect(signinRedirect).not.toHaveBeenCalled();
    expect(mockUseMyOrganizations).toHaveBeenCalledWith({ enabled: false });
  });

  it("keeps a failed entry spent when an in-app link names that organization later", () => {
    // given - an entry into globex that came back in acme, then a page with no link
    signInScopedTo("acme");
    memberOf("acme", "globex");
    renderAt("globex").unmount();
    signinRedirect.mockClear();
    const { result, rerender } = renderFollowingLinks(undefined);

    // when
    rerender({ linkedId: "globex" });

    // then - the page renders rather than holding a sign-in that never leaves
    expect(result.current.switching).toBe(false);
    expect(signinRedirect).not.toHaveBeenCalled();
  });

  it("enters a newly linked organization although the previous link was already tried", () => {
    // given
    signInScopedTo("acme");
    memberOf("acme", "globex", "initech");
    renderAt("initech").unmount();
    signinRedirect.mockClear();
    const { result, rerender } = renderFollowingLinks("initech");

    // when
    rerender({ linkedId: "globex" });

    // then
    expect(result.current.switching).toBe(true);
    expect(signinRedirect).toHaveBeenCalledOnce();
    expect(signinRedirect).toHaveBeenCalledWith(
      expect.objectContaining({
        scope: "openid profile email organization:globex",
      }),
    );
  });
});

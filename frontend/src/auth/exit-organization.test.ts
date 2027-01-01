import { afterEach, describe, expect, it, vi } from "vitest";

import {
  lastOrganizationId,
  setStoredActiveOrganizationId,
  storedActiveOrganizationId,
} from "@/auth/active-organization";
import { exitOrganization } from "@/auth/exit-organization";
import {
  notifyOrganizationOffline,
  setOrganizationOfflineHandler,
} from "@/auth/token";

afterEach(() => {
  setOrganizationOfflineHandler(undefined);
  localStorage.clear();
});

describe("exitOrganization", () => {
  it("forgets the organization and signs in again without one", () => {
    // given
    const signinRedirect = vi.fn(() => Promise.resolve());
    setStoredActiveOrganizationId("acme");
    localStorage.setItem("axonia.last-organization", "acme");

    // when
    exitOrganization({ signinRedirect }, "/invite/abc");

    // then
    expect(storedActiveOrganizationId()).toBeUndefined();
    expect(lastOrganizationId()).toBeUndefined();
    expect(signinRedirect).toHaveBeenCalledExactlyOnceWith({
      scope: "openid profile email",
      state: { returnTo: "/invite/abc" },
    });
  });

  it("keeps a late refusal from replacing the page on its way out", () => {
    // given
    const onOffline = vi.fn();
    setOrganizationOfflineHandler(onOffline);
    exitOrganization({ signinRedirect: () => Promise.resolve() });

    // when
    notifyOrganizationOffline("ENDED");

    // then
    expect(onOffline).not.toHaveBeenCalled();
  });
});

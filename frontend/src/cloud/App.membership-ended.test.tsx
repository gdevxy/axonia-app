// A person removed while a tab is open. The whole app with its real session and API client: only the
// network and the navigation to the sign-in are stood in for, because a loop would run through both.

import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import App from "@/App";
import {
  autoEnterAttempted,
  setStoredActiveOrganizationId,
  storedActiveOrganizationId,
} from "@/auth/active-organization";
import { cloudEdition } from "@/cloud/edition";
import { queryClient } from "@/lib/query-client";
import { jsonResponse, urlOf } from "@/test/fetch";

const startLogin = vi.hoisted(() => vi.fn());

vi.mock("@/auth/core/session-client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("@/auth/core/session-client")>()),
  startLogin,
}));

vi.mock("@/cloud/features/hubs/ui/DiscoverPage", () => ({
  DiscoverPage: () => <div>discover-lobby</div>,
}));

const ENDED = "This membership has ended";
const OTHER_COMPANY = { id: "other", name: "Other", kind: "ENTERPRISE" };

let renewals = 0;

/** Every renewal answers a new token, scoped to `org` when one is given. */
function renewal(org?: string): Response {
  renewals += 1;
  const claims = { sub: "bob", n: renewals, ...(org ? { org } : {}) };
  return jsonResponse({
    accessToken: `h.${btoa(JSON.stringify(claims))}.s`,
    expiresIn: 300,
    idToken: null,
  });
}

function aServer(
  renew: () => Response,
  answer: (path: string) => Response,
): ReturnType<typeof vi.fn> {
  const api = vi.fn(answer);
  vi.spyOn(globalThis, "fetch").mockImplementation((input) => {
    const { pathname } = new URL(urlOf(input), window.location.origin);
    return Promise.resolve(
      pathname === "/auth/refresh" ? renew() : api(pathname),
    );
  });
  return api;
}

const refusesEverything = () =>
  jsonResponse({ status: 403, code: "membership_ended" }, 403);

function removedFromAcme() {
  return aServer(() => renewal("acme"), refusesEverything);
}

function signedInWithoutAnOrganization() {
  return aServer(
    () => renewal(),
    (path) =>
      jsonResponse(
        path === "/axonia/me/organizations" ? [OTHER_COMPANY] : {},
        path === "/axonia/me/organizations" ? 200 : 404,
      ),
  );
}

function load() {
  queryClient.clear();
  return render(<App edition={cloudEdition} />);
}

beforeEach(() => {
  startLogin.mockClear();
  queryClient.setDefaultOptions({ queries: { retry: false } });
  setStoredActiveOrganizationId("acme");
  window.history.pushState({}, "", "/communities/platform");
});

afterEach(() => {
  queryClient.clear();
  sessionStorage.clear();
  localStorage.clear();
  vi.restoreAllMocks();
  window.history.pushState({}, "", "/");
});

describe("App, when the membership of its organization has ended", () => {
  it("shows one screen and does not loop", async () => {
    // given
    const api = removedFromAcme();

    // when
    load();

    // then
    expect(
      await screen.findByRole("heading", { name: ENDED }),
    ).toBeInTheDocument();
    await waitFor(() => expect(api.mock.calls.length).toBeGreaterThan(1));
    expect(screen.getAllByRole("heading")).toHaveLength(1);
    expect(startLogin).not.toHaveBeenCalled();
    expect(storedActiveOrganizationId()).toBeUndefined();
    expect(autoEnterAttempted()).toBe(true);
  });

  it("says the same after a reload whose session still names the organization", async () => {
    // given
    removedFromAcme();
    const firstLoad = load();
    await screen.findByRole("heading", { name: ENDED });
    firstLoad.unmount();

    // when
    load();

    // then
    expect(
      await screen.findByRole("heading", { name: ENDED }),
    ).toBeInTheDocument();
    expect(startLogin).not.toHaveBeenCalled();
    expect(autoEnterAttempted()).toBe(true);
  });

  it("signs in once, without the organization, when the reload finds no session", async () => {
    // given
    removedFromAcme();
    const firstLoad = load();
    await screen.findByRole("heading", { name: ENDED });
    firstLoad.unmount();
    aServer(() => jsonResponse({ status: 401 }, 401), refusesEverything);

    // when
    load();

    // then
    await waitFor(() => expect(startLogin).toHaveBeenCalledOnce());
    expect(startLogin).toHaveBeenCalledWith(
      expect.objectContaining({ scope: "openid profile email" }),
    );
  });

  it("leads to the lobby and stays there", async () => {
    // given
    removedFromAcme();
    const firstLoad = load();
    await userEvent.click(
      await screen.findByRole("button", { name: "Discover communities" }),
    );
    expect(startLogin).toHaveBeenCalledExactlyOnceWith({
      scope: "openid profile email",
      returnTo: "/",
    });
    firstLoad.unmount();
    signedInWithoutAnOrganization();
    window.history.pushState({}, "", "/");

    // when
    load();

    // then
    expect(await screen.findByText("discover-lobby")).toBeInTheDocument();
    expect(startLogin).toHaveBeenCalledOnce();
  });
});

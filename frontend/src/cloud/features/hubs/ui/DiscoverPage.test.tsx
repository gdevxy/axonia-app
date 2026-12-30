import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  activeOrganizationId,
  organizationScope,
} from "@/auth/active-organization";
import { enterOrganization } from "@/auth/enter-organization";
import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";
import { pendingCeremony } from "@/features/community/api/ceremony-handoff";

import { useHubDirectory } from "../api/use-hub-directory";
import { useJoinHub } from "../api/use-join-hub";
import { DiscoverPage } from "./DiscoverPage";

const { signinRedirect, joinMutate } = vi.hoisted(() => ({
  signinRedirect: vi.fn(),
  joinMutate: vi.fn(),
}));

vi.mock("@/auth/session", () => ({ useAuth: () => ({ signinRedirect }) }));
vi.mock("@/auth/token", () => ({ getAccessToken: vi.fn() }));
vi.mock("@/auth/active-organization", async (importActual) => {
  const actual =
    await importActual<typeof import("@/auth/active-organization")>();
  return { ...actual, activeOrganizationId: vi.fn() };
});
vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: vi.fn(),
}));
vi.mock("../api/use-hub-directory", () => ({ useHubDirectory: vi.fn() }));
vi.mock("../api/use-join-hub", () => ({ useJoinHub: vi.fn() }));
// The join flow's entry is spied on; it still calls through, so openHub's own re-authorization
// below reaches signinRedirect as it does in the app.
vi.mock("@/auth/enter-organization", async (importActual) => {
  const actual =
    await importActual<typeof import("@/auth/enter-organization")>();
  return { enterOrganization: vi.fn(actual.enterOrganization) };
});
// The topbar and dialog carry their own wiring (theme, identity, creation
// form); here they only need to prove the page opens creation.
vi.mock("./LobbyTopbar", () => ({
  LobbyTopbar: ({ onCreate }: { onCreate: () => void }) => (
    <button type="button" onClick={onCreate}>
      topbar-create
    </button>
  ),
}));
vi.mock("./CreateHubDialog", () => ({
  CreateHubDialog: ({ isOpen }: { isOpen: boolean }) =>
    isOpen ? <div>create-dialog-open</div> : null,
}));

const mockUseMyOrganizations = vi.mocked(useMyOrganizations);
const mockActiveOrganizationId = vi.mocked(activeOrganizationId);
const mockUseHubDirectory = vi.mocked(useHubDirectory);
const mockUseJoinHub = vi.mocked(useJoinHub);

// id and address are DISTINCT on purpose: authenticated wiring (join/enter/
// joined-set) must read the opaque id, the /c/ preview link must read the
// public address, and a transposition of the two has to fail a test here.
const rust = {
  id: "hub-rust",
  address: "rust",
  name: "Rust Practitioners",
  tagline: "For Rustaceans everywhere",
  memberCount: 12,
  badgeUrl: null,
  accentColor: null,
};
const go = {
  id: "hub-go",
  address: "go",
  name: "Go Guild",
  tagline: null,
  memberCount: 8,
  badgeUrl: null,
  accentColor: null,
};

function page() {
  return (
    <MemoryRouter initialEntries={["/discover"]}>
      <Routes>
        <Route path="/discover" element={<DiscoverPage />} />
        <Route path="/" element={<div>root landing</div>} />
      </Routes>
    </MemoryRouter>
  );
}

function directoryReturns(hubs: unknown[]) {
  mockUseHubDirectory.mockReturnValue({
    data: hubs,
    isPending: false,
    isError: false,
  } as never);
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
  mockActiveOrganizationId.mockReturnValue(undefined);
  mockUseMyOrganizations.mockReturnValue({ data: [] } as never);
  directoryReturns([go, rust]);
  mockUseJoinHub.mockReturnValue({
    mutate: joinMutate,
    isPending: false,
  } as never);
});

describe("DiscoverPage: newcomer", () => {
  it("spotlights the most-reached community and joins it in one click", async () => {
    // given — the directory arrives unsorted (go first); rust has more reach
    joinMutate.mockImplementation(
      (_id: string, { onSuccess }: { onSuccess: (h: typeof rust) => void }) =>
        onSuccess(rust),
    );
    render(page());
    const featured = within(screen.getByRole("group", { name: /1 of 2/ }));
    expect(featured.getByText("Featured community")).toBeInTheDocument();
    expect(featured.getByRole("heading", { name: /Rust/ })).toBeVisible();
    // The preview links (spotlight + gallery card) route by ADDRESS, not id.
    for (const link of screen.getAllByRole("link", {
      name: "Rust Practitioners",
    })) {
      expect(link).toHaveAttribute("href", "/c/rust");
    }

    // when
    await user.click(featured.getByRole("button", { name: /Join in/ }));

    // then — join/enter act on the opaque id, not the address
    expect(joinMutate).toHaveBeenCalledWith("hub-rust", expect.any(Object));
    expect(vi.mocked(enterOrganization)).toHaveBeenCalledWith(
      { signinRedirect },
      "hub-rust",
    );
    expect(pendingCeremony("hub-rust")).toBe("welcome");
  });

  it("hides the spotlight and re-queries while a query is active", async () => {
    // when
    render(page());
    await user.type(screen.getByRole("searchbox"), "rust");

    // then — search means "I know what I want"
    expect(screen.queryByText("Featured community")).not.toBeInTheDocument();
    expect(mockUseHubDirectory).toHaveBeenLastCalledWith("rust");
  });

  it("turns the spotlight into the create hero in an empty world", async () => {
    // given — no public communities, no memberships
    directoryReturns([]);
    render(page());

    // then — no generic empty state; the hero invites creation, and it works
    expect(
      screen.getByRole("heading", { name: "Start a community here" }),
    ).toBeInTheDocument();
    expect(
      screen.queryByText("No public communities found"),
    ).not.toBeInTheDocument();
    await user.click(
      screen.getByRole("button", { name: "Create a community" }),
    );
    expect(screen.getByText("create-dialog-open")).toBeInTheDocument();
  });

  it("keeps the search-specific empty state", async () => {
    // given
    directoryReturns([]);
    render(page());

    // when
    await user.type(screen.getByRole("searchbox"), "rust");

    // then
    expect(
      screen.getByText("No public communities match “rust”."),
    ).toBeInTheDocument();
  });
});

describe("DiscoverPage: member passing through", () => {
  beforeEach(() => {
    // A private community: never in the public directory, only in the
    // member's own spotlight.
    mockUseMyOrganizations.mockReturnValue({
      data: [{ id: "lodge", name: "Private Lodge" }],
    } as never);
  });

  it("spotlights the member's own communities as Jump back in", () => {
    // when
    render(page());

    // then
    expect(screen.getByText("Jump back in")).toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Private Lodge" }),
    ).toBeInTheDocument();
    expect(screen.queryByText("Featured community")).not.toBeInTheDocument();
  });

  it("re-authorizes into the community from the Open CTA", async () => {
    // when
    render(page());
    await user.click(screen.getByRole("button", { name: "Open" }));

    // then - openHub re-authorizes scoped to it (real enterOrganization underneath), and comes back
    // to the root rather than to this lobby, which would ask for the same click again
    expect(signinRedirect).toHaveBeenCalledWith({
      scope: organizationScope("lodge"),
      state: { returnTo: "/" },
    });
  });

  it("navigates to the root landing when the community is already active", async () => {
    // given
    mockActiveOrganizationId.mockReturnValue("lodge");
    render(page());

    // when
    await user.click(screen.getByRole("button", { name: "Open" }));

    // then — RootRedirect/KindLanding resolves the destination by kind
    expect(screen.getByText("root landing")).toBeInTheDocument();
    expect(vi.mocked(enterOrganization)).not.toHaveBeenCalled();
  });

  it("marks joined communities in the gallery", () => {
    // given — the member also belongs to a public one; the joined set is
    // matched by opaque org id (hub.id), never by the public address.
    mockUseMyOrganizations.mockReturnValue({
      data: [{ id: "hub-rust", name: "Rust Practitioners" }],
    } as never);

    // when
    render(page());

    // then — the rust card says Joined, go still offers Join
    const rustCard = screen
      .getAllByText("Rust Practitioners")
      .map((el) => el.closest("article"))
      .find((article) => article !== null);
    expect(rustCard).not.toBeNull();
    expect(rustCard).toHaveTextContent(/joined/i);
    expect(screen.getByText("Go Guild").closest("article")).toHaveTextContent(
      /join/i,
    );
  });

  it("says nothing is public yet under an empty gallery", () => {
    // given
    directoryReturns([]);

    // when
    render(page());

    // then
    expect(screen.getByText("Jump back in")).toBeInTheDocument();
    expect(screen.getByText("No public communities yet")).toBeInTheDocument();
    expect(screen.queryByRole("article")).not.toBeInTheDocument();
  });
});

describe("DiscoverPage: shared chrome", () => {
  it("opens creation from the topbar", async () => {
    // when
    render(page());
    await user.click(screen.getByRole("button", { name: "topbar-create" }));

    // then
    expect(screen.getByText("create-dialog-open")).toBeInTheDocument();
  });

  it("alerts when the directory cannot load", () => {
    // given
    mockUseHubDirectory.mockReturnValue({
      data: undefined,
      isPending: false,
      isError: true,
    } as never);

    // when
    render(page());

    // then
    expect(screen.getByRole("alert")).toHaveTextContent(
      /could not load the directory/i,
    );
  });
});

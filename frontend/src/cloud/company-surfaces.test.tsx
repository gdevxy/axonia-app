import { screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";

import { cloudEdition } from "@/cloud/edition";
import {
  DAY_MS,
  renderInCompany,
} from "@/cloud/features/companies/company.test-helpers";
import { GUILD } from "@/cloud/features/companies/conversion.test-helpers";
import { EditionProvider } from "@/edition-context";
import type { CurrentOrganization } from "@/features/admin/domain/current-organization";
import { TenantSettingsPage } from "@/features/admin/ui/TenantSettingsPage";
import { CommunitiesPage } from "@/pages/CommunitiesPage";
import { signOutOfTest } from "@/test/access-token";

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ signinRedirect: vi.fn() }),
}));
vi.mock("@/features/community/ui/lobby/CommunityLobby", () => ({
  CommunityLobby: () => <p>the lobby</p>,
}));

const ROUTES = {
  "/axonia/companies/current/invite-link": {
    link: {
      code: "abc",
      expiresAt: new Date(Date.now() + DAY_MS).toISOString(),
    },
  },
  "/axonia/me/organizations": [
    { id: "northwind-id", name: "Northwind", kind: "ENTERPRISE" },
  ],
  "/axonia/me/data-rights": { ownsAccount: true, canExport: true },
};

function open(page: "lobby" | "general", organization?: CurrentOrganization) {
  return renderInCompany(
    <EditionProvider edition={cloudEdition}>
      <MemoryRouter>
        {page === "lobby" ? <CommunitiesPage /> : <TenantSettingsPage />}
      </MemoryRouter>
    </EditionProvider>,
    { routes: ROUTES, ...(organization && { organization }) },
  );
}

afterEach(() => {
  vi.restoreAllMocks();
  signOutOfTest();
});

describe("a company in the Cloud", () => {
  it("opens its lobby with the invite link", async () => {
    // when
    open("lobby");

    // then
    const bar = await screen.findByText("Invite colleagues");
    const lobby = screen.getByText("the lobby");
    expect(bar.compareDocumentPosition(lobby)).toBe(
      Node.DOCUMENT_POSITION_FOLLOWING,
    );
  });

  it("carries its switch, its deletion and the way to start another", async () => {
    // when
    open("general");

    // then
    expect(
      await screen.findByRole("switch", { name: "Invite links" }),
    ).toBeVisible();
    expect(
      screen.getByRole("button", { name: "Delete this company" }),
    ).toBeVisible();
    await waitFor(() =>
      expect(screen.getByRole("button", { name: "Create" })).toBeVisible(),
    );
  });

  it("offers a community under General to become one", async () => {
    // when
    open("general", GUILD);

    // then
    expect(
      await screen.findByRole("link", { name: "Make this a company space" }),
    ).toBeVisible();
    expect(screen.queryByRole("switch", { name: "Invite links" })).toBeNull();
  });
});

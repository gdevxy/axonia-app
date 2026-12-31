import { screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";

import { openSlots } from "@/open-slots";
import { AccountPrivacyRoute } from "@/routes/settings-routes.account-gates";
import { signInScopedToForEachTest } from "@/test/access-token";
import { inEdition } from "@/test/edition-fixtures";
import { stubFetchRoutes } from "@/test/fetch-routes";
import { renderInQueryClient } from "@/test/query-client";

vi.mock("@/auth/session", () => ({
  useAuth: () => ({ user: { profile: { sub: "sub-1" } } }),
}));
vi.mock("@/features/identity/api/use-me", () => ({
  useMe: () => ({ data: undefined }),
}));

signInScopedToForEachTest("northwind");

afterEach(() => {
  vi.restoreAllMocks();
});

function openPrivacy(rights: { ownsAccount: boolean; canExport: boolean }) {
  stubFetchRoutes({
    "/axonia/me/data-rights": rights,
    "/axonia/organizations/current": {
      id: "northwind",
      name: "Northwind",
      kind: "ENTERPRISE",
      memberCount: 2,
      communicationsEnabled: true,
    },
  });
  const Edition = inEdition(openSlots);
  renderInQueryClient(
    <Edition>
      <MemoryRouter initialEntries={["/settings/account/privacy"]}>
        <Routes>
          <Route
            path="/settings/account/privacy"
            element={<AccountPrivacyRoute base="" />}
          />
          <Route path="/settings/account" element={<p>Account overview</p>} />
        </Routes>
      </MemoryRouter>
    </Edition>,
  );
}

describe("the privacy page inside a company", () => {
  it("offers the export inside a company to somebody who owns the account", async () => {
    // when
    openPrivacy({ ownsAccount: true, canExport: true });

    // then
    expect(
      await screen.findByRole("button", { name: "Download my data" }),
    ).toBeEnabled();
    expect(
      screen.getByRole("button", { name: "Delete my account" }),
    ).toBeEnabled();
  });

  it("offers deletion alone while the company vouches for the account", async () => {
    // when
    openPrivacy({ ownsAccount: true, canExport: false });

    // then
    expect(
      await screen.findByRole("button", { name: "Delete my account" }),
    ).toBeEnabled();
    expect(
      screen.queryByRole("button", { name: "Download my data" }),
    ).not.toBeInTheDocument();
  });

  it("offers neither to an account of a company", async () => {
    // when
    openPrivacy({ ownsAccount: false, canExport: false });

    // then
    expect(await screen.findByText("Account overview")).toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Delete my account" }),
    ).not.toBeInTheDocument();
  });
});

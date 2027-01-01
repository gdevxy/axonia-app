import { screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";

import { cloudEdition } from "@/cloud/edition";
import {
  renderInCompany,
  type Situation,
} from "@/cloud/features/companies/company.test-helpers";
import { EditionProvider } from "@/edition-context";
import { SettingsRoutes } from "@/routes/settings-routes";
import { signOutOfTest } from "@/test/access-token";
import { jsonResponse } from "@/test/fetch";
import { ThemeProvider } from "@/theme/ThemeProvider";

vi.mock("@/auth/session", () => ({
  useAuth: () => ({
    user: { profile: { sub: "sub-1" } },
    signinRedirect: vi.fn(),
  }),
}));
vi.mock("@/features/admin/ui/TenantSettingsPage", () => ({
  TenantSettingsPage: () => <p>Tenant settings page</p>,
}));
vi.mock("@/features/admin/ui/DirectorySyncPage", () => ({
  DirectorySyncPage: () => <p>Directory sync page</p>,
}));

const EVERYTHING = ["sso:read", "role:read", "scim:read"];

function openSettings(path: string, situation: Situation) {
  return renderInCompany(
    <EditionProvider edition={cloudEdition}>
      <ThemeProvider>
        <MemoryRouter initialEntries={[`/settings/organization/${path}`]}>
          <Routes>{SettingsRoutes({ base: "", edition: cloudEdition })}</Routes>
        </MemoryRouter>
      </ThemeProvider>
    </EditionProvider>,
    { permissions: EVERYTHING, ...situation },
  );
}

async function offered() {
  const side = await screen.findByTestId("settings-side");
  return within(side)
    .getAllByRole("link")
    .map((entry) => entry.textContent);
}

afterEach(() => {
  vi.restoreAllMocks();
  signOutOfTest();
});

describe("the settings of a company", () => {
  it("show one entry before there is a company login", async () => {
    // when
    openSettings("general", { company: { companyLogin: false } });

    // then
    const actual = await offered();
    expect(actual).toContain("Company login");
    expect(actual).not.toContain("Group access");
    expect(actual).not.toContain("Directory sync");
  });

  it("show what builds on it once there is one", async () => {
    // when
    openSettings("general", { company: { companyLogin: true } });

    // then
    expect(await offered()).toEqual(
      expect.arrayContaining([
        "Company login",
        "Group access",
        "Directory sync",
      ]),
    );
  });

  it("lead a typed address back while there is none", async () => {
    // when
    openSettings("directory-sync", { company: { companyLogin: false } });

    // then
    expect(await screen.findByText("Tenant settings page")).toBeVisible();
    expect(screen.queryByText("Directory sync page")).not.toBeInTheDocument();
  });

  it("withhold nothing when the read failed", async () => {
    // when
    openSettings("directory-sync", {
      routes: { "/axonia/companies/current": () => jsonResponse({}, 500) },
    });

    // then
    await waitFor(() =>
      expect(screen.getByText("Directory sync page")).toBeVisible(),
    );
  });
});

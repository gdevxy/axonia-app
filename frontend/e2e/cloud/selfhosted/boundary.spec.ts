import { expect, test } from "@playwright/test";

// The open build signs in the way its own specs do; a spec, not app code, so no edition is composed.
// oxlint-disable-next-line no-restricted-imports
import { signedInShell } from "../../selfhosted/shell";

// The Cloud's checks of the open edition's build: it serves none of the Cloud's pages, calls none
// of its API and offers an Owner no permission only the Cloud's modules declare. Closed, because the
// lists name what the Cloud has; run by playwright.config.ts's selfhosted-boundary project.

/** The Cloud's API: the open edition calls none of it. */
const CLOUD_API = [
  "/axonia/companies",
  "/axonia/hubs",
  "/axonia/invites",
  "/axonia/rings",
  "/axonia/sso",
  "/axonia/support",
  "/axonia/me/sessions",
  "/axonia/me/ring",
  "/public/hubs",
  "/public/invites",
];

/** Paths the Cloud edition serves and the open one does not, each reached by a fresh load. */
const CLOUD_PATHS = [
  "/pricing",
  "/legal/terms",
  "/c/acme",
  "/invite/abc123",
  "/sso-test-complete",
  "/discover",
  "/home",
  "/admin/login-methods",
  "/settings/organization/login-methods",
  "/settings/account/sessions",
  "/settings/account/ring",
];

for (const path of CLOUD_PATHS) {
  test(`serves no page at ${path}`, async ({ page }) => {
    // given
    await signedInShell(page);

    // when
    await page.goto(path);

    // then
    await expect(
      page.getByRole("heading", { name: "Page not found" }),
    ).toBeVisible();
  });
}

test("calls none of the Cloud's API on the way through the app", async ({
  page,
}) => {
  // given
  const called: string[] = [];
  page.on("request", (request) => {
    called.push(new URL(request.url()).pathname);
  });
  await signedInShell(page);

  // when
  for (const path of [
    "/",
    "/settings/account",
    "/settings/organization",
    "/docs",
  ]) {
    await page.goto(path);
    // Every query a page needs is issued as it mounts, so a page showing its title has made its
    // calls. The title, not <main>: the docs shell is its own scroll container and has none.
    await expect(page.getByRole("heading", { level: 1 }).first()).toBeVisible();
  }

  // then
  expect(
    called.filter((path) =>
      CLOUD_API.some((prefix) => path.startsWith(prefix)),
    ),
  ).toEqual([]);
});

/** What a Self-hosted Owner is founded with: every open permission and the installation's own, and nothing the Cloud adds. */
const OPEN_PERMISSIONS = [
  "organization:write",
  "organization:delete",
  "ownership:transfer",
  "member:read",
  "member:write",
  "role:read",
  "role:assign",
  "role:write",
  "scim:read",
  "scim:write",
  "community_kind:read",
  "community_kind:write",
  "library_type:read",
  "library_type:write",
  "section_type:read",
  "section_type:write",
  "community:create",
  "health:read",
  "organization:export",
  "communication:write",
  "mail_server:read",
  "mail_server:write",
  "reaction:read",
  "reaction:write",
];

test("offers an Owner no single sign-on permission", async ({ page }) => {
  // given
  await signedInShell(page, { permissions: OPEN_PERMISSIONS });
  await page.route("**/axonia/roles", (route) =>
    route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify([
        {
          id: 1,
          name: "Owner",
          description: null,
          system: true,
          permissions: OPEN_PERMISSIONS,
        },
      ]),
    }),
  );
  await page.route("**/axonia/roles/1/assignees", (route) =>
    route.fulfill({ status: 200, contentType: "application/json", body: "[]" }),
  );

  // when
  await page.goto("/settings/organization/roles/1");

  // then
  await expect(
    page.getByRole("link", {
      name: "Owner, system role, 24 of 24 permissions",
    }),
  ).toBeVisible();
  await expect(
    page.getByRole("heading", { level: 3, name: /^Directory sync/ }),
  ).toBeVisible();
  await expect(
    page.getByRole("heading", { level: 3, name: /^Mail server/ }),
  ).toBeVisible();
  await expect(
    page.getByRole("heading", { level: 3, name: /^Single sign-on/ }),
  ).toHaveCount(0);
});

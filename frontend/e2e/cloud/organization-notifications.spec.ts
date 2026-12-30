import { expect, test } from "@playwright/test";

import { stubShell } from "../api";
import { signedIn } from "../session";

test("the Cloud's organization Notifications page draws no mail server card and asks for none", async ({
  page,
}) => {
  // given
  const called: string[] = [];
  page.on("request", (request) => called.push(new URL(request.url()).pathname));
  await signedIn(page);
  await page.route("**/axonia/roundup/settings", (route) =>
    route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify({ organizationId: "default", enabled: false }),
    }),
  );
  await stubShell(page, { permissions: ["communication:write"] });

  // when
  await page.goto("/settings/organization/notifications");

  // then
  await expect(
    page.getByText("Quarterly roundup", { exact: true }),
  ).toBeVisible();
  await expect(page.getByRole("region", { name: "Mail server" })).toHaveCount(
    0,
  );
  await expect(page.getByText("Mail not configured.")).toHaveCount(0);
  expect(
    called.filter((path) => path.startsWith("/axonia/mail-server")),
  ).toEqual([]);
});

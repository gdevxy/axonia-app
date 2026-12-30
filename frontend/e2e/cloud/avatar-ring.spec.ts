import { expect, test } from "@playwright/test";

import { E2E_USER_ID, stubShell } from "../api";
import { signedIn } from "../session";

test("a chosen ring is worn at once, by keyboard, at the address the page used to have", async ({
  page,
}) => {
  // given
  let ring: string | null = null;
  await signedIn(page);
  await stubShell(page);
  await page.route("**/axonia/rings?**", (route) =>
    route.fulfill({
      json: ring === null ? [] : [{ subject: E2E_USER_ID, ring }],
    }),
  );
  await page.route("**/axonia/me/ring", (route) => {
    if (route.request().method() === "GET") {
      return route.fulfill({ json: { ring } });
    }
    ring = (route.request().postDataJSON() as { ring: string }).ring;
    return route.fulfill({ status: 204 });
  });

  // when
  await page.goto("/settings/account/axonian");
  await expect(page).toHaveURL(/\/settings\/account\/ring$/);
  await page.getByRole("radio", { name: "None" }).focus();
  await page.keyboard.press("ArrowRight");

  // then - the account menu's own avatar wears it too, and still does after a reload
  await expect(page.getByRole("radio", { name: "Gold" })).toBeChecked();
  const worn = page.getByRole("button", { name: "Account" });
  await expect(worn.getByTestId("ring-halo")).toBeVisible();
  await page.reload();
  await expect(page.getByRole("radio", { name: "Gold" })).toBeChecked();
  await expect(worn.getByTestId("ring-halo")).toBeVisible();
});

import { expect, type Page, test } from "@playwright/test";

import {
  CONVERT,
  convertElsewhere,
  GENERAL,
  stubConversion,
  stubOwnerOfCommunity,
} from "./conversion-world";

async function expectTheLobbyOfAnOwner(page: Page) {
  await expect(page).toHaveURL("/communities");
  await expect(
    page.getByRole("region", { name: "Invite colleagues" }),
  ).toBeVisible();
  await expect(
    page.getByRole("link", { name: "Start a community" }),
  ).toBeVisible();
}

test("settings left open from before lead to the lobby of the company", async ({
  page,
}) => {
  // given
  await stubConversion(page);
  await stubOwnerOfCommunity(page);
  await page.goto(GENERAL);
  const entry = page.getByRole("link", { name: "Make this a company space" });
  await expect(entry).toBeVisible();
  await convertElsewhere(page);

  // when
  await entry.click();

  // then
  await expectTheLobbyOfAnOwner(page);
});

test("the slower of two Owners reaches the lobby with all an Owner has there", async ({
  page,
}) => {
  // given
  await stubConversion(page);
  await stubOwnerOfCommunity(page);
  await page.goto(CONVERT);
  const press = page.getByRole("button", { name: "Make it a company space" });
  await expect(press).toBeEnabled();
  await convertElsewhere(page);

  // when
  await press.click();

  // then
  await expectTheLobbyOfAnOwner(page);
});

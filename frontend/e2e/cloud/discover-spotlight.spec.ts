import type { Page } from "@playwright/test";
import { expect, test } from "@playwright/test";

import { stubShell } from "../api";
import { signedIn } from "../session";

const hubs = ["Platform Guild", "Data Guild", "Design Circle"].map(
  (name, index) => ({
    id: `hub-${index}`,
    address: null,
    name,
    tagline: null,
    memberCount: 30 - index,
  }),
);

const spotlight = (page: Page) =>
  page.getByRole("region", { name: "Featured community" });

/** The slide on show: the carousel makes every other slide inert. */
const activeSlide = (page: Page) =>
  spotlight(page)
    .locator('[aria-roledescription="slide"]:not([inert])')
    .getAttribute("aria-label");

/** Somewhere off the spotlight, so hovering it does not hold the rotation. */
async function pointElsewhere(page: Page): Promise<void> {
  await page.mouse.move(5, (page.viewportSize()?.height ?? 800) - 5);
}

test.use({ viewport: { width: 1440, height: 900 } });

test.beforeEach(async ({ page }) => {
  await signedIn(page, { org: undefined });
  await page.route("**/public/hubs*", (route) => route.fulfill({ json: hubs }));
  await stubShell(page, { myOrganizations: [] });
  await page.goto("/discover");
  await expect(spotlight(page)).toBeVisible();
});

test("the spotlight moves with its arrows and dots", async ({ page }) => {
  // given
  await expect.poll(() => activeSlide(page)).toBe("Platform Guild, 1 of 3");

  // when / then
  await spotlight(page).getByRole("button", { name: "Next slide" }).click();
  await expect.poll(() => activeSlide(page)).toBe("Data Guild, 2 of 3");

  // when / then
  await spotlight(page).getByRole("button", { name: "Previous slide" }).click();
  await expect.poll(() => activeSlide(page)).toBe("Platform Guild, 1 of 3");

  // when / then
  await spotlight(page)
    .getByRole("button", { name: "Show Design Circle" })
    .click();
  await expect.poll(() => activeSlide(page)).toBe("Design Circle, 3 of 3");
});

test("a sideways drag moves the spotlight on", async ({ page }) => {
  // given
  const box = await spotlight(page).boundingBox();
  if (box === null) throw new Error("no spotlight");
  const y = box.y + 40;

  // when
  await page.mouse.move(box.x + box.width * 0.8, y);
  await page.mouse.down();
  await page.mouse.move(box.x + box.width * 0.3, y, { steps: 12 });
  await page.mouse.up();

  // then
  await expect.poll(() => activeSlide(page)).toBe("Data Guild, 2 of 3");
});

test("pause stops the rotation", async ({ page }) => {
  test.setTimeout(60_000);

  // given - it rotates on its own
  await pointElsewhere(page);
  await expect
    .poll(() => activeSlide(page), { timeout: 10_000 })
    .toBe("Data Guild, 2 of 3");

  // when
  await spotlight(page).getByRole("button", { name: "Pause" }).click();
  await pointElsewhere(page);

  // then - a whole interval and more passes without the slide changing
  await expect(
    expect
      .poll(() => activeSlide(page), { timeout: 9_000 })
      .not.toBe("Data Guild, 2 of 3"),
  ).rejects.toThrow();
  await expect(
    spotlight(page).getByRole("button", { name: "Play" }),
  ).toBeVisible();
});

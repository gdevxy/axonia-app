import { expect, type Page, test } from "@playwright/test";

import { overflowing } from "../overflow";
import {
  AMARA,
  CONVERT,
  converted,
  DEV,
  GENERAL,
  JONAS,
  LATE,
  lost,
  membersChanged,
  person,
  stubConversion,
} from "./conversion-world";

const button = (page: Page, name: string) => page.getByRole("button", { name });
const mainButton = (page: Page) => button(page, "Make it a company space");

/** Steps through the page with the Tab key alone until `name` holds the focus. */
async function tabTo(page: Page, name: string) {
  for (let step = 0; step < 40; step++) {
    await page.keyboard.press("Tab");
    const focused = await page.evaluate(() => {
      const { activeElement } = document;
      return (
        activeElement?.getAttribute("aria-label") ??
        activeElement?.textContent?.trim()
      );
    });
    if (focused === name) return;
  }
  throw new Error(`${name} is out of the keyboard's reach`);
}

/** Whether the focused element is what stands at its own lower edge, and no bar over it. */
function focusIsUncovered(page: Page) {
  return page.evaluate(() => {
    const focused = document.activeElement;
    if (focused === null) return false;
    const { left, width, bottom } = focused.getBoundingClientRect();
    const top = document.elementFromPoint(left + width / 2, bottom - 2);
    return focused.contains(top);
  });
}

for (const [size, device] of [
  ["1280 px", { viewport: { width: 1280, height: 800 } }],
  [
    "412 px",
    {
      viewport: { width: 412, height: 892 },
      isMobile: true,
      hasTouch: true,
    },
  ],
] as const) {
  test.describe(`at ${size}, dark, by keyboard, with reduced motion`, () => {
    test.use({
      ...device,
      colorScheme: "dark",
      contextOptions: { reducedMotion: "reduce" },
    });

    test("a community becomes a company, and its Owner goes inside", async ({
      page,
    }) => {
      // given
      const sent = await stubConversion(page, {
        answers: [
          membersChanged([LATE, AMARA, JONAS, DEV]),
          converted("Northwind"),
        ],
      });
      await page.goto(GENERAL);
      await expect(
        page.getByRole("link", { name: "Make this a company space" }),
      ).toBeVisible();

      // when
      await tabTo(page, "Make this a company space");
      await page.keyboard.press("Enter");

      // then
      await expect(page).toHaveURL(CONVERT);
      await expect(page.locator("html")).toHaveClass(/theme-dark/);
      await expect(page.getByLabel("Company")).toHaveValue("Platform Guild");
      await expect(
        page.getByRole("main").getByText("Platform Guild", { exact: true }),
      ).toBeVisible();
      expect(await overflowing(page)).toEqual([]);

      // when
      await page.getByLabel("Company").focus();
      await page.keyboard.press("ControlOrMeta+a");
      await page.keyboard.type("Northwind");
      await tabTo(page, "Remove Jonas Lind");
      await page.keyboard.press("Enter");
      await expect(button(page, "Keep Jonas Lind")).toBeFocused();
      await tabTo(page, "Make it a company space");
      await page.keyboard.press("Enter");

      // then
      await expect(page.getByRole("alert")).toHaveText(
        "Priya Nair joined in the meantime. Nothing has changed yet.",
      );
      await expect(page.getByText("New", { exact: true })).toBeVisible();
      await expect(button(page, "Keep Jonas Lind")).toBeVisible();
      await expect(mainButton(page)).toBeFocused();
      expect(await overflowing(page)).toEqual([]);

      // when
      await page.keyboard.press("Enter");

      // then
      await expect(
        page.getByRole("heading", { name: "Northwind has a home" }),
      ).toBeVisible();
      await expect(page.locator("[data-ceremony-stage]")).toHaveCount(0);
      await expect(button(page, "Go inside")).toBeFocused();
      await expect(
        page.getByText("Only invited people can get in.", { exact: true }),
      ).toBeInViewport();
      expect(await overflowing(page)).toEqual([]);
      expect(sent).toEqual([
        {
          companyName: "Northwind",
          seen: ["amara", "jonas", "dev-user"],
          removed: ["jonas"],
        },
        {
          companyName: "Northwind",
          seen: ["late", "amara", "jonas", "dev-user"],
          removed: ["jonas"],
        },
      ]);

      // when
      await page.keyboard.press("Enter");

      // then
      await expect(page).toHaveURL("/communities");
      await expect(
        page.getByRole("link", { name: "Platform Guild" }).first(),
      ).toBeVisible();
    });

    test("a long list keeps the button in sight, and a failure says so there", async ({
      page,
    }) => {
      // given
      const crowd = Array.from({ length: 40 }, (_, index) =>
        person(
          `p${String(index)}`,
          `Person ${String(index + 1)}`,
          "2026-08-01T10:00:00Z",
        ),
      );
      await stubConversion(page, { members: [...crowd, DEV] });
      await page.goto(CONVERT);

      // when
      await page
        .getByRole("button", { name: "Remove Person 1", exact: true })
        .focus();

      // then
      for (const next of Array.from({ length: 12 }, (_, step) => step + 2)) {
        await page.keyboard.press("Tab");
        await expect(
          page.getByRole("button", {
            name: `Remove Person ${String(next)}`,
            exact: true,
          }),
        ).toBeFocused();
        await expect.poll(() => focusIsUncovered(page)).toBe(true);
      }
      await expect(mainButton(page)).toBeInViewport({ ratio: 1 });

      // when
      await mainButton(page).focus();
      await page.keyboard.press("Enter");

      // then
      await expect(page.getByRole("alert")).toHaveText(
        "Something went wrong. Nothing has changed.",
      );
      await expect(page.getByRole("alert")).toBeInViewport({ ratio: 1 });
      await expect(mainButton(page)).toBeEnabled();
    });

    test("a lost answer is looked up again until the outcome is known", async ({
      page,
    }) => {
      // given
      const sent = await stubConversion(page, {
        answers: [lost],
        lostLooks: 1,
      });
      await page.goto(CONVERT);

      // when
      await mainButton(page).focus();
      await page.keyboard.press("Enter");

      // then
      await expect(page.getByRole("alert")).toHaveText(
        "The outcome is unknown.",
      );
      await expect(button(page, "Look again")).toBeInViewport({ ratio: 1 });
      await expect(mainButton(page)).toBeEnabled();
      expect(await overflowing(page)).toEqual([]);

      // when
      await page.keyboard.press("Shift+Tab");
      await expect(button(page, "Look again")).toBeFocused();
      await page.keyboard.press("Enter");

      // then
      await expect(
        page.getByRole("heading", { name: "Northwind has a home" }),
      ).toBeVisible();
      expect(sent).toHaveLength(1);
    });
  });
}

test("the ceremony plays out on its own and leaves the way in", async ({
  page,
}) => {
  // given
  await stubConversion(page, { answers: [converted("Northwind")] });
  await page.goto(CONVERT);

  // when
  await mainButton(page).click();

  // then
  await expect(page.locator("[data-ceremony-stage]")).toBeVisible();
  await expect(page.locator("[data-ceremony-stage]")).toHaveCount(0, {
    timeout: 15_000,
  });
  await expect(button(page, "Go inside")).toBeFocused();
  await expect(page.getByText("Platform Guild", { exact: true })).toBeVisible();
});

test("whoever came along is told once", async ({ page }) => {
  // given
  await stubConversion(page, {
    notice: { communityName: "Platform Guild", companyName: "Northwind" },
  });
  const notice = page.getByRole("dialog", {
    name: "Platform Guild now belongs to Northwind.",
  });
  await page.goto("/communities");
  await expect(button(page, "Leave this company")).toBeVisible();

  // when
  await button(page, "Close").click();

  // then
  await expect(notice).toBeHidden();

  // when
  await page.reload();

  // then
  await expect(
    page.getByRole("link", { name: "Platform Guild" }).first(),
  ).toBeVisible();
  await expect(notice).toBeHidden();
});

test("the address of another community never opens this one's form", async ({
  page,
}) => {
  // given
  await stubConversion(page);

  // when
  await page.goto("/communities/data-circle/company-space");

  // then
  await expect(page).toHaveURL("/communities/data-circle");
  await expect(mainButton(page)).toHaveCount(0);
});

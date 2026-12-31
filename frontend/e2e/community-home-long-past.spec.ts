import type { Page } from "@playwright/test";
import { expect, test } from "@playwright/test";

import { busyHome } from "./busy-home";
import { shellOfCommunity, SLUG, stubReads } from "./community-home";
import { longPastHome } from "./long-past-home";
import { overflowing } from "./overflow";
import { quietNerve } from "./quiet-nerve";

const DESKS = [
  { width: 1440, height: 900 },
  { width: 1280, height: 720 },
];
const PHONE = { width: 412, height: 860 };

const visit = async (page: Page, session: number) => {
  await quietNerve(page);
  await stubReads(page, { ...shellOfCommunity, ...longPastHome });
  await page.goto(`/communities/${SLUG}?session=${String(session)}`);
  await expect(
    page.getByRole("heading", {
      level: 1,
      name: `Session ${String(session)}`,
      exact: true,
    }),
  ).toBeVisible();
  await expect(page.getByText("The last talk")).toBeAttached();
};

const line = (page: Page) => page.getByRole("slider", { name: "Session" });

for (const viewport of DESKS) {
  test(`a full programme scrolls inside a ${viewport.width} by ${viewport.height} window, with the line and the actions in place`, async ({
    page,
  }) => {
    // given
    await page.setViewportSize(viewport);

    // when
    await visit(page, 45);

    // then
    await expect(line(page)).toBeInViewport({ ratio: 1 });
    const open = page.getByRole("link", { name: "Open the session" });
    await expect(open).toBeInViewport({ ratio: 1 });
    const last = page.getByText("The last talk");
    await expect(last).not.toBeInViewport();

    // when
    await page.getByRole("region", { name: "Programme" }).hover();
    await page.mouse.wheel(0, 1200);

    // then
    await expect(last).toBeInViewport({ ratio: 1 });
  });
}

test("the line stands still on a desk while sessions of every length pass", async ({
  page,
}) => {
  // given
  await page.setViewportSize({ width: 1440, height: 900 });
  await visit(page, 45);
  const before = await line(page).boundingBox();

  // when
  await page.keyboard.press("ArrowRight");
  await page.keyboard.press("ArrowRight");

  // then
  await expect(
    page.getByRole("heading", { level: 1, name: "Session 47" }),
  ).toBeVisible();
  expect((await line(page).boundingBox())?.y).toBe(before?.y);
});

test("on a phone the line comes before the words and nothing scrolls inside the page", async ({
  page,
}) => {
  // given
  await page.setViewportSize(PHONE);

  // when
  await visit(page, 45);

  // then
  await expect(line(page)).toBeInViewport({ ratio: 1 });
  const title = page.getByRole("heading", { level: 1, name: "Session 45" });
  expect((await line(page).boundingBox())!.y).toBeLessThan(
    (await title.boundingBox())!.y,
  );
  await expect(page.getByRole("region", { name: "Programme" })).toHaveCount(0);
  expect(await overflowing(page)).toEqual([]);
});

test("the picker that fills a free place opens over the page, whole", async ({
  page,
}) => {
  // given
  await page.setViewportSize({ width: 1280, height: 720 });
  await stubReads(page, { ...shellOfCommunity, ...busyHome });
  await page.goto(`/communities/${SLUG}`);

  // when
  await page.getByRole("button", { name: /^Fill it: Tracing/ }).click();

  // then
  const search = page.getByRole("textbox", { name: "Search people" });
  await expect(search).toBeFocused();
  await expect(search).toBeInViewport({ ratio: 1 });
});

test("on a phone that draws no picture the way back stays clear of the top bar", async ({
  page,
}) => {
  // given
  await page.setViewportSize(PHONE);
  await stubReads(page, { ...shellOfCommunity, ...longPastHome });

  // when
  await page.goto(`/communities/${SLUG}?session=45`);

  // then
  await expect(page.getByTestId("still-nerve")).toBeAttached();
  const back = page.getByRole("button", { name: "Back to the present" });
  await expect(back).toBeVisible();
  const bar = await page.getByRole("banner").boundingBox();
  expect((await back.boundingBox())!.y).toBeGreaterThanOrEqual(
    bar!.y + bar!.height,
  );
});

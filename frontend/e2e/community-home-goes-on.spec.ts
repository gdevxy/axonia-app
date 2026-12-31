import { expect, test } from "@playwright/test";

import { busyHome } from "./busy-home";
import { community, shellOfCommunity, SLUG, stubReads } from "./community-home";

const WINDOWS = [
  { width: 1440, height: 900 },
  { width: 1280, height: 720 },
  { width: 412, height: 860 },
];
const ENOUGH_TO_BE_SEEN = 64;

for (const viewport of WINDOWS) {
  test(`the community's card shows at the foot of a ${viewport.width} by ${viewport.height} window and one press leads to it`, async ({
    page,
  }) => {
    // given
    await page.setViewportSize(viewport);
    await stubReads(page, shellOfCommunity);
    await page.goto(`/communities/${SLUG}`);
    const card = page.getByRole("region", { name: "Community identity" });
    const button = page.getByRole("button", {
      name: `More about ${community.name}`,
    });
    await expect(button).toBeVisible();
    const tabs = page.getByTestId("community-tabs");
    const floor = (await tabs.isVisible())
      ? ((await tabs.boundingBox())?.y ?? 0)
      : viewport.height;
    const top = async () => (await card.boundingBox())?.y ?? Infinity;

    // then
    await expect
      .poll(async () => floor - (await top()))
      .toBeGreaterThanOrEqual(ENOUGH_TO_BE_SEEN);

    // when
    await button.click();

    // then
    await expect.poll(top).toBeLessThan(140);
    await expect(button).toBeHidden();
  });
}

for (const viewport of [
  { width: 1280, height: 520 },
  { width: 412, height: 860 },
]) {
  test(`a next session that fills a ${viewport.width} by ${viewport.height} window still shows the way down`, async ({
    page,
  }) => {
    // given
    await page.setViewportSize(viewport);
    await stubReads(page, { ...shellOfCommunity, ...busyHome });
    await page.goto(`/communities/${SLUG}`);
    await expect(
      page.getByText("Tracing across service borders"),
    ).toBeVisible();
    const card = page.getByRole("region", { name: "Community identity" });
    const button = page.getByRole("button", {
      name: `More about ${community.name}`,
    });
    const top = async () => (await card.boundingBox())?.y ?? Infinity;
    await expect.poll(top).toBeGreaterThan(viewport.height);

    // then - it stands inside the page, on a ground of its own
    await expect(button).toBeVisible();
    await expect(button).toBeInViewport({ ratio: 1 });
    const tabs = await page.getByTestId("community-tabs").boundingBox();
    const box = (await button.boundingBox())!;
    expect(box.y + box.height).toBeLessThanOrEqual(tabs?.y ?? viewport.height);
    await expect(page.locator("[data-way-ground]")).toHaveCSS("opacity", "1");

    // when
    await button.click();

    // then
    await expect.poll(top).toBeLessThan(140);
    await expect(button).toBeHidden();
  });
}

test("the way down moves onto the card's edge as soon as that is in view", async ({
  page,
}) => {
  // given
  await page.setViewportSize({ width: 1280, height: 520 });
  await stubReads(page, { ...shellOfCommunity, ...busyHome });
  await page.goto(`/communities/${SLUG}`);
  await expect(page.getByText("Tracing across service borders")).toBeVisible();
  const card = page.getByRole("region", { name: "Community identity" });
  const button = page.getByRole("button", {
    name: `More about ${community.name}`,
  });

  // when
  await page.setViewportSize({ width: 1280, height: 1100 });

  // then
  const middleOnEdge = async () => {
    const [box, edge] = await Promise.all([
      button.boundingBox(),
      card.boundingBox(),
    ]);
    return Math.abs(box!.y + box!.height / 2 - edge!.y);
  };
  await expect.poll(middleOnEdge).toBeLessThan(2);
  await expect(page.locator("[data-way-ground]")).toHaveCSS("opacity", "0");
});

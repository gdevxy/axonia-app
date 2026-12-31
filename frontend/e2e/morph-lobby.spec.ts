import type { Page } from "@playwright/test";
import { expect, test } from "@playwright/test";

import {
  community,
  member,
  shellOfCommunity,
  SLUG,
  stubReads,
} from "./community-home";
import { lobbyItem, lobbyItems, stubLobby } from "./lobby-support";
import {
  group,
  groupsDuring,
  noGroupsDuring,
  recordMorphs,
  stubImages,
} from "./morph-support";

const pictured = {
  ...community,
  heroUrl: "/morph-hero.png",
  badgeUrl: "/morph-badge.png",
};

const communityGroups = ["badge", "name"].map((part) =>
  group(part, `community-${SLUG}`),
);
const cardGroups = [group("name", `community-${SLUG}`)];

async function visitLobby(
  page: Page,
  role: string | null = "ORGANIZER",
): Promise<void> {
  await recordMorphs(page);
  await stubReads(page, {
    ...shellOfCommunity,
    [`/axonia/communities/${SLUG}`]: pictured,
  });
  await stubLobby(page, {
    billboard: [],
    shelves: [
      {
        key: "OTHERS",
        items: [
          ...lobbyItems(100, 14, { role: "MEMBER" }),
          lobbyItem({ ...pictured, role }),
        ],
      },
    ],
  });
  await stubImages(page);
  await page.goto("/communities");
}

const tileOf = (page: Page) =>
  page.getByRole("link", { name: community.name }).first();
const heroHeading = (page: Page) =>
  page.getByRole("heading", { name: community.name });

const mainScrollTop = (page: Page) =>
  page.locator("main").evaluate((main) => main.scrollTop);

/**
 * Points at the session link and clicks once the reads it waits for have answered. A morph only
 * plays when its destination is ready within the 300 ms budget (use-morph-navigate.ts); a
 * route-fulfilled read under a loaded parallel run can take longer, and the app then rightly
 * navigates without morphing. Pointing first is what a reader does, and it starts the same reads.
 */
test("a joined lobby card opens into its home in one click, and back replays the morph into the card", async ({
  page,
}) => {
  // given
  await visitLobby(page);
  const tile = tileOf(page);
  await tile.scrollIntoViewIfNeeded();
  expect(await mainScrollTop(page)).toBeGreaterThan(0);

  // when / then - a card wears no badge, so its name is what morphs, out and back
  await groupsDuring(page, () => tile.click(), cardGroups);
  await expect(page).toHaveURL(`/communities/${SLUG}`);
  await expect(heroHeading(page)).toBeVisible();

  // when / then
  await groupsDuring(page, () => page.goBack(), cardGroups);
  await expect(page).toHaveURL("/communities");
  await expect(tile).toBeInViewport();
  expect(await mainScrollTop(page)).toBeGreaterThan(0);
});

test("an unjoined card's threshold peeks inside through the morph", async ({
  page,
}) => {
  // given
  await visitLobby(page, null);
  await page.getByRole("button", { name: community.name }).first().click();
  const peek = page
    .getByRole("dialog", { name: community.name })
    .getByRole("link", { name: "Peek inside" });

  // when / then
  await groupsDuring(page, () => peek.click(), communityGroups);
  await expect(page).toHaveURL(`/communities/${SLUG}`);
});

test("joining from a lobby threshold plays the welcome and never morphs", async ({
  page,
}) => {
  test.slow();

  // given
  await recordMorphs(page);
  await stubReads(page, {
    ...shellOfCommunity,
    [`/axonia/communities/${SLUG}`]: pictured,
    [`/axonia/communities/${SLUG}/members`]: { ...member, role: "MEMBER" },
  });
  await stubLobby(page, {
    billboard: [],
    shelves: [{ key: "EXPLORE", items: [lobbyItem(pictured)] }],
  });
  await stubImages(page);
  await page.goto("/communities");
  const stage = page.locator("[data-ceremony-stage]");
  await page.getByRole("button", { name: community.name }).click();

  // when / then
  await noGroupsDuring(
    page,
    () =>
      page
        .getByRole("dialog", { name: community.name })
        .getByRole("button", { name: "Join" })
        .click(),
    () => expect(stage).toBeVisible(),
  );
  await expect(page).toHaveURL(`/communities/${SLUG}`);

  // then the hero image survives the ceremony's end instead of being decoded again
  const banners = page.locator("img[data-focal-image]");
  await banners.evaluateAll((imgs) => {
    for (const img of imgs) img.setAttribute("data-kept", "");
  });
  await expect(stage).toBeHidden({ timeout: 15_000 });
  await expect(banners.first()).toBeVisible();
  await expect(
    page.locator("img[data-focal-image]:not([data-kept])"),
  ).toHaveCount(0);
});

test("reduced motion opens the home without a morph", async ({ page }) => {
  // given
  await page.emulateMedia({ reducedMotion: "reduce" });
  await visitLobby(page);

  // when / then
  await noGroupsDuring(
    page,
    () => tileOf(page).click(),
    () => expect(heroHeading(page)).toBeVisible(),
  );
});

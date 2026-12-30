import { expect, test } from "@playwright/test";

import { SLUG } from "./community-home";
import { joinable, strandNames, visitLobby } from "./lobby-visit";

test.describe("at a desk", () => {
  test.use({ viewport: { width: 1440, height: 900 } });

  test("the shelves follow the front, each under its own heading", async ({
    page,
  }) => {
    // when
    await visitLobby(page);

    // then
    for (const [shelf, card] of [
      ["Joined", "Frontend Guild"],
      ["Sessions this week", "Kafka Circle"],
      ["Growing fast", "Community 41"],
      ["Every other community", "Community 51"],
    ]) {
      await expect(
        page
          .getByRole("region", { name: shelf })
          .getByRole("article", { name: card }),
      ).toBeVisible();
    }
  });

  test("a joined card opens its community in one click, with no threshold", async ({
    page,
  }) => {
    // given
    await visitLobby(page);

    // when
    await page
      .getByRole("region", { name: "Joined" })
      .getByRole("link", { name: "Frontend Guild" })
      .click();

    // then
    await expect(page).toHaveURL("/communities/frontend-guild");
    await expect(page.getByRole("dialog")).toHaveCount(0);
  });

  test("a card opens its threshold, and Escape hands focus back to the card", async ({
    page,
  }) => {
    // given
    await visitLobby(page);
    const card = page
      .getByRole("region", { name: "Growing fast" })
      .getByRole("button", { name: "Community 42" });

    // when
    await card.click();

    // then
    await expect(
      page.getByRole("dialog", { name: "Community 42" }),
    ).toBeVisible();

    // when
    await page.keyboard.press("Escape");

    // then
    await expect(page.getByRole("dialog")).toHaveCount(0);
    await expect(card).toBeFocused();
  });

  test("a search trades the front and the shelves for its matches", async ({
    page,
  }) => {
    // given
    await visitLobby(page);

    // when
    await page
      .getByRole("searchbox", { name: "Search communities" })
      .fill("kafka");

    // then
    await expect(
      page
        .getByRole("region", { name: "Matches" })
        .getByRole("button", { name: "Kafka Circle" }),
    ).toBeVisible();
    await expect(strandNames(page)).toHaveCount(0);
    await expect(page.getByRole("region", { name: "Joined" })).toHaveCount(0);
  });

  test("Join on a threshold joins, then departs to the community's welcome", async ({
    page,
  }) => {
    // given
    await visitLobby(page);
    await page.getByRole("button", { name: joinable.name }).click();
    const dialog = page.getByRole("dialog", { name: joinable.name });
    const joined = page.waitForRequest(
      (request) =>
        request.method() === "POST" &&
        new URL(request.url()).pathname ===
          `/axonia/communities/${SLUG}/members`,
    );

    // when
    await dialog.getByRole("button", { name: "Join" }).click();

    // then
    await joined;
    await expect(page.locator("[data-ceremony-stage]")).toBeVisible();
    await expect(page).toHaveURL(`/communities/${SLUG}`);
  });
});

test.describe("on a phone", () => {
  test.use({
    viewport: { width: 412, height: 892 },
    isMobile: true,
    hasTouch: true,
  });

  test("the lobby never scrolls sideways", async ({ page }) => {
    // given
    await visitLobby(page);
    await expect(
      page.getByRole("region", { name: "Every other community" }),
    ).toBeVisible();

    // when
    const width = await page.locator("main").evaluate((main) => ({
      scroll: main.scrollWidth,
      client: main.clientWidth,
    }));

    // then
    expect(width.scroll).toBeLessThanOrEqual(width.client);
  });
});

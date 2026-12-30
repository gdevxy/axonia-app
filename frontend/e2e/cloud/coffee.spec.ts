import { expect, test } from "@playwright/test";

import { stubShell } from "../api";
import { lobbyItems, stubLobby } from "../lobby-support";
import { anonymous, signedIn } from "../session";

const COFFEE = "https://buymeacoffee.com/gdevxy";

test("offers a member the next coffee, from the account menu and at the end of the communities page", async ({
  page,
}) => {
  // given
  await signedIn(page);
  await stubShell(page);
  await stubLobby(page, {
    billboard: [],
    shelves: [{ key: "JOINED", items: lobbyItems(1, 2, { role: "MEMBER" }) }],
  });

  // when
  await page.goto("/communities");

  // then - the whole card is the link, so a press on its title follows it
  const card = page.getByRole("complementary", {
    name: "Free, and made with coffee",
  });
  await expect(card.getByRole("link")).toHaveAttribute("href", COFFEE);
  await page
    .context()
    .route(`${COFFEE}**`, (route) =>
      route.fulfill({ contentType: "text/html", body: "<p>elsewhere</p>" }),
    );
  const opened = page.waitForEvent("popup");
  await card.click({ position: { x: 12, y: 12 } });
  expect((await opened).url()).toBe(COFFEE);

  // and - the router leaves an address on another site as it is
  await page.getByRole("button", { name: "Account" }).click();
  const item = page.getByRole("menuitem", { name: "Buy me a coffee" });
  await expect(item).toHaveAttribute("href", COFFEE);
  await expect(item).toHaveAttribute("target", "_blank");
});

for (const [former, now] of [
  ["/pricing", "/"],
  ["/legal/refunds", "/legal/terms"],
] as const) {
  test(`leads from ${former} to ${now}`, async ({ page }) => {
    // given
    await anonymous(page);

    // when
    await page.goto(former);

    // then
    await expect(page).toHaveURL(new RegExp(`${now}$`));
    await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
  });
}

import { expect, test } from "@playwright/test";

import { convertElsewhere, GENERAL, stubConversion } from "./conversion-world";

for (const viewport of [
  { width: 1280, height: 800 },
  { width: 375, height: 740 },
]) {
  test(`an Owner renames the company at ${viewport.width} pixels`, async ({
    page,
  }) => {
    // given
    await page.setViewportSize(viewport);
    let name =
      "Northwind Traders International Consulting and Engineering Group";
    await stubConversion(page);
    await convertElsewhere(page);
    const company = () => ({
      id: "default",
      name,
      kind: "ENTERPRISE",
      memberCount: 3,
    });
    await page.route("**/axonia/organizations/current", (route) =>
      route.fulfill({ json: company() }),
    );
    await page.route("**/axonia/me/organizations", (route) =>
      route.fulfill({ json: [company()] }),
    );
    await page.route("**/axonia/companies/current/name", (route) => {
      ({ name } = route.request().postDataJSON() as { name: string });
      return route.fulfill({ status: 204 });
    });
    await page.goto(GENERAL);
    const pencil = page.getByRole("button", { name: "Rename company" });
    await expect(pencil).toBeInViewport({ ratio: 1 });
    await page.screenshot({ path: test.info().outputPath("before.png") });

    // when
    await pencil.click();
    const dialog = page.getByRole("dialog", { name: "Rename company" });
    await dialog.getByRole("textbox").fill("Southwind");
    await page.screenshot({
      path: test.info().outputPath("dialog.png"),
      animations: "disabled",
    });
    await dialog.getByRole("button", { name: "Rename" }).click();

    // then
    await expect(dialog).toBeHidden();
    await expect(
      page.getByRole("main").getByText("Southwind", { exact: true }).first(),
    ).toBeVisible();
    await expect(page.getByText(/Northwind Traders/)).toHaveCount(0);
    await expect(pencil).toBeFocused();
    await page.screenshot({ path: test.info().outputPath("after.png") });
  });
}

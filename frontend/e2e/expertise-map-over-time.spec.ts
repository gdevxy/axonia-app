import type { Locator, Page } from "@playwright/test";
import { expect, test } from "@playwright/test";

import { FIRST_MARK, SLUG, stubbedMap, unstubbed } from "./expertise-map-data";
import { differingPixels, paintedColours } from "./painted-colours";

// Frames of a live canvas never match exactly; below this many differing pixels two pictures are the same one.
const SAME = 40;
const MID_ECHO_MS = 750;
const SETTLE_TIMEOUT_MS = 15_000;

// Tall enough that the whole canvas fits the viewport, so a screenshot of it never scrolls the page mid-echo.
const VIEWPORT = { width: 1280, height: 1000 };
test.use({ viewport: VIEWPORT });

async function still(page: Page, canvas: Locator): Promise<Buffer> {
  let last = await canvas.screenshot();
  let stable = 0;
  await expect
    .poll(
      async () => {
        const next = await canvas.screenshot();
        stable =
          (await differingPixels(next, last, page)) < SAME ? stable + 1 : 0;
        last = next;
        return stable;
      },
      { timeout: SETTLE_TIMEOUT_MS },
    )
    .toBeGreaterThanOrEqual(2);
  return last;
}

async function open(page: Page): Promise<Locator> {
  await page.goto(`/communities/${SLUG}/expertise?view=map`);
  await page.getByRole("radio", { name: "Over time" }).click();
  const canvas = page.getByTestId("map-picture").locator("canvas");
  await expect(canvas).toBeVisible();
  await expect
    .poll(async () => paintedColours(await canvas.screenshot(), page), {
      timeout: SETTLE_TIMEOUT_MS,
    })
    .toBeGreaterThan(1);
  return canvas;
}

const strip = (page: Page) => page.getByTestId("contribution-strip");

/** The overlay's buttons are deaf to the pointer, which the drawing itself serves, so they are opened by a key. */
async function openByKeyboard(page: Page) {
  const target = page.getByRole("button", { name: FIRST_MARK }).first();
  await target.focus();
  await target.press("Enter");
}

test.beforeEach(stubbedMap);

for (const width of [900, 1440]) {
  test(`opening a mark leaves the picture as it is at ${width} pixels`, async ({
    page,
  }) => {
    // given
    await page.setViewportSize({ width, height: 800 });
    const canvas = await open(page);
    const before = await canvas.boundingBox();

    // when
    await openByKeyboard(page);

    // then
    await expect(strip(page)).toBeVisible();
    const after = await canvas.boundingBox();
    expect(after?.width).toBe(before?.width);
    expect(after?.height).toBe(before?.height);
  });
}

test("a mark opens its contribution, wholly in sight", async ({ page }) => {
  // given
  await page.setViewportSize({ width: 1280, height: 720 });
  await open(page);

  // when
  await openByKeyboard(page);

  // then
  await expect(strip(page).getByText("Ada Lovelace")).toBeVisible();
  await expect(strip(page)).toBeInViewport({ ratio: 1 });
  expect([...unstubbed]).toEqual([]);
});

test("every kind of contribution is reachable by keyboard, not just the talks", async ({
  page,
}) => {
  // when
  await open(page);

  // then
  for (const kind of ["a talk", "an artifact", "an idea", "an action item"]) {
    await expect(
      page.getByRole("button", { name: new RegExp(`, ${kind} by `) }).first(),
    ).toBeAttached();
  }
});

/** The only thing in either suite that proves a click on the drawing opens anything at all. */
test("a click on the drawing opens the mark under it, and open ground puts it away", async ({
  page,
}) => {
  // given
  const canvas = await open(page);
  const target = page.getByRole("button", { name: FIRST_MARK }).first();
  const at = (await target.boundingBox())!;

  // when
  await page.mouse.click(at.x + at.width / 2, at.y + at.height / 2);

  // then
  await expect(strip(page)).toBeVisible();

  // when
  const box = (await canvas.boundingBox())!;
  await page.mouse.click(box.x + box.width / 2, box.y + 6);

  // then
  await expect(strip(page)).toBeHidden();
});

test("zoomed in, the picture is carried about by hand", async ({ page }) => {
  // given
  const canvas = await open(page);
  const box = (await canvas.boundingBox())!;
  const cx = box.x + box.width / 2;
  const cy = box.y + box.height / 2;
  await page.mouse.move(cx, cy);
  // Three steps push a sixth of the picture out of the frame on every side: room enough for the drag.
  for (let click = 0; click < 3; click++) await page.mouse.wheel(0, -120);
  const before = await still(page, canvas);

  // when
  await page.mouse.down();
  await page.mouse.move(cx - 168, cy, { steps: 4 });
  await page.mouse.up();

  // then
  await expect
    .poll(async () => differingPixels(await canvas.screenshot(), before, page))
    .toBeGreaterThan(SAME);
});

test("a term echoes across the bands and settles on the reduced-motion picture", async ({
  page,
  browser,
}) => {
  test.slow();

  // given
  const type = (on: Page) =>
    on.getByRole("searchbox", { name: "Find on the map" }).fill("kafka");
  const calm = await browser.newPage({
    reducedMotion: "reduce",
    viewport: VIEWPORT,
  });
  await stubbedMap({ page: calm });
  const calmCanvas = await open(calm);
  await type(calm);
  await expect(calm.getByText("Who knows kafka")).toBeVisible();
  const reduced = await still(calm, calmCanvas);
  await calm.close();

  await page.clock.install();
  const canvas = await open(page);
  // The answer stands beside the drawing and narrows it, so the picture before is taken with one there already.
  const before = await canvas.screenshot();
  const widthOf = () => canvas.evaluate((drawn) => drawn.clientWidth);
  const wide = await widthOf();

  // when
  // A software-rendered screenshot takes longer than an echo's opening, so the clock is held still for the shot.
  await page.clock.pauseAt(await page.evaluate(() => Date.now() + 1000));
  await type(page);
  // Making room rebuilds the picture, which ends an echo; only a held clock lets the answer come before it.
  await expect.poll(widthOf).toBeLessThan(wide);
  await page.clock.runFor(MID_ECHO_MS);
  const during = await canvas.screenshot();
  await page.clock.resume();

  // then
  await expect
    .poll(
      async () => differingPixels(await canvas.screenshot(), reduced, page),
      { timeout: SETTLE_TIMEOUT_MS },
    )
    .toBeLessThan(SAME);
  expect(before.equals(during)).toBe(false);
  expect(await differingPixels(during, reduced, page)).toBeGreaterThan(SAME);
});

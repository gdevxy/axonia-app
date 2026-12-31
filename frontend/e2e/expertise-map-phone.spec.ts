import type { Locator, Page } from "@playwright/test";
import { expect, test } from "@playwright/test";

import { FIRST_MARK, SLUG, stubbedMap } from "./expertise-map-data";
import { overflowing } from "./overflow";

// A phone, emulated as one: a desktop window stops near 500px, and touch-action only means anything to real touch.
test.use({
  viewport: { width: 412, height: 892 },
  isMobile: true,
  hasTouch: true,
  contextOptions: { reducedMotion: "reduce" },
});

type Fingers = { x: number; y: number }[];

/**
 * Real touch input, the fingers moved in small steps from one frame to the next. Playwright's touchscreen only
 * taps, and a pinch or a swipe has to reach the browser's own gesture handling for `touch-action` to mean anything.
 */
async function touch(page: Page, frames: Fingers[]) {
  const cdp = await page.context().newCDPSession(page);
  const send = (
    type: "touchStart" | "touchMove" | "touchEnd",
    touchPoints: Fingers,
  ) => cdp.send("Input.dispatchTouchEvent", { type, touchPoints });
  await send("touchStart", frames[0]);
  for (let frame = 1; frame < frames.length; frame++) {
    const [from, to] = [frames[frame - 1], frames[frame]];
    for (let step = 1; step <= 8; step++) {
      await send(
        "touchMove",
        to.map((end, finger) => ({
          x: from[finger].x + ((end.x - from[finger].x) * step) / 8,
          y: from[finger].y + ((end.y - from[finger].y) * step) / 8,
        })),
      );
    }
  }
  await send("touchEnd", []);
}

const MAP = `/communities/${SLUG}/expertise?view=map`;
const picture = (page: Page) => page.getByTestId("map-picture");
const knot = (page: Page, tag: string) =>
  page.getByRole("button", { name: `${tag}, 4 people, takes questions` });
const scrolled = (page: Page) =>
  page.locator("main").evaluate((main) => main.scrollTop);

async function middleOf(element: Locator) {
  const box = (await element.boundingBox())!;
  return { x: box.x + box.width / 2, y: box.y + box.height / 2 };
}

/** The picture held where a thumb has it: all of it between the bar above and the tabs below. */
async function open(page: Page, reading: "Ball" | "Flat" | "Over time") {
  await page.goto(MAP);
  await page.getByRole("radio", { name: reading }).click();
  await expect(picture(page).locator("canvas")).toBeVisible();
  await picture(page).evaluate((element) =>
    element.scrollIntoView({ block: "center" }),
  );
}

const spreadOf = async (page: Page) => {
  const [a, b] = [
    await middleOf(knot(page, "kafka")),
    await middleOf(knot(page, "scaling")),
  ];
  return Math.hypot(a.x - b.x, a.y - b.y);
};

test.beforeEach(stubbedMap);

test("a tap picks a tag, and what it is comes into sight under the picture", async ({
  page,
}) => {
  // given
  await open(page, "Flat");
  const { x, y } = await middleOf(knot(page, "rust"));

  // when
  await page.touchscreen.tap(x, y);

  // then
  const panel = page.getByRole("complementary", { name: "Picked on the map" });
  await expect(
    panel.getByRole("heading", { name: "rust", exact: true }),
  ).toBeInViewport({ ratio: 1 });
  expect((await panel.boundingBox())!.y).toBeGreaterThan(
    (await picture(page).boundingBox())!.y,
  );
  expect(await overflowing(page)).toEqual([]);
});

test("a tap on the picture over time opens the mark under it", async ({
  page,
}) => {
  // given
  await open(page, "Over time");
  const { x, y } = await middleOf(
    page.getByRole("button", { name: FIRST_MARK }).first(),
  );

  // when
  await page.touchscreen.tap(x, y);

  // then
  const strip = page.getByTestId("contribution-strip");
  await expect(strip.getByText("Ada Lovelace")).toBeVisible();
});

/** A picture with nowhere to go hands a vertical swipe back to the page, or half a phone screen scrolls nothing. */
for (const reading of ["Ball", "Flat"] as const) {
  test(`a swipe up over ${reading} at rest scrolls the page`, async ({
    page,
  }) => {
    // given
    await open(page, reading);
    await page.locator("main").evaluate((main) => main.scrollBy(0, -120));
    const before = await scrolled(page);
    const { x, y } = await middleOf(picture(page));

    // when
    await touch(page, [[{ x, y: y + 80 }], [{ x, y: y - 80 }]]);

    // then
    await expect.poll(() => scrolled(page)).toBeGreaterThan(before);
  });
}

test("a finger drawn across turns the ball", async ({ page }) => {
  // given
  await open(page, "Ball");
  const before = await middleOf(knot(page, "postgres"));
  const { x, y } = await middleOf(picture(page));

  // when
  await touch(page, [[{ x: x - 60, y }], [{ x: x + 60, y }]]);

  // then
  await expect
    .poll(async () =>
      Math.abs((await middleOf(knot(page, "postgres"))).x - before.x),
    )
    .toBeGreaterThan(20);
});

/** The fingers drift upwards as real ones do, so a browser that scrolled on their midpoint would cancel the pinch. */
test("a pinch zooms the picture rather than scrolling the page", async ({
  page,
}) => {
  // given
  await open(page, "Flat");
  const at = await scrolled(page);
  const before = await spreadOf(page);
  const { x, y } = await middleOf(picture(page));

  // when
  await touch(page, [
    [
      { x: x - 20, y },
      { x: x + 20, y },
    ],
    [
      { x: x - 70, y: y - 25 },
      { x: x + 70, y: y - 15 },
    ],
    [
      { x: x - 130, y: y - 50 },
      { x: x + 130, y: y - 30 },
    ],
  ]);

  // then
  await expect.poll(() => spreadOf(page)).toBeGreaterThan(before * 1.5);
  expect(await scrolled(page)).toBe(at);
});

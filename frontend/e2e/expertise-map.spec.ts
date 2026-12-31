import type { Locator, Page } from "@playwright/test";
import { expect, test } from "@playwright/test";

import { SLUG, stubbedMap, unstubbed } from "./expertise-map-data";
import { overflowing } from "./overflow";
import { paintedColours } from "./painted-colours";
import { graphicsCard } from "./quiet-nerve";

const MAP = `/communities/${SLUG}/expertise?view=map`;

const picture = (page: Page) => page.getByTestId("map-picture");
const panel = (page: Page) =>
  page.getByRole("complementary", { name: "Picked on the map" });
const knot = (page: Page, tag: string) =>
  page
    .getByRole("list", { name: "Subjects and tags on the map" })
    .getByRole("button", { name: `${tag}, 4 people, takes questions` });

async function middleOf(element: Locator) {
  const box = (await element.boundingBox())!;
  return { x: box.x + box.width / 2, y: box.y + box.height / 2 };
}

test.beforeEach(stubbedMap);

test("the ball is drawn, turns on its own, and lets a knot be picked while it does", async ({
  page,
}) => {
  // given
  const errors: string[] = [];
  page.on("pageerror", (e) => errors.push(e.message));

  await graphicsCard(page);

  // when
  await page.goto(MAP);

  // then
  await expect
    .poll(
      async () =>
        paintedColours(
          await picture(page).locator("canvas").screenshot(),
          page,
        ),
      { timeout: 15_000 },
    )
    .toBeGreaterThan(1);
  const kafka = knot(page, "kafka");
  const before = await middleOf(kafka);
  await expect
    .poll(async () => (await middleOf(kafka)).x)
    .not.toBeCloseTo(before.x, 0);

  // when
  const { x, y } = await middleOf(kafka);
  await page.mouse.click(x, y);

  // then
  await expect(
    panel(page).getByRole("heading", { name: "kafka", exact: true }),
  ).toBeVisible();
  await expect(panel(page).getByText("Barbara Liskov")).toBeVisible();
  expect([...unstubbed]).toEqual([]);
  expect(errors).toEqual([]);
});

test.describe("where nothing moves on its own", () => {
  test.use({ contextOptions: { reducedMotion: "reduce" } });

  test("a drag turns the ball and picks nothing, and the empty picture puts a pick away", async ({
    page,
  }) => {
    // given
    await page.goto(MAP);
    const kafka = knot(page, "kafka");
    await kafka.focus();
    await kafka.press("Enter");
    await expect(panel(page)).toBeVisible();
    const from = await middleOf(kafka);

    // when
    await page.mouse.move(from.x, from.y);
    await page.mouse.down();
    await page.mouse.move(from.x + 60, from.y, { steps: 6 });
    await page.mouse.up();

    // then
    await expect(panel(page)).toBeVisible();
    await expect
      .poll(async () => Math.abs((await middleOf(kafka)).x - from.x))
      .toBeGreaterThan(20);

    // when
    const box = (await picture(page).boundingBox())!;
    await page.mouse.click(box.x + 6, box.y + 6);

    // then
    await expect(panel(page)).toBeHidden();
  });

  test("no name on the picture runs into another, on the ball or flat", async ({
    page,
  }) => {
    await page.goto(MAP);
    for (const reading of ["Ball", "Flat"]) {
      // when
      await page.getByRole("radio", { name: reading }).click();

      // then
      const names = page.locator(
        '[data-testid="map-label"][data-shown="true"]',
      );
      await expect(names.first()).toBeVisible();
      const boxes = await names.evaluateAll((nodes) =>
        nodes.map((node) => node.getBoundingClientRect()),
      );
      expect(boxes.length).toBeGreaterThan(3);
      const touching = boxes.flatMap((box, index) =>
        boxes
          .slice(index + 1)
          .filter(
            (other) =>
              box.left < other.right &&
              box.right > other.left &&
              box.top < other.bottom &&
              box.bottom > other.top,
          ),
      );
      expect(touching).toEqual([]);
    }
  });

  test("the wheel zooms the picture, and the page stays where it is", async ({
    page,
  }) => {
    // given
    await page.goto(MAP);
    await page.getByRole("radio", { name: "Flat" }).click();
    const spread = async () =>
      Math.abs(
        (await middleOf(knot(page, "kafka"))).x -
          (await middleOf(knot(page, "scaling"))).x,
      );
    const before = await spread();
    const { x, y } = await middleOf(picture(page));

    // when
    await page.mouse.move(x, y);
    await page.mouse.wheel(0, -120);

    // then
    await expect.poll(spread).toBeGreaterThan(before);
    expect(await page.locator("main").evaluate((main) => main.scrollTop)).toBe(
      0,
    );
  });

  test("a term lights the tags it names, and a pick answers it", async ({
    page,
  }) => {
    // given
    await page.goto(MAP);
    const strength = (tag: string) =>
      knot(page, tag).evaluate((element) => Number(element.style.opacity));

    // when
    await page.getByRole("searchbox", { name: "Find on the map" }).fill("rust");

    // then
    await expect(panel(page).getByText("Who knows rust")).toBeVisible();
    await expect(page.getByRole("status").getByText("1 tag")).toBeVisible();
    await expect.poll(() => strength("kafka")).toBeLessThan(0.35);
  });
});

for (const width of [1440, 768, 412]) {
  test(`typing a term moves neither the box nor the drawing at ${width}px`, async ({
    page,
  }) => {
    // given
    await page.setViewportSize({ width, height: 900 });
    await page.goto(MAP);
    const box = page.getByRole("searchbox", { name: "Find on the map" });
    const places = async () => [
      await box.boundingBox(),
      await picture(page).boundingBox(),
    ];
    await expect(picture(page)).toBeVisible();
    const before = await places();

    for (const [term, answer] of [
      ["zzzz", "No matches"],
      ["e", /tags, /],
      ["kafka", "1 tag"],
    ] as const) {
      // when
      await box.fill(term);

      // then
      await expect(page.getByRole("status").getByText(answer)).toBeVisible();
      expect(await places()).toEqual(before);
    }
    expect(await overflowing(page)).toEqual([]);
  });
}

test("where no graphics card draws, every knot is still there to pick", async ({
  page,
}) => {
  // given
  await page.addInitScript(() => {
    HTMLCanvasElement.prototype.getContext = () => null;
  });
  await page.goto(MAP);
  await page.getByRole("radio", { name: "Flat" }).click();

  // when
  await knot(page, "graphql").focus();
  await page.keyboard.press("Enter");

  // then
  await expect(picture(page).locator("canvas")).toHaveCount(0);
  await expect(
    panel(page).getByRole("button", { name: "See who knows graphql" }),
  ).toBeVisible();
});

/** A literal in three.js's own WebGL renderer, which survives minification because it is a string. */
const THREE_JS = "Error creating WebGL context";

test("only the picture over time fetches three.js", async ({
  page,
  request,
}) => {
  // given
  const scripts = new Set<string>();
  page.on("response", (response) => {
    if (response.request().resourceType() === "script")
      scripts.add(response.url());
  });
  const carrying = async (urls: string[]) => {
    const bodies = await Promise.all(
      urls.map(async (url) => (await request.get(url)).text()),
    );
    return urls.filter((_, index) => bodies[index].includes(THREE_JS));
  };

  // when
  await page.goto(MAP);
  await expect(picture(page).locator("canvas")).toBeVisible();
  const before = [...scripts];
  await page.getByRole("radio", { name: "Over time" }).click();
  await expect(picture(page).locator("canvas")).toBeVisible();

  // then
  expect(before.length).toBeGreaterThan(0);
  expect(await carrying(before)).toEqual([]);
  const added = [...scripts].filter((url) => !before.includes(url));
  expect(await carrying(added)).not.toEqual([]);
});

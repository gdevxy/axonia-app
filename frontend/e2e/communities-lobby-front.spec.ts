import type { Page } from "@playwright/test";
import { expect, test } from "@playwright/test";

import { front, rhythm, strandNames, visitLobby } from "./lobby-visit";
import { quietNerve } from "./quiet-nerve";

const LONG =
  "The regional circle of backend and platform engineers who look after payments, search and ordering now";
const WORD = "Softwarearchitekturgemeinschaftsvorstand";
const longNames = [
  { ...rhythm[0], name: LONG },
  { ...rhythm[1], name: WORD },
];

/** The box of each name on its strand, once the strands have left each other. */
async function nameBoxes(page: Page) {
  const list = strandNames(page).getByRole("list");
  await expect(list).toHaveCSS("opacity", "1");
  return strandNames(page)
    .getByRole("link")
    .evaluateAll((links) =>
      links.map((link) => {
        const { left, right, height } = link.getBoundingClientRect();
        const sessions = link.lastElementChild?.getBoundingClientRect();
        return { left, right, height, sessionsEnd: sessions?.right ?? 0 };
      }),
    );
}

async function expectNamesToFit(page: Page, width: number) {
  const boxes = await nameBoxes(page);
  expect(new Set(boxes.map(({ left }) => Math.round(left))).size).toBe(1);
  for (const { right, height, sessionsEnd } of boxes) {
    expect(right).toBeLessThanOrEqual(width);
    expect(sessionsEnd).toBeLessThanOrEqual(right);
    expect(height).toBeLessThanOrEqual(48);
  }
}

/** The lines the title is set in. */
const titleLines = (page: Page) =>
  front(page).evaluate((title) => {
    const lines = new Map<number, string>();
    for (const span of title.querySelectorAll("span")) {
      const top = Math.round(span.getBoundingClientRect().top);
      if (span.getClientRects().length !== 1) throw new Error("a broken part");
      lines.set(top, `${lines.get(top) ?? ""} ${span.textContent}`.trim());
    }
    return [...lines.values()];
  });

test.beforeEach(({ page }) => quietNerve(page));

test.describe("at a desk", () => {
  test.use({ viewport: { width: 1440, height: 900 } });
  test("the front adds up the sessions held and links each strand to its community", async ({
    page,
  }) => {
    // given
    await visitLobby(page);

    // when
    await strandNames(page).getByRole("link", { name: "Kafka Circle" }).click();

    // then
    await expect(page).toHaveURL("/communities/kafka-circle");
  });

  test("the names stay links to follow when the picture cannot start", async ({
    page,
  }) => {
    // given
    await page.route(/nerve-renderer/, (route) => route.abort());
    await visitLobby(page);

    // when
    await strandNames(page).getByRole("link", { name: "Kafka Circle" }).click();

    // then
    await expect(page).toHaveURL("/communities/kafka-circle");
  });

  test("long names keep one left edge and end inside the window", async ({
    page,
  }) => {
    // when
    await visitLobby(page, longNames);

    // then
    await expectNamesToFit(page, 1440);
    await expect(
      strandNames(page).getByRole("link", { name: `${LONG} 5 sessions` }),
    ).toBeVisible();
    await expect(strandNames(page).getByTitle(LONG)).toBeVisible();
  });

  test("the front and the shelves stand in line with the bar", async ({
    page,
  }) => {
    // when
    await visitLobby(page);

    // then
    expect((await front(page).boundingBox())?.x).toBe(32);
    const shelf = page.getByRole("heading", { name: "Joined" });
    expect((await shelf.boundingBox())?.x).toBe(32);
  });
});

test.describe("on a phone", () => {
  test.use({
    viewport: { width: 412, height: 892 },
    isMobile: true,
    hasTouch: true,
  });

  test("the names of the strands stand clear of the words and the tools", async ({
    page,
  }) => {
    // given
    await visitLobby(page);
    const names = strandNames(page).getByRole("link");
    await expect(names).toHaveCount(2);

    // when
    const tops = () =>
      names.evaluateAll((links) =>
        links.map((link) => link.getBoundingClientRect().top),
      );
    const heading = await front(page).boundingBox();
    const search = await page
      .getByRole("searchbox", { name: "Search communities" })
      .boundingBox();

    // then
    await expect
      .poll(async () => Math.min(...(await tops())))
      .toBeGreaterThan((heading?.y ?? 0) + (heading?.height ?? 0));
    expect(Math.max(...(await tops())) + 44).toBeLessThan(search?.y ?? 0);
  });

  test("long names end inside the window, and the title breaks after a comma", async ({
    page,
  }) => {
    // when
    await visitLobby(page, longNames);

    // then
    await expectNamesToFit(page, 412);
    expect(await titleLines(page)).toEqual([
      "12 sessions held,",
      "2 communities,",
      "one memory",
    ]);
  });
});

for (const viewport of [
  { width: 1440, height: 900 },
  { width: 1280, height: 720 },
  { width: 412, height: 860 },
]) {
  test(`the first cards show at the foot of a ${viewport.width} by ${viewport.height} window, and one press leads to them`, async ({
    page,
  }) => {
    // given
    await page.setViewportSize(viewport);
    await visitLobby(page);
    const card = page.locator("#communities article").first();
    const heading = page.getByRole("heading", { name: "Joined" });
    const button = page.getByRole("button", { name: "More communities" });
    const top = async (of: typeof card) =>
      (await of.boundingBox())?.y ?? Infinity;
    const tabs = await page.getByTestId("global-tabs").boundingBox();
    const floor = tabs?.y ?? viewport.height;

    // then
    await expect.poll(() => top(card)).toBeLessThanOrEqual(floor - 40);
    await expect(button).toBeInViewport({ ratio: 1 });

    // when
    await button.click();

    // then
    await expect.poll(() => top(heading)).toBeLessThan(140);
    await expect(button).toBeHidden();
  });
}

const crowd = Array.from({ length: 20 }, (_, i) => ({
  communityId: 100 + i,
  slug: `circle-${i}`,
  name: `Circle ${i}`,
  months: [{ month: "2026-05", sessions: 20 - i }],
}));

for (const viewport of [
  { width: 1920, height: 960 },
  { width: 1440, height: 800 },
  { width: 1280, height: 720 },
  { width: 412, height: 860 },
]) {
  test(`with twenty communities the names keep apart and above the shelves at ${viewport.width} by ${viewport.height}`, async ({
    page,
  }) => {
    // given
    await page.setViewportSize(viewport);
    await visitLobby(
      page,
      crowd,
      "210 sessions held, 20 communities, one memory",
    );
    await expect(strandNames(page).getByRole("list")).toHaveCSS("opacity", "1");

    // when
    const boxes = await strandNames(page)
      .getByRole("link")
      .evaluateAll((links) =>
        links
          .map((link) => link.getBoundingClientRect())
          .map(({ top, bottom }) => ({ top, bottom }))
          .sort((a, b) => a.top - b.top),
      );
    const shelf = await page
      .getByRole("heading", { name: "Joined" })
      .boundingBox();

    // then
    expect(boxes.length).toBeGreaterThanOrEqual(4);
    boxes.slice(1).forEach(({ top }, i) => {
      expect(top).toBeGreaterThanOrEqual((boxes.at(i)?.bottom ?? 0) - 1);
    });
    expect(boxes.at(-1)?.bottom).toBeLessThan(shelf?.y ?? 0);
  });
}

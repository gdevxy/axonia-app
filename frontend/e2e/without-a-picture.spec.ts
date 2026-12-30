import type { Page } from "@playwright/test";
import { expect, test } from "@playwright/test";

import { community, shellOfCommunity, SLUG, stubReads } from "./community-home";
import { overflowing } from "./overflow";
import { quietNerve } from "./quiet-nerve";

const HOME = `/communities/${SLUG}`;
const AT = "2026-05-12T10:00:00Z";
const strands = {
  named: true,
  strands: [
    { key: "tag:kafka", name: "Kafka", talks: 2, lastAt: AT },
    { key: "tag:testing", name: "Testing", talks: 1, lastAt: AT },
  ],
  matching: { subjects: [["kafka"], ["testing"]], aliases: {} },
  sessions: [
    {
      id: 7,
      title: "Events in practice",
      at: AT,
      seriesTimeZone: null,
      state: "HELD",
      talks: [
        { strand: 0, count: 2 },
        { strand: 1, count: 1 },
      ],
    },
  ],
};

const visit = async (page: Page, path: string) => {
  await stubReads(page, {
    ...shellOfCommunity,
    [`/axonia/communities/${SLUG}/strands`]: strands,
  });
  await page.goto(path);
};

const stage = (page: Page) =>
  page.getByRole("region", { name: "Sessions through time" });

/** How far down the window an element starts. */
const topOf = async (element: ReturnType<Page["getByText"]>) => {
  await expect(element).toBeVisible();
  return (await element.boundingBox())!.y;
};

for (const [device, viewport] of [
  ["a phone", { width: 412, height: 860 }],
  ["a desk", { width: 1440, height: 900 }],
] as const) {
  test.describe(`on ${device}, where no graphics card draws`, () => {
    test.use({ viewport });

    test("a guild's home starts with its name", async ({ page }) => {
      // when
      await visit(page, HOME);

      // then
      const name = stage(page).getByText(community.name, { exact: true });
      expect(await topOf(name)).toBeLessThan(viewport.width < 768 ? 150 : 260);
      await expect(page.getByTestId("still-nerve")).toBeAttached();
      expect(await overflowing(page)).toEqual([]);
    });

    test("a subject's talks follow its name", async ({ page }) => {
      // when
      await visit(page, `${HOME}/expertise/subjects/tag:kafka`);

      // then
      const title = page.getByRole("heading", { level: 1, name: "Kafka" });
      const below = page.locator("article > div").nth(1);
      await expect(title).toBeVisible();
      expect(
        (await below.boundingBox())!.y - (await topOf(title)),
      ).toBeLessThan(190);
    });

    test("a page outside every guild starts high enough to read", async ({
      page,
    }) => {
      // when
      await visit(page, "/nowhere/at/all");

      // then
      const title = page.getByRole("heading", { name: "Page not found" });
      expect(await topOf(title)).toBeLessThan(viewport.height / 2);
    });
  });
}

test("a lost picture is drawn again once, and then the names stand as a list", async ({
  page,
}) => {
  // given
  await quietNerve(page);
  await page.addInitScript(() => {
    const element = HTMLCanvasElement.prototype;
    element.getContext = new Proxy(Reflect.get(element, "getContext"), {
      apply: (get, canvas: HTMLCanvasElement, args) => {
        const gl: unknown = Reflect.apply(get, canvas, args);
        if (
          canvas.dataset.testid === "nerve" &&
          gl instanceof WebGL2RenderingContext
        ) {
          const loss = gl.getExtension("WEBGL_lose_context");
          if (loss !== null) Object.assign(window, { nerveLoss: loss });
        }
        return gl;
      },
    });
  });
  await visit(page, `${HOME}/expertise`);
  const nerve = page.getByTestId("nerve");
  const context = (does: "lost" | "given back") =>
    page.evaluate((what) => {
      const { nerveLoss } = window as unknown as {
        nerveLoss: WEBGL_lose_context;
      };
      if (what === "lost") nerveLoss.loseContext();
      else nerveLoss.restoreContext();
    }, does);
  await expect(nerve).toHaveAttribute("data-visible", "true");

  // when
  await context("lost");
  await expect(nerve).toHaveAttribute("data-visible", "false");
  await context("given back");

  // then
  await expect(nerve).toHaveAttribute("data-visible", "true");
  await expect(page.getByTestId("still-nerve")).toHaveCount(0);

  // when
  await context("lost");

  // then
  await expect(page.getByTestId("still-nerve")).toBeAttached();
  await expect(nerve).toHaveAttribute("data-visible", "false");
  await expect(
    page.getByText(/^Each subject with its number of talks/),
  ).toBeVisible();
  const list = page.getByRole("list", { name: "Subjects" });
  const [first, whole] = await Promise.all([
    list.getByRole("listitem").first().boundingBox(),
    list.boundingBox(),
  ]);
  expect(first).toMatchObject({ x: whole!.x, y: whole!.y });
});

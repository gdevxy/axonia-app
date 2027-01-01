import type { Page } from "@playwright/test";
import { expect, test } from "@playwright/test";

import { quietNerve } from "../quiet-nerve";
import { anonymous } from "../session";

// The public marketing front door, which only renders for a caller with no session:
// an authenticated one is redirected straight past it by KindLanding. `anonymous`
// is what makes that state reachable - it answers the one call the app makes to find
// out, /auth/refresh, the way the edge answers it once the sealed cookie is gone.
test("an anonymous visitor sees the marketing landing page", async ({
  page,
}) => {
  // given
  await anonymous(page);

  // when
  await page.goto("/");
  // then
  await expect(
    page.getByRole("heading", { name: /what a guild learns stays alive/i }),
  ).toBeVisible();
  await expect(
    page.getByRole("button", { name: /start a guild/i }).first(),
  ).toBeVisible();
});

const WORDS = "main section[data-chapter] :is(h1, h2, p):not(.fixed *)";
const LABELS = "[data-gathering] li, [data-reached='true']";

/** Labels on the picture that lie on a line of text or stick out of the window, as a person sees them. */
function misplacedLabels(page: Page): Promise<string[]> {
  return page.evaluate(
    ([wordsAt, labelsAt]) => {
      const shown = (element: Element | null): number =>
        element === null
          ? 1
          : Number(getComputedStyle(element).opacity) *
            shown(element.parentElement);
      const seen = (selector: string) =>
        [...document.querySelectorAll(selector)].filter(
          (element) => shown(element) > 0.2,
        );
      const lines = seen(wordsAt).flatMap((element) => {
        const range = document.createRange();
        range.selectNodeContents(element);
        return [...range.getClientRects()];
      });
      return seen(labelsAt)
        .filter((label) => {
          const box = label.getBoundingClientRect();
          const outside = box.left < 0 || box.right > window.innerWidth;
          return (
            outside ||
            lines.some(
              (line) =>
                box.left < line.right &&
                line.left < box.right &&
                box.top < line.bottom &&
                line.top < box.bottom,
            )
          );
        })
        .map((label) => label.textContent);
    },
    [WORDS, LABELS] as const,
  );
}

/** Words of a scrap that stick out of its pill, and pills that stick out of the panel or window. */
function spilledScraps(page: Page): Promise<string[]> {
  return page.evaluate(() => {
    const within = (inner: DOMRect, outer: DOMRect) =>
      inner.left >= outer.left && inner.right <= outer.right;
    const view = new DOMRect(0, 0, window.innerWidth, window.innerHeight);
    return [...document.querySelectorAll("[data-gathering] li")]
      .filter((scrap) => {
        const pill = scrap.firstElementChild;
        const panel = scrap.closest("ul")?.previousElementSibling;
        if (!pill || !panel) return true;
        const box = pill.getBoundingClientRect();
        const room = panel.getBoundingClientRect();
        const words = document.createRange();
        words.selectNodeContents(pill);
        return !(
          within(words.getBoundingClientRect(), box) &&
          within(box, room) &&
          within(room, view)
        );
      })
      .map((scrap) => scrap.textContent);
  });
}

for (const width of [360, 412, 768, 1024]) {
  test(`every scrap, once gathered, keeps its words in a window of ${width}`, async ({
    page,
  }) => {
    // given
    await page.setViewportSize({ width, height: 860 });
    await quietNerve(page);
    await anonymous(page);
    await page.goto("/");
    const kept = page.getByText("a talk in January", { exact: true });
    await expect(kept).toBeAttached();

    // when
    await page.evaluate(() => {
      const session = document.querySelector("[data-chapter=session]");
      const { top = 0, height = 0 } = session?.getBoundingClientRect() ?? {};
      window.scrollTo(0, top + (height - window.innerHeight) * 0.7);
    });

    // then
    await expect(kept).toBeVisible();
    await expect.poll(() => spilledScraps(page)).toEqual([]);
  });
}

for (const [width, height] of [
  [360, 740],
  [1024, 768],
] as const) {
  test(`no label of the story touches its words in a window of ${width}`, async ({
    page,
  }) => {
    // given
    await page.setViewportSize({ width, height });
    await quietNerve(page);
    await anonymous(page);
    await page.goto("/");
    const first = page.getByText("in a chat", { exact: true });
    await expect(first).toBeAttached();
    const end = await page.evaluate(() => {
      const facts = document.querySelector("[data-chapter=facts]");
      return facts?.getBoundingClientRect().top ?? 0;
    });

    for (let step = 0; step <= 20; step += 1) {
      // when
      await page.evaluate((y) => window.scrollTo(0, y), (end * step) / 20);

      // then
      await expect.poll(() => misplacedLabels(page)).toEqual([]);
    }
  });
}

import type { Locator } from "@playwright/test";
import { expect, test } from "@playwright/test";

import { atLength, visitLobby } from "./lobby-visit";
import { quietNerve } from "./quiet-nerve";

const edgesOf = (element: Locator) =>
  element.evaluate((node) => {
    const { top, bottom } = node.getBoundingClientRect();
    return { top, bottom };
  });

test.beforeEach(({ page }) => quietNerve(page));

for (const viewport of [
  { width: 360, height: 640 },
  { width: 412, height: 892 },
  { width: 820, height: 1180 },
]) {
  test(`before any session the ring has a room of its own at ${viewport.width} by ${viewport.height}`, async ({
    page,
  }) => {
    // given
    await page.setViewportSize(viewport);

    // when
    await visitLobby(page, [], "No session held yet");

    // then
    const room = await edgesOf(page.getByTestId("ring-room"));
    const words = await edgesOf(page.getByText(/^Coming up in/));
    const search = await edgesOf(
      page.getByRole("searchbox", { name: "Search communities" }),
    );
    expect(room.bottom - room.top).toBeGreaterThanOrEqual(176);
    expect(room.top).toBeGreaterThan(words.bottom);
    expect(room.bottom).toBeLessThan(search.top);
  });
}

/** Where the ring starts at each width: `ring-pose.test.ts` holds it to the same numbers. */
const RING_FROM = { 1024: 472, 1100: 505, 1180: 539, 1280: 582, 1440: 651 };

for (const [width, ringFrom] of Object.entries(RING_FROM)) {
  for (const [who, permissions] of [
    ["a member", []],
    ["an Owner", ["community:create"]],
  ] as const) {
    test(`before any session the words of ${who} end before the ring beside them at ${width}`, async ({
      page,
    }) => {
      // given
      await page.setViewportSize({ width: Number(width), height: 800 });
      await visitLobby(page, [], "No session held yet", {
        permissions: [...permissions],
        next: atLength,
      });

      // when
      const ends = await page
        .getByRole("heading", { name: "No session held yet" })
        .locator("..")
        .evaluate((words) => {
          const range = document.createRange();
          const texts = document.createTreeWalker(words, NodeFilter.SHOW_TEXT);
          const rights: number[] = [];
          while (texts.nextNode()) {
            range.selectNodeContents(texts.currentNode);
            for (const { right } of range.getClientRects()) rights.push(right);
          }
          return rights;
        });

      // then
      expect(Math.max(...ends)).toBeLessThan(ringFrom);
    });
  }
}

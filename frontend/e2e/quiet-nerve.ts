import type { Page } from "@playwright/test";

/** Lets a page find a graphics card where there is none, as on a CI runner, so what moves only with one does. */
export async function graphicsCard(page: Page): Promise<void> {
  await page.addInitScript(() => {
    const context = WebGL2RenderingContext.prototype;
    const UNMASKED_RENDERER = 37446;
    context.getParameter = new Proxy(Reflect.get(context, "getParameter"), {
      apply: (getParameter, gl, [name]: [number]): unknown =>
        name === UNMASKED_RENDERER
          ? "A graphics card"
          : Reflect.apply(getParameter, gl, [name]),
    });
  });
}

/**
 * Gives a page its picture without painting it. The app leaves the picture out where no graphics card draws it: here
 * it finds a card, and moves its labels.
 */
export async function quietNerve(page: Page): Promise<void> {
  await graphicsCard(page);
  await page.addInitScript(() => {
    const context = WebGL2RenderingContext.prototype;
    context.drawArrays = () => {};
    context.drawArraysInstanced = () => {};
    context.drawElements = () => {};
    context.drawElementsInstanced = () => {};
  });
}

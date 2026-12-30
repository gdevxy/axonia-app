import type { Page } from "@playwright/test";

/**
 * Gives a page its picture without painting it. The app leaves the picture out where no graphics card draws it, as on
 * a CI runner: here it finds a card, and moves its labels.
 */
export async function quietNerve(page: Page): Promise<void> {
  await page.addInitScript(() => {
    const context = WebGL2RenderingContext.prototype;
    const UNMASKED_RENDERER = 37446;
    context.getParameter = new Proxy(Reflect.get(context, "getParameter"), {
      apply: (getParameter, gl, [name]: [number]): unknown =>
        name === UNMASKED_RENDERER
          ? "A graphics card"
          : Reflect.apply(getParameter, gl, [name]),
    });
    context.drawArrays = () => {};
    context.drawArraysInstanced = () => {};
    context.drawElements = () => {};
    context.drawElementsInstanced = () => {};
  });
}

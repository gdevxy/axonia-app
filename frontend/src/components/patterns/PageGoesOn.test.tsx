import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";

import { PageGoesOn } from "@/components/patterns/PageGoesOn";

const BUTTON = "More about Backend Guild";

/** jsdom lays nothing out, so how tall the page and its window are is dictated. */
function renderPage({ page = 2000, window: seen = 800 } = {}) {
  vi.spyOn(HTMLElement.prototype, "scrollHeight", "get").mockReturnValue(page);
  vi.spyOn(HTMLElement.prototype, "clientHeight", "get").mockReturnValue(seen);
  const scrollIntoView = vi.fn();
  HTMLElement.prototype.scrollIntoView = scrollIntoView;
  render(
    <main>
      <PageGoesOn label={BUTTON} first={<p>the first screen</p>}>
        <p>the card</p>
      </PageGoesOn>
    </main>,
  );
  return scrollIntoView;
}

/** Where the hint and what it leads to stand in the window. */
function stand({ hint, next }: Readonly<{ hint: number; next: number }>) {
  vi.spyOn(HTMLElement.prototype, "getBoundingClientRect").mockImplementation(
    function (this: HTMLElement) {
      return new DOMRect(0, this.dataset.way === undefined ? next : hint, 9, 9);
    },
  );
}

function scrollPageTo(top: number) {
  const main = screen.getByRole("main");
  main.scrollTop = top;
  fireEvent.scroll(main);
}

function preferReducedMotion() {
  vi.spyOn(window, "matchMedia").mockImplementation(
    (query) =>
      ({
        matches: query.includes("reduce"),
        addEventListener: () => undefined,
        removeEventListener: () => undefined,
      }) as unknown as MediaQueryList,
  );
}

const button = () => screen.getByRole("button", { name: BUTTON });

afterEach(() => {
  vi.restoreAllMocks();
  Reflect.deleteProperty(HTMLElement.prototype, "scrollIntoView");
});

describe("PageGoesOn", () => {
  it("leads smoothly to what follows and hands it the focus", async () => {
    // given
    const user = userEvent.setup({ delay: null });
    const scrollIntoView = renderPage();

    // when
    await user.click(button());

    // then
    expect(scrollIntoView).toHaveBeenCalledWith({
      block: "start",
      behavior: "smooth",
    });
    expect(document.activeElement).toContainElement(
      screen.getByText("the card"),
    );
  });

  it("goes there at once under reduced motion", async () => {
    // given
    preferReducedMotion();
    const user = userEvent.setup({ delay: null });
    const scrollIntoView = renderPage();

    // when
    await user.click(button());

    // then
    expect(scrollIntoView).toHaveBeenCalledWith({
      block: "start",
      behavior: "instant",
    });
  });

  it("goes away once the page has moved and is back at the top", () => {
    // given
    renderPage();
    expect(button()).not.toHaveClass("invisible");

    // when / then
    scrollPageTo(200);
    expect(button()).toHaveClass("invisible");
    scrollPageTo(0);
    expect(button()).not.toHaveClass("invisible");
  });

  it("stays away from a page that has nothing more below", () => {
    // when
    renderPage({ page: 800 });

    // then
    expect(button()).toHaveClass("invisible");
  });

  it("stays away outside a page that scrolls", () => {
    // when
    render(
      <PageGoesOn label={BUTTON} first={<p>the first screen</p>}>
        <p>the card</p>
      </PageGoesOn>,
    );

    // then
    expect(button()).toHaveClass("invisible");
  });

  it("stands on a ground of its own while what follows lies below the window", () => {
    // given
    stand({ hint: 600, next: 900 });

    // when
    renderPage();

    // then
    expect(button().closest("[data-way]")).toHaveAttribute(
      "data-way",
      "waiting",
    );
  });

  it("needs no ground once it stands on the edge of what follows", () => {
    // given
    stand({ hint: 600, next: 609 });

    // when
    renderPage();

    // then
    expect(button().closest("[data-way]")).toHaveAttribute("data-way", "there");
  });
});

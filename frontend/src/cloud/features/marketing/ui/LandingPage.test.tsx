import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { poseFor, viewProjection } from "@/components/nerve/camera";
import { weave } from "@/components/nerve/nerve-data";
import { NerveStore } from "@/components/nerve/nerve-store";
import { COLUMN_STEP } from "@/components/nerve/shaders";
import { NerveContext } from "@/components/nerve/use-nerve";
import { hasFastWebGl2 } from "@/lib/webgl-support";
import { prefersReducedMotion, restoreMotion } from "@/test/motion";

import { MarketingActionsProvider } from "../marketing-actions";
import { STORY } from "../story/story-data";
import { FULL_YEAR } from "../story/story-frame";
import { LandingPage } from "./LandingPage";

vi.mock("@/lib/webgl-support", () => ({ hasFastWebGl2: vi.fn(() => true) }));
vi.mock("@/components/patterns/ThemeToggle", () => ({
  ThemeToggle: () => <button type="button">theme</button>,
}));

const startFree = vi.fn();
const signIn = vi.fn();

function renderPage(store = new NerveStore()) {
  render(
    <NerveContext value={store}>
      <MarketingActionsProvider actions={{ startFree, signIn }}>
        <LandingPage />
      </MarketingActionsProvider>
    </NerveContext>,
  );
  return store;
}

/** Lays the chapters out as if the reader had scrolled so far that `name` fills the window. */
function readTo(name: string) {
  const chapters = Array.from(
    document.querySelectorAll<HTMLElement>("[data-chapter]"),
  );
  const reached = chapters.findIndex(
    (chapter) => chapter.dataset.chapter === name,
  );
  for (const [index, chapter] of chapters.entries()) {
    const top = (index - reached) * 2000 - 600;
    vi.spyOn(chapter, "getBoundingClientRect").mockReturnValue(
      new DOMRect(0, top, 1000, 2000),
    );
  }
  fireEvent.scroll(window);
}

const HEADINGS = [
  "What a guild learns stays alive",
  "Thursday was brilliant. By Monday it is gone",
  "A session pulls the threads together",
  "Every subject keeps its thread",
  "After a year, a guild sees what it is made of",
  "Less to organize, more to share",
  "Three ways to run a guild",
  "Assistants are members too",
  "The next session is a good first one",
];

describe("LandingPage", () => {
  beforeEach(() => {
    vi.mocked(hasFastWebGl2).mockReturnValue(true);
  });

  afterEach(() => {
    restoreMotion();
    vi.restoreAllMocks();
  });

  it("tells the whole story in real headings, with one title", () => {
    // when
    renderPage();

    // then
    expect(
      screen.getAllByRole("heading").map((heading) => heading.textContent),
    ).toEqual(HEADINGS);
    expect(screen.getAllByRole("heading", { level: 1 })).toHaveLength(1);
    expect(document.title).toBe("axonia · what a guild learns stays alive");
  });

  it("says that it is free, for one company, on own servers too and open to assistants", () => {
    // when
    renderPage();

    // then
    expect(
      screen.getByText(/^Free\. A Google or GitHub account/),
    ).toBeVisible();
    expect(screen.getByText(/Private to one company/)).toBeVisible();
    expect(screen.getByText(/inside a company network/)).toBeVisible();
    expect(screen.getByText(/speaks MCP/)).toBeVisible();
  });

  it("offers to start, and to read on without an account", () => {
    // given
    renderPage();
    const [first] = screen.getAllByRole("button", { name: "Start a guild" });

    // when
    if (first !== undefined) fireEvent.click(first);

    // then
    expect(startFree).toHaveBeenCalledOnce();
    const readOn = screen.getByRole("link", { name: "What it does" });
    const target = readOn.getAttribute("href") ?? "";
    expect(document.querySelector(target)).toHaveTextContent(
      "Less to organize, more to share",
    );
  });

  it("has no link that ends at a sign-in form", () => {
    // when
    renderPage();

    // then
    const inside = screen
      .getAllByRole("link")
      .map((link) => link.getAttribute("href"))
      .filter((href) => href?.startsWith("/"));
    expect(inside.length).toBeGreaterThan(0);
    for (const href of inside) expect(href).toMatch(/^\/$|^\/legal\//);
  });

  it("claims no more than axonia does", () => {
    // when
    renderPage();

    // then
    expect(
      screen.getByText(/^Every subject shows who knows it/),
    ).toBeInTheDocument();
    expect(
      screen.getByText(/with no guild data sent back/),
    ).toBeInTheDocument();
    expect(screen.queryByText(/nothing sent back/)).not.toBeInTheDocument();
  });

  it("moves the picture along with the reader", () => {
    // given
    const store = renderPage();
    expect(store.scene()?.view).toEqual({ kind: "ring" });

    // when
    readTo("year");

    // then
    expect(store.scene()?.view).toEqual({ kind: "whole" });
    const bar = screen.getByRole("navigation", { name: "axonia" });
    expect(
      within(bar).getByRole("button", { name: "Start a guild" }),
    ).toBeVisible();
    expect(store.scene()?.steer?.({ width: 1440, height: 900 }).grown).toBe(
      FULL_YEAR,
    );
  });

  it("pins the talks of one subject to its strand as it grows", () => {
    // given
    const store = renderPage();
    readTo("subject");
    const viewport = { width: 1440, height: 900 };
    const woven = weave(STORY, COLUMN_STEP);
    const pose = {
      ...poseFor({ kind: "strand", strand: 4 }, woven, viewport),
      grown: 12 * COLUMN_STEP,
    };
    const matrix = viewProjection(
      [pose.focusX + pose.eyeX, pose.eyeY, pose.eyeZ],
      [pose.focusX, pose.targetY, 0],
      viewport.width / viewport.height,
    );

    // when
    act(() => store.emitFrame({ matrix, pose, viewport }, woven));

    // then
    const talk = (title: string) => screen.getByText(title).closest("li");
    expect(talk("Testing a component library")).toHaveAttribute(
      "data-reached",
      "true",
    );
    expect(talk("Mocking less")).toHaveAttribute("data-reached", "false");
    expect(
      screen.getByText("July", { selector: "[data-reached]" }),
    ).toHaveAttribute("data-reached", "true");
  });

  it.each([
    ["motion is unwanted", () => prefersReducedMotion(true)],
    [
      "nothing can be drawn",
      () => {
        vi.mocked(hasFastWebGl2).mockReturnValue(false);
      },
    ],
  ])("is the same page read from top to bottom when %s", (_, given) => {
    // given
    given();

    // when
    renderPage();

    // then
    expect(
      screen.getAllByRole("heading").map((heading) => heading.textContent),
    ).toEqual(HEADINGS);
    expect(screen.getByText("Mocking less").closest("li")).not.toHaveClass(
      "opacity-0",
    );
    expect(screen.queryByText("in a chat")).not.toBeInTheDocument();
  });
});

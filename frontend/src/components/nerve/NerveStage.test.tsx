import { act, render, screen, waitFor } from "@testing-library/react";
import { useMemo } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { UNBORN } from "@/components/nerve/nerve-data";
import { NerveStage } from "@/components/nerve/NerveStage";
import {
  useDrawable,
  useNerve,
  useNerveStore,
} from "@/components/nerve/use-nerve";
import { hasFastWebGl2 } from "@/lib/webgl-support";
import { prefersReducedMotion, restoreMotion } from "@/test/motion";
import { switchTheme } from "@/test/theme";

const drawn = vi.hoisted(() => ({
  renderers: [] as Array<{
    scene: unknown;
    look: unknown;
    show: ReturnType<typeof vi.fn>;
    dress: ReturnType<typeof vi.fn>;
    allow: ReturnType<typeof vi.fn>;
    stir: ReturnType<typeof vi.fn>;
    point: ReturnType<typeof vi.fn>;
    strike: ReturnType<typeof vi.fn>;
    dispose: ReturnType<typeof vi.fn>;
  }>,
}));

vi.mock("@/lib/webgl-support", () => ({ hasFastWebGl2: vi.fn(() => true) }));
vi.mock("@/components/nerve/nerve-renderer", () => ({
  NerveRenderer: class {
    show = vi.fn();
    dress = vi.fn();
    allow = vi.fn();
    stir = vi.fn();
    resize = vi.fn();
    point = vi.fn();
    strike = vi.fn();
    dispose = vi.fn();
    constructor(
      _canvas: HTMLCanvasElement,
      readonly scene: unknown,
      readonly look: unknown,
    ) {
      drawn.renderers.push(this);
    }
  },
}));

function Page({ wants }: Readonly<{ wants: boolean }>) {
  useNerve(
    useMemo(
      () =>
        wants
          ? { data: UNBORN, view: { kind: "ring" as const }, highlight: null }
          : null,
      [wants],
    ),
  );
  const store = useNerveStore();
  return (
    <>
      <p>page text</p>
      <p>{useDrawable() ? "drawable" : "no picture"}</p>
      <button type="button" onClick={() => store.scrolled(140)}>
        scroll
      </button>
    </>
  );
}

const tree = (wants: boolean) => (
  <NerveStage>
    <Page wants={wants} />
  </NerveStage>
);
const canvas = () => screen.getByTestId("nerve");
const shown = () =>
  waitFor(() => expect(canvas()).toHaveAttribute("data-visible", "true"));
/** Long enough for the frame, the timer and the import the stage waits for. */
const settle = () => act(() => new Promise((done) => setTimeout(done, 60)));

describe("NerveStage", () => {
  beforeEach(() => {
    drawn.renderers.length = 0;
    vi.mocked(hasFastWebGl2).mockReturnValue(true);
  });
  afterEach(() => {
    restoreMotion();
    document.documentElement.className = "";
  });

  it("draws what the page wants, as decoration", async () => {
    // when
    render(tree(true));
    await shown();

    // then
    expect(drawn.renderers).toHaveLength(1);
    expect(drawn.renderers[0]!.scene).toMatchObject({ view: { kind: "ring" } });
    expect(canvas()).toHaveAttribute("aria-hidden", "true");
  });

  it("leaves the page complete without WebGL", async () => {
    // given
    vi.mocked(hasFastWebGl2).mockReturnValue(false);

    // when
    render(tree(true));
    await settle();

    // then
    expect(screen.getByText("page text")).toBeInTheDocument();
    expect(screen.getByText("no picture")).toBeInTheDocument();
    expect(drawn.renderers).toHaveLength(0);
    expect(canvas()).toHaveAttribute("data-visible", "false");
  });

  it("starts no picture while no page wants one", async () => {
    // when
    render(tree(false));
    await settle();

    // then
    expect(drawn.renderers).toHaveLength(0);
    expect(canvas()).toHaveAttribute("data-visible", "false");
  });

  it("rests, and keeps its one canvas, when a page stops wanting it", async () => {
    // given
    const { rerender } = render(tree(true));
    await shown();
    const first = canvas();

    // when
    rerender(tree(false));

    // then
    expect(canvas()).toBe(first);
    expect(first).toHaveAttribute("data-visible", "false");
    expect(drawn.renderers[0]!.allow).toHaveBeenLastCalledWith(false);
    expect(drawn.renderers[0]!.dispose).not.toHaveBeenCalled();
  });

  it("is told that motion is reduced", async () => {
    // given
    prefersReducedMotion(true);

    // when
    render(tree(true));
    await shown();

    // then
    expect(drawn.renderers[0]!.look).toEqual({ dark: false, still: true });
  });

  it("follows the theme without starting over", async () => {
    // given
    render(tree(true));
    await shown();

    // when
    await switchTheme("theme-dark");

    // then
    expect(drawn.renderers).toHaveLength(1);
    expect(drawn.renderers[0]!.dress).toHaveBeenLastCalledWith({
      dark: true,
      still: false,
    });
  });

  it("fades as the page scrolls over it", async () => {
    // given
    render(tree(true));
    await shown();

    // when
    act(() => screen.getByRole("button", { name: "scroll" }).click());

    // then
    expect(canvas().parentElement).toHaveStyle({ opacity: "0.5" });
  });

  it("answers a press on the ground, and leaves controls alone", async () => {
    // given
    render(tree(true));
    await shown();
    const press = (target: Element) => {
      for (const type of ["pointerdown", "pointerup"]) {
        target.dispatchEvent(
          new MouseEvent(type, { bubbles: true, clientX: 0 }),
        );
      }
    };

    // when
    press(screen.getByRole("button", { name: "scroll" }));
    press(screen.getByText("page text").parentElement!);

    // then
    expect(drawn.renderers[0]!.strike).toHaveBeenCalledExactlyOnceWith(-1);
  });
});

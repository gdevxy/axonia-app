import "@/components/nerve/nerve-renderer";

import { act, render, screen } from "@testing-library/react";
import { useMemo } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import type { NerveView } from "@/components/nerve/camera";
import { UNBORN } from "@/components/nerve/nerve-data";
import type { NerveFrame } from "@/components/nerve/nerve-painter";
import { NerveStage } from "@/components/nerve/NerveStage";
import { useNerve, useNerveStore } from "@/components/nerve/use-nerve";
import { switchTheme } from "@/test/theme";

const painter = vi.hoisted(() => ({ frames: [] as NerveFrame[] }));

vi.mock("@/lib/webgl-support", () => ({
  hasFastWebGl2: () => true,
}));
vi.mock("@/components/nerve/nerve-painter", () => ({
  NervePainter: class {
    load = vi.fn();
    resize = vi.fn();
    dispose = vi.fn();
    draw = (frame: NerveFrame) => {
      painter.frames.push(frame);
      return new Float32Array(16);
    };
  },
}));

const resizes = new Set<() => void>();
const FRAME = 1000 / 60;
const LONG = 20_000;

function framesEvery(milliseconds: number): void {
  vi.stubGlobal("requestAnimationFrame", (draw: FrameRequestCallback) =>
    window.setTimeout(() => draw(performance.now()), milliseconds),
  );
  vi.stubGlobal("cancelAnimationFrame", (id: number) =>
    window.clearTimeout(id),
  );
}

async function pass(milliseconds: number): Promise<NerveFrame[]> {
  painter.frames.length = 0;
  await act(() => vi.advanceTimersByTimeAsync(milliseconds));
  return [...painter.frames];
}

function Page({ kind }: Readonly<{ kind: "hint" | "ring" | null }>) {
  useNerve(
    useMemo(
      () =>
        kind === null
          ? null
          : {
              data: UNBORN,
              view: { kind } satisfies NerveView,
              highlight: null,
            },
      [kind],
    ),
  );
  const store = useNerveStore();
  return (
    <>
      <button type="button" onClick={() => store.scrolled(5000)}>
        down
      </button>
      <button type="button" onClick={() => store.scrolled(0)}>
        up
      </button>
    </>
  );
}

const tree = (kind: "hint" | "ring" | null) => (
  <NerveStage>
    <Page kind={kind} />
  </NerveStage>
);
const press = (name: string) =>
  act(() => screen.getByRole("button", { name }).click());
const movePointer = () =>
  window.dispatchEvent(
    new MouseEvent("pointermove", { clientX: 200, clientY: 200 }),
  );

async function shown(kind: "hint" | "ring") {
  const view = render(tree(kind));
  await vi.waitFor(async () => {
    await pass(200);
    expect(painter.frames).not.toEqual([]);
  });
  expect(screen.getByTestId("nerve")).toHaveAttribute("data-visible", "true");
  return view;
}

const steps = (frames: readonly NerveFrame[]) =>
  frames.slice(1).map(({ time }, index) => time - (frames[index]?.time ?? 0));

beforeEach(() => {
  vi.useFakeTimers({
    toFake: ["setTimeout", "clearTimeout", "performance", "Date"],
  });
  framesEvery(FRAME);
  vi.stubGlobal(
    "ResizeObserver",
    class {
      constructor(readonly told: () => void) {
        resizes.add(told);
      }
      observe() {}
      unobserve() {}
      disconnect() {
        resizes.delete(this.told);
      }
    },
  );
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  document.documentElement.className = "";
});

describe("the nerve asleep", () => {
  it.each([
    ["the theme changes", () => switchTheme("theme-dark")],
    [
      "the window changes size",
      () => act(() => resizes.forEach((told) => told())),
    ],
    [
      "the reader comes back to the tab",
      () => act(() => document.dispatchEvent(new Event("visibilitychange"))),
    ],
    ["the pointer moves", () => act(movePointer)],
  ])("stays asleep on a page without a picture when %s", async (_, happen) => {
    // given
    const { rerender } = await shown("ring");
    rerender(tree(null));
    await pass(1000);

    // when
    painter.frames.length = 0;
    await Promise.resolve(happen());
    await act(() => vi.advanceTimersByTimeAsync(LONG));

    // then
    expect(painter.frames).toEqual([]);
    rerender(tree("ring"));
    expect((await pass(500)).length).toBeGreaterThan(20);
  });

  it("never drives a canvas that lost its context", async () => {
    // given
    await shown("ring");
    act(() => {
      screen.getByTestId("nerve").dispatchEvent(new Event("webglcontextlost"));
    });

    // when
    painter.frames.length = 0;
    await switchTheme("theme-dark");
    act(() => resizes.forEach((told) => told()));
    await act(() => vi.advanceTimersByTimeAsync(LONG));

    // then
    expect(painter.frames).toEqual([]);
  });

  it("draws nothing once the page has scrolled over it, until it is back", async () => {
    // given
    await shown("ring");

    // when
    press("down");

    // then
    expect(await pass(LONG)).toEqual([]);
    press("up");
    expect((await pass(500)).length).toBeGreaterThan(20);
  });
});

describe("the nerve at rest", () => {
  it("lets the calm band come to a stop without a jump, and moves on from there", async () => {
    // given
    await shown("hint");

    // when
    const settling = await pass(LONG);
    const resting = await pass(LONG);
    movePointer();
    const moving = await pass(2000);

    // then
    expect(resting).toEqual([]);
    expect(moving.length).toBeGreaterThan(40);
    const last = settling.at(-1)!;
    const paces = steps([...settling, last, ...moving]);
    expect(Math.min(...paces)).toBeGreaterThanOrEqual(0);
    expect(Math.max(...paces)).toBeLessThan(0.06);
    expect(steps(settling).at(-1)).toBeLessThan(0.001);
  });

  it.each([
    ["a scroll", () => document.body.dispatchEvent(new Event("scroll"))],
    ["a press", () => window.dispatchEvent(new MouseEvent("pointerdown"))],
  ])("moves the calm band again on %s", async (_, stir) => {
    // given
    await shown("hint");
    await pass(LONG);

    // when
    stir();

    // then
    expect((await pass(1000)).length).toBeGreaterThan(20);
  });

  it("moves again when another page is opened", async () => {
    // given
    const { rerender } = await shown("hint");
    await pass(LONG);

    // when
    rerender(tree("ring"));

    // then
    expect((await pass(1000)).length).toBeGreaterThan(40);
  });

  it("keeps a page's own picture moving, at half the frames while nobody is there", async () => {
    // given
    await shown("ring");
    await pass(LONG);

    // when
    const alone = await pass(1000);
    movePointer();
    const met = await pass(1000);

    // then
    expect(alone.length).toBeGreaterThan(20);
    expect(alone.length).toBeLessThan(40);
    expect(met.length).toBeGreaterThan(55);
  });
});

describe("the nerve on a slow machine", () => {
  const quality = () => painter.frames.at(-1)?.quality;

  it("draws the calm band with less when its own frames come late", async () => {
    // given
    framesEvery(90);
    await shown("hint");

    // when
    for (let second = 0; second < 12; second++) {
      movePointer();
      await pass(1000);
    }

    // then
    expect(quality()).toBeLessThan(1);
  });

  it.each(["hint", "ring"] as const)(
    "takes nothing from the %s for the frames it left out itself",
    async (kind) => {
      // given
      await shown(kind);

      // when
      for (let turn = 0; turn < 4; turn++) {
        await pass(5000);
        movePointer();
        await pass(1000);
      }

      // then
      expect(quality()).toBe(1);
    },
  );
});

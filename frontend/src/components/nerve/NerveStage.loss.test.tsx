import { act, render, screen, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { UNBORN } from "@/components/nerve/nerve-data";
import { NerveStage } from "@/components/nerve/NerveStage";
import { useDrawable, useNerve } from "@/components/nerve/use-nerve";

const drawn = vi.hoisted(() => ({
  broken: false,
  renderers: [] as Array<Record<"allow" | "dispose", ReturnType<typeof vi.fn>>>,
}));

vi.mock("@/lib/webgl-support", () => ({ hasFastWebGl2: () => true }));
vi.mock("@/components/nerve/nerve-renderer", () => ({
  NerveRenderer: class {
    allow = vi.fn();
    dispose = vi.fn();
    show() {}
    dress() {}
    constructor() {
      if (drawn.broken) throw new Error("no program");
      drawn.renderers.push(this);
    }
  },
}));

const RING = {
  data: UNBORN,
  view: { kind: "ring" as const },
  highlight: null,
};

function Page({ wants }: Readonly<{ wants: boolean }>) {
  useNerve(wants ? RING : null);
  return <p>{useDrawable() ? "drawable" : "no picture"}</p>;
}

const tree = (wants: boolean) => (
  <NerveStage>
    <Page wants={wants} />
  </NerveStage>
);
const canvas = () => screen.getByTestId("nerve");
/** Visible is on the page before the effect that lets the renderer draw has run. */
const shown = () =>
  waitFor(() => {
    expect(canvas()).toHaveAttribute("data-visible", "true");
    expect(drawn.renderers.at(-1)!.allow).toHaveBeenLastCalledWith(true);
  });
const pass = (ms: number) =>
  act(() => {
    vi.advanceTimersByTime(ms);
  });
/** Dispatches what the browser tells the canvas, and hands the event back. */
const tell = (type: string) => {
  const event = new Event(type, { cancelable: true });
  act(() => {
    canvas().dispatchEvent(event);
  });
  return event;
};
const lose = () => tell("webglcontextlost");
const giveBack = () => tell("webglcontextrestored");
/** Long enough for the frame, the timer and the import the stage waits for. */
const settle = () => act(() => new Promise((done) => setTimeout(done, 60)));

describe("NerveStage without a picture to keep", () => {
  beforeEach(() => {
    drawn.renderers.length = 0;
    drawn.broken = false;
  });

  it("counts as without a picture when the drawing cannot start", async () => {
    // given
    drawn.broken = true;

    // when
    render(tree(true));

    // then
    expect(await screen.findByText("no picture")).toBeInTheDocument();
    expect(canvas()).toHaveAttribute("data-visible", "false");
  });

  it("goes dark on a lost context and lets go of the canvas when left", async () => {
    // given
    const { unmount } = render(tree(true));
    await shown();

    // when
    lose();

    // then
    expect(canvas()).toHaveAttribute("data-visible", "false");
    unmount();
    expect(drawn.renderers[0]!.dispose).toHaveBeenCalledOnce();
  });

  it("draws again once the browser gives a lost context back", async () => {
    // given
    render(tree(true));
    await shown();

    // when
    const loss = lose();
    giveBack();
    await shown();

    // then
    expect(loss.defaultPrevented).toBe(true);
    expect(drawn.renderers).toHaveLength(2);
    expect(drawn.renderers[1]!.allow).toHaveBeenLastCalledWith(true);
    expect(screen.getByText("drawable")).toBeInTheDocument();
  });

  it("rebuilds a lost picture only for a page that wants one", async () => {
    // given
    const { rerender } = render(tree(true));
    await shown();
    rerender(tree(false));

    // when
    lose();
    giveBack();
    await settle();

    // then
    expect(drawn.renderers).toHaveLength(1);
    rerender(tree(true));
    await shown();
    expect(drawn.renderers).toHaveLength(2);
  });

  it("stays without a picture after a second loss", async () => {
    // given
    render(tree(true));
    await shown();
    lose();
    giveBack();
    await shown();

    // when
    const second = lose();
    await settle();

    // then
    expect(second.defaultPrevented).toBe(false);
    expect(canvas()).toHaveAttribute("data-visible", "false");
    expect(drawn.renderers).toHaveLength(2);
    expect(screen.getByText("no picture")).toBeInTheDocument();
  });

  it("counts as without a picture when a lost context is not given back", async () => {
    // given
    render(tree(true));
    await shown();
    vi.useFakeTimers();

    // when
    lose();
    pass(3900);
    expect(screen.getByText("drawable")).toBeInTheDocument();
    pass(200);

    // then
    expect(screen.getByText("no picture")).toBeInTheDocument();
    vi.useRealTimers();
  });
});

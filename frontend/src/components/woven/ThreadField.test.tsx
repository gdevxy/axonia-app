import { act, render } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import type { Thread } from "@/components/woven/thread";
import { ThreadField } from "@/components/woven/ThreadField";
import { trunkThread } from "@/components/woven/trunk";
import { useSendLight } from "@/components/woven/use-send-light";

const RGB = [1, 0, 0] as const;
const BOXES: Record<string, readonly [number, number]> = {
  a: [0, 10],
  b: [300, 60],
  far: [300, 9000],
};

const thread = (to: Thread["to"], more: Partial<Thread> = {}): Thread => ({
  id: "one",
  from: { knot: "a", side: "right" },
  to,
  rgb: RGB,
  fibres: 5,
  ...more,
});
const TO_B = { knot: "b", side: "left" } as const;

let frames: FrameRequestCallback[] = [];
let isStill = false;
const context = {
  setTransform: vi.fn(),
  clearRect: vi.fn(),
  beginPath: vi.fn(),
  moveTo: vi.fn(),
  lineTo: vi.fn(),
  stroke: vi.fn(),
  arc: vi.fn(),
  fill: vi.fn(),
  createLinearGradient: vi.fn(() => ({ addColorStop: vi.fn() })),
};

function nextFrame(now = 16) {
  const due = frames;
  frames = [];
  act(() => due.forEach((frame) => frame(now)));
}

function renderField(threads: readonly Thread[]) {
  const Sender = () => {
    const send = useSendLight();
    return <button onClick={() => send("one")}>send</button>;
  };
  return render(
    <ThreadField threads={threads}>
      {Object.keys(BOXES).map((name) => (
        <i key={name} data-knot={name} />
      ))}
      <Sender />
    </ThreadField>,
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  frames = [];
  isStill = false;
  vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue(
    context as never,
  );
  vi.spyOn(Element.prototype, "getBoundingClientRect").mockImplementation(
    function (this: Element) {
      const [x, y] = BOXES[this.getAttribute("data-knot") ?? ""] ?? [0, 0];
      return new DOMRect(x, y, 40, 40);
    },
  );
  vi.spyOn(document.documentElement, "clientWidth", "get").mockReturnValue(
    1024,
  );
  vi.stubGlobal("requestAnimationFrame", (frame: FrameRequestCallback) =>
    frames.push(frame),
  );
  vi.stubGlobal("cancelAnimationFrame", () => {
    frames = [];
  });
  vi.stubGlobal(
    "matchMedia",
    (query: string) =>
      ({
        matches: isStill && query.includes("reduced-motion"),
        addEventListener: vi.fn(),
        removeEventListener: vi.fn(),
      }) as never,
  );
  vi.stubGlobal(
    "IntersectionObserver",
    class {
      constructor(private readonly tell: IntersectionObserverCallback) {}
      observe() {
        this.tell([{ isIntersecting: true }] as never, this as never);
      }
      disconnect() {}
    },
  );
});

afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

describe("ThreadField", () => {
  it("draws every fibre between two knots, frame after frame", () => {
    // given
    renderField([thread(TO_B)]);

    // when
    nextFrame();

    // then
    expect(context.stroke).toHaveBeenCalledTimes(5);
    nextFrame(32);
    expect(context.stroke).toHaveBeenCalledTimes(10);
  });

  it("leaves out a thread whose knot is missing, hidden or far out of sight", () => {
    // given
    renderField([
      thread({ knot: "nobody", side: "left" }),
      thread({ knot: "far", side: "left" }, { id: "two" }),
      thread(TO_B, { id: "three", from: { knot: "nobody", side: "right" } }),
    ]);

    // when
    nextFrame();

    // then
    expect(context.stroke).not.toHaveBeenCalled();
  });

  it("runs a trunk past what is in sight to a knot further down", () => {
    // given
    renderField([trunkThread("far", 0, { rgb: RGB, style: {} }, 3)]);

    // when
    nextFrame();

    // then
    expect(context.stroke).toHaveBeenCalledTimes(3);
  });

  it("fades a loose end", () => {
    // given
    renderField([thread({ loose: 90 })]);

    // when
    nextFrame();

    // then
    expect(context.createLinearGradient).toHaveBeenCalledTimes(5);
  });

  it("runs a sent light along its thread until it has arrived", () => {
    // given
    vi.spyOn(performance, "now").mockReturnValue(0);
    const { getByText } = renderField([thread(TO_B, { tone: "quiet" })]);
    nextFrame(0);
    context.fill.mockClear();

    // when
    act(() => getByText("send").click());
    nextFrame(300);

    // then
    const during = context.fill.mock.calls.length;
    nextFrame(5000);
    expect(during).toBeGreaterThan(context.fill.mock.calls.length - during);
  });

  it("stands still where motion is unwelcome and follows a scroll", () => {
    // given
    isStill = true;
    renderField([thread(TO_B)]);
    nextFrame();
    const drawn = context.stroke.mock.calls.length;

    // when
    nextFrame();

    // then
    expect(context.stroke).toHaveBeenCalledTimes(drawn);
    document.dispatchEvent(new Event("scroll"));
    nextFrame();
    expect(context.stroke.mock.calls.length).toBeGreaterThan(drawn);
  });

  it("shows its content where nothing can be drawn", () => {
    // given
    vi.mocked(HTMLCanvasElement.prototype.getContext).mockReturnValue(null);

    // when
    const { getByText } = renderField([thread(TO_B)]);

    // then
    expect(getByText("send")).toBeVisible();
    expect(frames).toHaveLength(0);
  });
});

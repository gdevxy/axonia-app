import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { followReader } from "@/components/nerve/follow-reader";
import type { NerveRenderer } from "@/components/nerve/nerve-renderer";

const heard = vi.hoisted(() => ({ ring: vi.fn(), dispose: vi.fn() }));
vi.mock("@/components/nerve/bell", () => ({
  Bell: class {
    ring = heard.ring;
    dispose = heard.dispose;
  },
}));

const renderer = { stir: vi.fn(), point: vi.fn(), strike: vi.fn() };
const canvas = document.createElement("canvas");
const page = document.createElement("div");
const ground = document.createElement("section");
const words = document.createElement("p");
const backdrop = document.createElement("div");
const button = document.createElement("button");
let leave: () => void;

const send = (type: string, target: Element, init: MouseEventInit = {}) =>
  target.dispatchEvent(new MouseEvent(type, { bubbles: true, ...init }));
const tap = (target: Element, init?: MouseEventInit) => {
  send("pointerdown", target, init);
  send("pointerup", target, init);
};

describe("followReader", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    renderer.strike.mockReturnValue(true);
    words.textContent = "What was shown";
    page.append(canvas, ground, words, button);
    document.body.append(page, backdrop);
    canvas.getBoundingClientRect = () => new DOMRect(0, 0, 1000, 600);
    leave = followReader(renderer as unknown as NerveRenderer, canvas);
  });
  afterEach(() => {
    leave();
    document.body.replaceChildren();
  });

  it("strikes the threads and rings at a tap on the ground", () => {
    // when
    tap(ground, { clientX: 0, clientY: 20 });

    // then
    expect(renderer.strike).toHaveBeenCalledExactlyOnceWith(-1);
    expect(heard.ring).toHaveBeenCalledOnce();
  });

  it("leaves controls alone", () => {
    // when
    tap(button);

    // then
    expect(renderer.strike).not.toHaveBeenCalled();
    expect(heard.ring).not.toHaveBeenCalled();
  });

  it.each([
    ["words, which a double tap selects", words],
    ["the backdrop of a dialog or a menu", backdrop],
  ])("stays silent on %s", (_, target) => {
    // when
    tap(target);

    // then
    expect(renderer.strike).not.toHaveBeenCalled();
    expect(heard.ring).not.toHaveBeenCalled();
  });

  it("takes neither a drag nor a scroll nor another button for a tap", () => {
    // when
    send("pointerdown", ground, { clientX: 0 });
    send("pointerup", ground, { clientX: 40 });
    send("pointerdown", ground);
    send("pointercancel", ground);
    send("pointerup", ground);
    tap(ground, { button: 2 });

    // then
    expect(renderer.strike).not.toHaveBeenCalled();
  });

  it("stays silent below a picture that moved up with the page", () => {
    // when
    tap(ground, { clientY: 700 });

    // then
    expect(renderer.strike).not.toHaveBeenCalled();
  });

  it("stays silent when no wave starts", () => {
    // given
    renderer.strike.mockReturnValue(false);

    // when
    tap(ground);

    // then
    expect(heard.ring).not.toHaveBeenCalled();
  });

  it("listens no longer once it is left", () => {
    // given
    leave();

    // when
    tap(ground);

    // then
    expect(renderer.strike).not.toHaveBeenCalled();
    expect(heard.dispose).toHaveBeenCalledOnce();
  });
});

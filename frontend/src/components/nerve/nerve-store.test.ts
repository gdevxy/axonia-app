import { describe, expect, it, vi } from "vitest";

import { UNBORN } from "@/components/nerve/nerve-data";
import type {
  NerveRenderer,
  NerveScene,
} from "@/components/nerve/nerve-renderer";
import { NerveStore } from "@/components/nerve/nerve-store";

const scene = (kind: "ring" | "hint"): NerveScene => ({
  data: UNBORN,
  view: { kind },
  highlight: null,
});

function attached(store: NerveStore) {
  const renderer = { show: vi.fn(), flash: vi.fn(), travel: vi.fn() };
  store.attach(renderer as unknown as NerveRenderer);
  return renderer;
}

describe("NerveStore", () => {
  it("shows the page's picture over its place's, and falls back to it", () => {
    // given
    const store = new NerveStore();
    const place = scene("hint");
    const page = scene("ring");
    store.showPlace(place);

    // when
    store.showPage(page);

    // then
    expect(store.scene()).toBe(page);
    store.showPage(null);
    expect(store.scene()).toBe(place);
  });

  it("tells the renderer and whoever listens, until they leave", () => {
    // given
    const store = new NerveStore();
    const renderer = attached(store);
    const heard = vi.fn();
    const leave = store.subscribe(heard);

    // when
    store.showPage(scene("ring"));
    leave();
    store.showPage(null);

    // then
    expect(renderer.show).toHaveBeenCalledOnce();
    expect(heard).toHaveBeenCalledOnce();
  });

  it("dims with the scroll and never below nothing", () => {
    // given
    const store = new NerveStore();
    const light = vi.fn();
    const leave = store.onDim(light);

    // when
    store.scrolled(0);
    store.scrolled(5000);
    leave();
    store.scrolled(0);

    // then
    expect(light.mock.calls).toEqual([[1], [1], [0]]);
  });

  it("moves an anchored picture up with the page at full light", () => {
    // given
    const store = new NerveStore();
    const light = vi.fn();
    const lift = vi.fn();
    store.onDim(light);
    store.onLift(lift);
    store.scrolled(5000);

    // when
    store.anchor(true);

    // then
    expect(light).toHaveBeenLastCalledWith(1);
    expect(lift).toHaveBeenLastCalledWith(5000);
    store.anchor(false);
    expect(light).toHaveBeenLastCalledWith(0);
    expect(lift).toHaveBeenLastCalledWith(0);
  });

  it("arrives at once where there is no picture to travel in", () => {
    // given
    const store = new NerveStore();
    const onArrival = vi.fn();
    const run = { strand: 0, fromColumn: 0, toColumn: 4, onArrival };

    // when
    store.travel(run);

    // then
    expect(onArrival).toHaveBeenCalledOnce();
    const renderer = attached(store);
    store.showPage(scene("ring"));
    store.travel(run);
    store.flash(4, null);
    expect(onArrival).toHaveBeenCalledOnce();
    expect(renderer.travel).toHaveBeenCalledWith(run);
    expect(renderer.flash).toHaveBeenCalledWith(4, null);
  });

  it("sleeps while another picture is drawn, and a light then arrives at once", () => {
    // given
    const store = new NerveStore();
    const renderer = attached(store);
    const page = scene("ring");
    store.showPage(page);
    const onArrival = vi.fn();

    // when
    store.rest(true);
    store.travel({ strand: 0, fromColumn: 0, toColumn: 3, onArrival });

    // then
    expect(store.scene()).toBeNull();
    expect(onArrival).toHaveBeenCalledOnce();
    expect(renderer.travel).not.toHaveBeenCalled();
    store.rest(false);
    expect(store.scene()).toBe(page);
  });

  it("passes each frame on for the names drawn over the picture", () => {
    // given
    const store = new NerveStore();
    const onFrame = vi.fn();
    const leave = store.onFrame(onFrame);

    // when
    store.emitFrame({} as never, {} as never);
    leave();
    store.emitFrame({} as never, {} as never);

    // then
    expect(onFrame).toHaveBeenCalledOnce();
  });
});

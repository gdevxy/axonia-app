import { fireEvent, renderHook } from "@testing-library/react";
import type { ReactNode } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";

import { UNBORN } from "@/components/nerve/nerve-data";
import { NerveStore } from "@/components/nerve/nerve-store";
import {
  NerveContext,
  useNerve,
  useNerveFadesWithWindow,
  useNervePlace,
  useRingBackdrop,
} from "@/components/nerve/use-nerve";

const ring = { data: UNBORN, view: { kind: "ring" as const }, highlight: null };
const hint = { data: UNBORN, view: { kind: "hint" as const }, highlight: null };

function inStore(store: NerveStore) {
  return {
    wrapper: ({ children }: Readonly<{ children: ReactNode }>) => (
      <NerveContext value={store}>{children}</NerveContext>
    ),
  };
}

describe("useNerve", () => {
  it("shows the page's picture for as long as the page stands", () => {
    // given
    const store = new NerveStore();
    renderHook(() => useNervePlace(hint), inStore(store));

    // when
    const { unmount } = renderHook(() => useNerve(ring), inStore(store));

    // then
    expect(store.scene()).toBe(ring);
    unmount();
    expect(store.scene()).toBe(hint);
  });

  it("clears the place's picture when the place is left", () => {
    // given
    const store = new NerveStore();
    const { unmount } = renderHook(() => useNervePlace(hint), inStore(store));

    // when
    unmount();

    // then
    expect(store.scene()).toBeNull();
  });
});

describe("a page outside the shell", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  function scrollTo(top: number) {
    vi.stubGlobal("scrollY", top);
    fireEvent.scroll(window);
  }

  it("stands before the ring, which fades as the page scrolls over it", () => {
    // given
    const store = new NerveStore();
    const light = vi.fn();
    store.onDim(light);

    // when
    const { unmount } = renderHook(() => useRingBackdrop(), inStore(store));
    scrollTo(5000);

    // then
    expect(store.scene()?.view).toEqual({ kind: "ring" });
    expect(light).toHaveBeenLastCalledWith(0);
    unmount();
    expect(light).toHaveBeenLastCalledWith(1);
  });

  it.each([
    [800, 0],
    [1024, undefined],
  ])(
    "stands over the words only below the desk layout, at %i",
    (width, aside) => {
      // given
      const store = new NerveStore();

      // when
      renderHook(() => useRingBackdrop(), inStore(store));

      // then
      expect(store.scene()?.steer?.({ width, height: 900 }).shiftX).toBe(aside);
    },
  );

  it("leaves the light alone while the page is told over the picture", () => {
    // given
    const store = new NerveStore();
    const light = vi.fn();
    store.onDim(light);
    light.mockClear();

    // when
    renderHook(() => useNerveFadesWithWindow(false), inStore(store));
    scrollTo(5000);

    // then
    expect(light).not.toHaveBeenCalled();
  });
});

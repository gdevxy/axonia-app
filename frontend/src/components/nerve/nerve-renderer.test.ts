import { describe, expect, it, vi } from "vitest";

import type { Projection } from "@/components/nerve/camera";
import { UNBORN } from "@/components/nerve/nerve-data";
import { NerveRenderer } from "@/components/nerve/nerve-renderer";

vi.mock("@/components/nerve/nerve-painter", () => ({
  NervePainter: class {
    load = vi.fn();
    resize = vi.fn();
    draw = vi.fn(() => new Float32Array(16));
    dispose = vi.fn();
  },
}));

describe("the nerve renderer", () => {
  it("lets a page steer the view it asked for", async () => {
    // given
    const onFrame = vi.fn<(projection: Projection) => void>();
    const steer = vi.fn(() => ({ grown: 42, shiftY: 0.5 }));

    // when
    const renderer = new NerveRenderer(
      document.createElement("canvas"),
      { data: UNBORN, view: { kind: "ring" }, highlight: null, steer },
      { dark: true, still: true },
      onFrame,
    );
    renderer.allow(true);

    // then
    await vi.waitFor(() => expect(onFrame).toHaveBeenCalled());
    renderer.dispose();
    expect(onFrame.mock.calls[0]?.[0].pose).toMatchObject({
      grown: 42,
      shiftY: 0.5,
      ring: 1,
    });
  });

  it("draws again at once when the canvas is resized, rather than leaving it blank", async () => {
    // given
    const onFrame = vi.fn<(projection: Projection) => void>();
    const renderer = new NerveRenderer(
      document.createElement("canvas"),
      { data: UNBORN, view: { kind: "hint" }, highlight: null },
      { dark: true, still: false },
      onFrame,
    );
    renderer.allow(true);
    await vi.waitFor(() => expect(onFrame).toHaveBeenCalled());
    const before = onFrame.mock.calls.length;

    // when
    renderer.resize();

    // then
    expect(onFrame).toHaveBeenCalledTimes(before + 1);
    renderer.dispose();
  });
});

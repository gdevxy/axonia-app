import { describe, expect, it, vi } from "vitest";

import { lensOf } from "@/features/expertise/ui/map/ball-camera";
import { FLOATS_PER_FIBRE } from "@/features/expertise/ui/map/ball-fibres";
import { BallPainter } from "@/features/expertise/ui/map/ball-painter";

const { createProgram } = vi.hoisted(() => ({
  createProgram: vi.fn(() => ({
    program: "threads",
    uniforms: new Proxy({}, { get: (_, name) => name }),
  })),
}));

vi.mock("@/components/nerve/gl-kit", () => ({ createProgram }));

/** Every constant answers its own name, every other member is a spy. */
function fakeGl() {
  const calls = new Map<string, ReturnType<typeof vi.fn>>();
  const spyOn = (name: string) => {
    const spy = calls.get(name) ?? vi.fn(() => name);
    calls.set(name, spy);
    return spy;
  };
  const gl: object = new Proxy(
    {},
    {
      get: (_, name: string): unknown =>
        name === name.toUpperCase() ? name : spyOn(name),
    },
  );
  return { gl, called: (name: string) => calls.get(name)?.mock.calls ?? [] };
}

function paintingOn() {
  const { gl, called } = fakeGl();
  const canvas = document.createElement("canvas");
  vi.spyOn(canvas, "getContext").mockReturnValue(gl as never);
  return { canvas, called, painter: new BallPainter(canvas) };
}

const FRAME = {
  lens: lensOf(
    { yaw: 0, pitch: 0, round: 1, zoom: 1, panX: 0, panY: 0 },
    { width: 400, height: 300, covered: 0 },
  ),
  width: 400,
  height: 300,
  density: 2,
  time: 5,
  dark: true,
};

describe("BallPainter", () => {
  it("lays a fibre's parts out next to each other, one set for each fibre", () => {
    // when
    const { called } = paintingOn();

    // then
    const parts = called("vertexAttribPointer").slice(0, -1);
    const floats = parts.reduce((sum, [, size]) => sum + (size as number), 0);
    expect(floats).toBe(FLOATS_PER_FIBRE);
    expect(called("vertexAttribDivisor")).toHaveLength(parts.length + 1);
  });

  it("draws every loaded thread in device pixels", () => {
    // given
    const { canvas, called, painter } = paintingOn();
    painter.load({
      count: 3,
      data: new Float32Array(3 * FLOATS_PER_FIBRE),
      tieOf: [0, 0, null],
    });
    painter.tone(new Float32Array(3));

    // when
    painter.draw(FRAME);

    // then
    expect([canvas.width, canvas.height]).toStrictEqual([800, 600]);
    expect(called("drawArraysInstanced")[0]!.at(-1)).toBe(3);
  });

  it("adds light on a dark page and lays ink on a light one", () => {
    // given
    const { called, painter } = paintingOn();

    // when
    painter.draw(FRAME);
    painter.draw({ ...FRAME, dark: false });

    // then
    expect(called("blendFunc")).toStrictEqual([
      ["ONE", "ONE"],
      ["ONE", "ONE_MINUS_SRC_ALPHA"],
    ]);
  });

  it("gives back what it took from the graphics card", () => {
    // given
    const { called, painter } = paintingOn();

    // when
    painter.dispose();

    // then
    expect(called("deleteProgram")).toStrictEqual([["threads"]]);
    expect(called("deleteBuffer")).toHaveLength(2);
    expect(called("deleteVertexArray")).toHaveLength(1);
  });

  it("says so where there is no WebGL 2", () => {
    expect(() => new BallPainter(document.createElement("canvas"))).toThrow(
      "WebGL 2",
    );
  });
});

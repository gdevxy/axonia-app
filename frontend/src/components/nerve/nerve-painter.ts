import {
  laneOf,
  type Pose,
  stretchOf,
  type Viewport,
  viewProjection,
} from "@/components/nerve/camera";
import { FOCAL } from "@/components/nerve/focal";
import {
  createProgram,
  createTarget,
  deleteTarget,
  type GlProgram,
  type GlTarget,
  staticQuad,
} from "@/components/nerve/gl-kit";
import { FLOATS_PER_FIBRE, type Weave } from "@/components/nerve/nerve-data";
import {
  asPoints,
  BLUR_FRAGMENT,
  COMPOSE_FRAGMENT,
  FIBRE_FRAGMENT,
  FIBRE_VERTEX,
  MAX_COLUMNS,
  MAX_STRANDS,
  POINTS_PER_FIBRE,
  QUAD_VERTEX,
} from "@/components/nerve/shaders";
import { strandRgb } from "@/components/nerve/spectrum";

const SEGMENTS = 260;
const VERTICES = (SEGMENTS + 1) * 2;
const MAX_PIXEL_RATIO = 1.6;

export interface NerveFrame {
  readonly pose: Pose;
  readonly woven: Weave;
  readonly viewport: Viewport;
  readonly time: number;
  readonly dark: boolean;
  /** One at full resolution, less once frames were slow. */
  readonly quality: number;
  readonly angle: number;
  readonly lean: Readonly<{ x: number; y: number }>;
  readonly pointer: Readonly<{ x: number; y: number; strength: number }>;
  readonly pluck: Readonly<{ x: number; age: number }>;
  readonly pulse: Readonly<{ x: number; strand: number; strength: number }>;
  readonly chosen: number;
}

/** Everything that touches WebGL; it keeps no memory of what it drew before. */
export class NervePainter {
  private readonly gl: WebGL2RenderingContext;
  private readonly fibres: GlProgram;
  private readonly points: GlProgram;
  private readonly blur: GlProgram;
  private readonly compose: GlProgram;
  private readonly fibreArray: WebGLVertexArrayObject;
  private readonly quadArray: WebGLVertexArrayObject;
  private readonly fibreBuffer: WebGLBuffer;
  private readonly strandTexture: WebGLTexture;
  private readonly highRange: boolean;
  private targets: GlTarget[] = [];

  constructor(private readonly canvas: HTMLCanvasElement) {
    const gl = canvas.getContext("webgl2", {
      antialias: false,
      alpha: false,
      powerPreference: "high-performance",
    });
    if (gl === null) throw new Error("WebGL 2 is not available.");
    this.gl = gl;
    this.highRange = gl.getExtension("EXT_color_buffer_float") !== null;
    this.fibres = createProgram(gl, FIBRE_VERTEX, FIBRE_FRAGMENT);
    this.points = createProgram(
      gl,
      asPoints(FIBRE_VERTEX),
      asPoints(FIBRE_FRAGMENT),
    );
    this.blur = createProgram(gl, QUAD_VERTEX, BLUR_FRAGMENT);
    this.compose = createProgram(gl, QUAD_VERTEX, COMPOSE_FRAGMENT);
    this.fibreArray = gl.createVertexArray();
    gl.bindVertexArray(this.fibreArray);
    staticQuad(
      gl,
      Array.from({ length: SEGMENTS + 1 }, (_, index) => {
        const along = (index / SEGMENTS) * 2 - 1;
        return [along, -1, along, 1];
      }).flat(),
    );
    this.fibreBuffer = gl.createBuffer();
    gl.bindBuffer(gl.ARRAY_BUFFER, this.fibreBuffer);
    for (const location of [1, 2]) {
      gl.enableVertexAttribArray(location);
      gl.vertexAttribPointer(
        location,
        4,
        gl.FLOAT,
        false,
        FLOATS_PER_FIBRE * 4,
        (location - 1) * 16,
      );
      gl.vertexAttribDivisor(location, 1);
    }
    this.quadArray = gl.createVertexArray();
    gl.bindVertexArray(this.quadArray);
    staticQuad(gl, [-1, -1, 3, -1, -1, 3]);
    this.strandTexture = gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D, this.strandTexture);
    for (const filter of [gl.TEXTURE_MIN_FILTER, gl.TEXTURE_MAG_FILTER])
      gl.texParameteri(gl.TEXTURE_2D, filter, gl.NEAREST);
  }

  load(woven: Weave): void {
    const { gl } = this;
    gl.bindBuffer(gl.ARRAY_BUFFER, this.fibreBuffer);
    gl.bufferData(gl.ARRAY_BUFFER, woven.fibres, gl.DYNAMIC_DRAW);
    gl.bindTexture(gl.TEXTURE_2D, this.strandTexture);
    gl.texImage2D(
      gl.TEXTURE_2D,
      0,
      gl.RG32F,
      MAX_COLUMNS,
      MAX_STRANDS,
      0,
      gl.RG,
      gl.FLOAT,
      woven.texels,
    );
  }

  resize(quality: number): void {
    const { gl, canvas } = this;
    const ratio =
      Math.min(globalThis.devicePixelRatio || 1, MAX_PIXEL_RATIO) *
      (quality < 0.6 ? 0.75 : 1);
    const width = Math.max(1, Math.round(canvas.clientWidth * ratio));
    const height = Math.max(1, Math.round(canvas.clientHeight * ratio));
    canvas.width = width;
    canvas.height = height;
    for (const target of this.targets) deleteTarget(gl, target);
    this.targets = [1, 4, 4].map((part) =>
      createTarget(
        gl,
        Math.max(1, Math.floor(width / part)),
        Math.max(1, Math.floor(height / part)),
        this.highRange,
      ),
    );
  }

  dispose(): void {
    this.gl.getExtension("WEBGL_lose_context")?.loseContext();
  }

  /** Paints one frame and hands back the matrix it was seen through. */
  draw(frame: NerveFrame): Float32Array {
    const { gl } = this;
    const { pose, woven, lean, viewport } = frame;
    const x = pose.focusX * stretchOf(pose, woven);
    const eye = [
      x + pose.eyeX + lean.x * 0.05 * pose.eyeZ,
      pose.eyeY - lean.y * 0.05 * pose.eyeZ,
      pose.eyeZ,
    ] as const;
    const matrix = viewProjection(
      eye,
      [x, pose.targetY, 0],
      viewport.width / viewport.height,
    );
    const [scene, half, other] = this.targets;
    if (!scene || !half || !other) return matrix;
    const focus = Math.hypot(
      eye[0] - x,
      eye[1] - pose.fan * pose.targetY,
      eye[2],
    );
    gl.bindFramebuffer(gl.FRAMEBUFFER, scene.framebuffer);
    gl.viewport(0, 0, scene.width, scene.height);
    gl.clearColor(0, 0, 0, 1);
    gl.clear(gl.COLOR_BUFFER_BIT);
    gl.enable(gl.BLEND);
    gl.blendFunc(gl.ONE, gl.ONE);
    const count = Math.round(woven.fibreCount * Math.min(1, frame.quality));
    this.prepare(this.fibres, frame, { scene, matrix, focus, x });
    gl.drawArraysInstanced(gl.TRIANGLE_STRIP, 0, VERTICES, count);
    this.prepare(this.points, frame, { scene, matrix, focus, x });
    gl.drawArraysInstanced(gl.POINTS, 0, POINTS_PER_FIBRE, count);
    gl.disable(gl.BLEND);
    this.glow(scene, half, other);
    this.finish(scene, other, frame);
    return matrix;
  }

  private prepare(
    { program, uniforms }: GlProgram,
    frame: NerveFrame,
    seen: Readonly<{
      scene: GlTarget;
      matrix: Float32Array;
      focus: number;
      x: number;
    }>,
  ): void {
    const { gl } = this;
    const { pose, woven, pointer, pluck, pulse, dark } = frame;
    const at = (name: string) => uniforms[name] ?? null;
    gl.useProgram(program);
    gl.bindVertexArray(this.fibreArray);
    gl.activeTexture(gl.TEXTURE0);
    gl.bindTexture(gl.TEXTURE_2D, this.strandTexture);
    gl.uniform1i(at("D"), 0);
    gl.uniformMatrix4fv(at("VP"), false, seen.matrix);
    gl.uniform3fv(
      at("C"),
      Array.from({ length: MAX_STRANDS }, (_, index) =>
        strandRgb(index, woven.strandCount, dark),
      ).flat(),
    );
    gl.uniform1fv(at("B"), woven.births);
    gl.uniform2f(at("res"), seen.scene.width, seen.scene.height);
    gl.uniform2f(at("shift"), pose.shiftX, pose.shiftY);
    gl.uniform2f(at("mouse"), pointer.x, pointer.y);
    gl.uniform2f(at("pl"), pluck.x, pluck.age);
    const values: Record<string, number> = {
      T: frame.time,
      cx: pose.focusX,
      rng: pose.range,
      pw: pose.power,
      loose: pose.loose,
      fan: pose.fan,
      NOW: woven.now,
      ns: woven.strandCount,
      fs: woven.spread,
      LANE: laneOf(woven, frame.viewport),
      sel: frame.chosen,
      selK: pose.selected,
      grow: pose.grown,
      W: pose.width,
      gain: pose.gain / Math.sqrt(frame.quality),
      foc: seen.focus,
      ap: pose.aperture,
      mk: pointer.strength,
      knot: pose.ring,
      rt: pose.tilt,
      kc: seen.x,
      ka: frame.angle,
      H: FOCAL,
      px: pulse.x,
      ps: pulse.strand,
      pk: pulse.strength,
      inkm: dark ? 0 : 1,
    };
    for (const [name, value] of Object.entries(values))
      gl.uniform1f(at(name), value);
  }

  private glow(scene: GlTarget, half: GlTarget, other: GlTarget): void {
    const { gl, blur } = this;
    gl.bindVertexArray(this.quadArray);
    gl.useProgram(blur.program);
    gl.uniform1i(blur.uniforms.t ?? null, 0);
    const pass = (from: GlTarget, to: GlTarget, x: number, y: number) => {
      gl.bindFramebuffer(gl.FRAMEBUFFER, to.framebuffer);
      gl.viewport(0, 0, to.width, to.height);
      gl.bindTexture(gl.TEXTURE_2D, from.texture);
      gl.uniform2f(blur.uniforms.d ?? null, x / to.width, y / to.height);
      gl.drawArrays(gl.TRIANGLES, 0, 3);
    };
    pass(scene, half, 1, 0);
    pass(half, other, 0, 1);
    for (const reach of [2, 4]) {
      pass(other, half, reach, 0);
      pass(half, other, 0, reach);
    }
  }

  private finish(scene: GlTarget, glow: GlTarget, frame: NerveFrame): void {
    const { gl, canvas } = this;
    const { program, uniforms } = this.compose;
    gl.bindFramebuffer(gl.FRAMEBUFFER, null);
    gl.viewport(0, 0, canvas.width, canvas.height);
    gl.useProgram(program);
    gl.uniform1i(uniforms.t ?? null, 0);
    gl.uniform1i(uniforms.b ?? null, 1);
    gl.activeTexture(gl.TEXTURE1);
    gl.bindTexture(gl.TEXTURE_2D, glow.texture);
    gl.activeTexture(gl.TEXTURE0);
    gl.bindTexture(gl.TEXTURE_2D, scene.texture);
    gl.uniform1f(uniforms.inkm ?? null, frame.dark ? 0 : 1);
    gl.uniform2f(uniforms.res ?? null, canvas.width, canvas.height);
    gl.uniform2f(
      uniforms.gc ?? null,
      0.5 + frame.pose.shiftX * 0.5,
      0.5 + frame.pose.shiftY * 0.5,
    );
    gl.drawArrays(gl.TRIANGLES, 0, 3);
  }
}

import { createProgram, type GlProgram } from "@/components/nerve/gl-kit";
import type { Lens } from "@/features/expertise/ui/map/ball-camera";
import {
  type Fibres,
  FLOATS_PER_FIBRE,
} from "@/features/expertise/ui/map/ball-fibres";
import {
  SEGMENTS,
  THREAD_FRAGMENT,
  THREAD_VERTEX,
} from "@/features/expertise/ui/map/ball-shaders";

const VERTICES = (SEGMENTS + 1) * 2;
/** How many floats each part of a fibre takes, in the order the shader reads them. */
const PARTS = [3, 3, 4, 3, 3, 4] as const;
const TONE = PARTS.length;
const BYTES = Float32Array.BYTES_PER_ELEMENT;
const FIBRE_WIDTH = 1.15;

export interface BallFrame {
  readonly lens: Lens;
  readonly width: number;
  readonly height: number;
  readonly density: number;
  readonly time: number;
  readonly dark: boolean;
}

/** Draws the threads; the graphics card works out where each point of them is. */
export class BallPainter {
  private readonly gl: WebGL2RenderingContext;
  private readonly threads: GlProgram;
  private readonly array: WebGLVertexArrayObject;
  private readonly fibreBuffer: WebGLBuffer;
  private readonly toneBuffer: WebGLBuffer;
  private count = 0;

  constructor(private readonly canvas: HTMLCanvasElement) {
    const gl = canvas.getContext("webgl2", { antialias: false });
    if (gl === null) throw new Error("WebGL 2 is not available.");
    this.gl = gl;
    this.threads = createProgram(gl, THREAD_VERTEX, THREAD_FRAGMENT);
    this.array = gl.createVertexArray();
    this.fibreBuffer = gl.createBuffer();
    this.toneBuffer = gl.createBuffer();
    this.describe();
  }

  private describe(): void {
    const { gl } = this;
    gl.bindVertexArray(this.array);
    gl.bindBuffer(gl.ARRAY_BUFFER, this.fibreBuffer);
    let offset = 0;
    PARTS.forEach((size, place) => {
      gl.enableVertexAttribArray(place);
      gl.vertexAttribPointer(
        place,
        size,
        gl.FLOAT,
        false,
        FLOATS_PER_FIBRE * BYTES,
        offset * BYTES,
      );
      gl.vertexAttribDivisor(place, 1);
      offset += size;
    });
    gl.bindBuffer(gl.ARRAY_BUFFER, this.toneBuffer);
    gl.enableVertexAttribArray(TONE);
    gl.vertexAttribPointer(TONE, 1, gl.FLOAT, false, 0, 0);
    gl.vertexAttribDivisor(TONE, 1);
  }

  load({ count, data }: Fibres): void {
    const { gl } = this;
    this.count = count;
    gl.bindBuffer(gl.ARRAY_BUFFER, this.fibreBuffer);
    gl.bufferData(gl.ARRAY_BUFFER, data, gl.STATIC_DRAW);
  }

  tone(tones: Float32Array<ArrayBuffer>): void {
    const { gl } = this;
    gl.bindBuffer(gl.ARRAY_BUFFER, this.toneBuffer);
    gl.bufferData(gl.ARRAY_BUFFER, tones, gl.DYNAMIC_DRAW);
  }

  draw({ lens, width, height, density, time, dark }: BallFrame): void {
    const { gl } = this;
    this.fit(Math.round(width * density), Math.round(height * density));
    gl.clearColor(0, 0, 0, 0);
    gl.clear(gl.COLOR_BUFFER_BIT);
    gl.enable(gl.BLEND);
    gl.blendFunc(gl.ONE, dark ? gl.ONE : gl.ONE_MINUS_SRC_ALPHA);
    const { program, uniforms: at } = this.threads;
    gl.useProgram(program);
    gl.bindVertexArray(this.array);
    gl.uniform2f(at.uView!, width, height);
    gl.uniform2f(at.uCentre!, lens.centreX, lens.centreY);
    gl.uniform3f(at.uReach!, lens.radius, lens.halfWidth, lens.halfHeight);
    gl.uniform4f(at.uTurn!, ...lens.turn);
    gl.uniform1f(at.uRound!, lens.round);
    gl.uniform1f(at.uTime!, time);
    gl.uniform1f(at.uWidth!, FIBRE_WIDTH);
    gl.uniform1f(at.uDark!, dark ? 1 : 0);
    gl.drawArraysInstanced(gl.TRIANGLE_STRIP, 0, VERTICES, this.count);
  }

  private fit(width: number, height: number): void {
    if (this.canvas.width !== width) this.canvas.width = width;
    if (this.canvas.height !== height) this.canvas.height = height;
    this.gl.viewport(0, 0, width, height);
  }

  dispose(): void {
    const { gl } = this;
    gl.deleteProgram(this.threads.program);
    gl.deleteVertexArray(this.array);
    gl.deleteBuffer(this.fibreBuffer);
    gl.deleteBuffer(this.toneBuffer);
  }
}

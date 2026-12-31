import type { Rgb } from "@/components/nerve/spectrum";
import {
  type Curve,
  type Fibre,
  fibresOf,
  pointOn,
  type Thread,
} from "@/components/woven/thread";
import { seededRandom, seedOf } from "@/lib/seeded-random";

const STEPS = 26;
const FIBRE_WIDTH = 1.1;
const FIBRE_LIGHT = { dark: 0.42, light: 0.5 } as const;
const DEFAULT_SPREAD = 14;
const SPARKS = 3;
const TONES = { quiet: 0.18, plain: 1, lit: 1.7 } as const;
const TONE_STEP = 0.12;
const RUN_MS = 700;
const TAIL = 14;

export interface PlacedThread {
  readonly thread: Thread;
  readonly curve: Curve;
}

export interface ThreadLook {
  readonly dark: boolean;
  readonly still: boolean;
}

interface Run {
  readonly id: string;
  readonly since: number;
  readonly back: boolean;
}

const channels = (rgb: Rgb) =>
  rgb.map((value) => Math.round(value * 255)).join(" ");

/** Draws threads on a plain canvas: the fibres, the sparks that wander along them, and a light somebody sent. */
export class ThreadPainter {
  private readonly fibres = new Map<string, readonly Fibre[]>();
  private readonly tones = new Map<string, number>();
  private runs: Run[] = [];

  constructor(private readonly context: CanvasRenderingContext2D) {}

  send(id: string, back: boolean, now: number): void {
    this.runs.push({ id, since: now, back });
  }

  paint(placed: readonly PlacedThread[], look: ThreadLook, now: number): void {
    const time = look.still ? 0 : now / 1000;
    this.context.globalCompositeOperation = look.dark
      ? "lighter"
      : "source-over";
    this.context.lineWidth = FIBRE_WIDTH;
    for (const one of placed) this.paintThread(one, look, time);
    // Nothing would come to take a light away again where nothing moves.
    if (look.still) this.runs = [];
    else this.paintRuns(placed, now);
  }

  private fibresOf({ id, fibres }: Thread): readonly Fibre[] {
    const known = this.fibres.get(id);
    if (known?.length === fibres) return known;
    const drawn = fibresOf(fibres, seededRandom(seedOf(id)));
    this.fibres.set(id, drawn);
    return drawn;
  }

  private toneOf({ id, tone }: Thread, still: boolean): number {
    const wanted = TONES[tone ?? "plain"];
    const now = this.tones.get(id) ?? TONES.plain;
    const next = still ? wanted : now + (wanted - now) * TONE_STEP;
    this.tones.set(id, next);
    return next;
  }

  private paintThread(
    { thread, curve }: PlacedThread,
    { dark, still }: ThreadLook,
    time: number,
  ): void {
    const { context } = this;
    const { spread = DEFAULT_SPREAD, rgb, to } = thread;
    const colour = channels(rgb);
    const fibres = this.fibresOf(thread);
    const frays = "loose" in to;
    const tone = this.toneOf(thread, still);
    for (const fibre of fibres) {
      const light = Math.min(
        1,
        fibre.light * FIBRE_LIGHT[dark ? "dark" : "light"] * tone,
      );
      context.strokeStyle = frays
        ? this.fading(curve, colour, light)
        : `rgb(${colour} / ${light})`;
      context.beginPath();
      for (let step = 0; step <= STEPS; step++) {
        const [x, y] = pointOn(curve, spread, fibre, [step / STEPS, time]);
        if (step === 0) context.moveTo(x, y);
        else context.lineTo(x, y);
      }
      context.stroke();
    }
    if (still || frays || tone < 0.5) return;
    context.fillStyle = `rgb(${colour})`;
    fibres.slice(0, SPARKS).forEach((fibre, index) => {
      const at = (time * (0.05 + 0.02 * index) + fibre.place) % 1;
      this.dot(pointOn(curve, spread, fibre, [at, time]), 1.4);
    });
  }

  private fading(
    { points }: Curve,
    colour: string,
    light: number,
  ): CanvasGradient {
    const gradient = this.context.createLinearGradient(
      points[0],
      points[1],
      points[6],
      points[7],
    );
    gradient.addColorStop(0.15, `rgb(${colour} / ${light})`);
    gradient.addColorStop(1, `rgb(${colour} / 0)`);
    return gradient;
  }

  private dot([x, y]: readonly [number, number], radius: number): void {
    this.context.beginPath();
    this.context.arc(x, y, radius, 0, Math.PI * 2);
    this.context.fill();
  }

  private paintRuns(placed: readonly PlacedThread[], now: number): void {
    this.runs = this.runs.filter(({ since }) => now - since < RUN_MS);
    for (const { id, since, back } of this.runs) {
      const one = placed.find(({ thread }) => thread.id === id);
      const fibre = one && this.fibresOf(one.thread)[0];
      if (one === undefined || fibre === undefined) continue;
      const share = (now - since) / RUN_MS;
      const eased = share * share * (3 - 2 * share);
      this.context.fillStyle = `rgb(${channels(one.thread.rgb)} / 0.3)`;
      for (let place = 0; place < TAIL; place++) {
        const behind = Math.max(0, eased - place * 0.012);
        const at = back ? 1 - behind : behind;
        this.dot(
          pointOn(one.curve, one.thread.spread ?? DEFAULT_SPREAD, fibre, [
            at,
            now / 1000,
          ]),
          (TAIL - place) * 0.55,
        );
      }
    }
  }
}

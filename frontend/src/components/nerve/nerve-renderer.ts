import {
  glide,
  isNarrow,
  type NerveView,
  type Pose,
  poseFor,
  type Projection,
  settled,
  stretchOf,
  type Viewport,
} from "@/components/nerve/camera";
import { FOCAL } from "@/components/nerve/focal";
import { FramePace } from "@/components/nerve/frame-pace";
import { NerveClock } from "@/components/nerve/nerve-clock";
import {
  type NerveData,
  type Weave,
  weave,
} from "@/components/nerve/nerve-data";
import { NervePainter } from "@/components/nerve/nerve-painter";
import { COLUMN_STEP } from "@/components/nerve/shaders";

export interface NerveScene {
  readonly data: NerveData;
  readonly view: NerveView;
  /** The strand a reader points at. */
  readonly highlight: number | null;
  /** Read on every frame: what a page that tells a story by scrolling changes about the view. */
  readonly steer?: (viewport: Viewport) => Partial<Pose>;
}

export interface NerveLook {
  readonly dark: boolean;
  /** Reduced motion: every change lands at once and nothing drifts. */
  readonly still: boolean;
}

/** A light running along one strand, for something that was just added to it. */
export interface NerveRun {
  readonly strand: number;
  readonly fromColumn: number;
  readonly toColumn: number;
  readonly onArrival: () => void;
}

const RUN_SPEED = 15;
const STILL_TIME = 3;

export class NerveRenderer {
  private readonly painter: NervePainter;
  private scene: NerveScene;
  private look: NerveLook;
  private woven: Weave;
  private pose: Pose | null = null;
  private readonly clock = new NerveClock(STILL_TIME);
  private readonly pace = new FramePace();
  private request = 0;
  private allowed = false;
  private outgrown = true;
  private angle = 0;
  private pointer = { x: 9, y: 9, toX: 9, toY: 9, strength: 0 };
  private pluck = { x: 0, age: -1 };
  private pulse = { x: 0, strand: -1, strength: 0 };
  private run: (NerveRun & { x: number }) | null = null;

  constructor(
    private readonly canvas: HTMLCanvasElement,
    scene: NerveScene,
    look: NerveLook,
    private readonly onFrame: (projection: Projection, weave: Weave) => void,
  ) {
    this.painter = new NervePainter(canvas);
    this.scene = scene;
    this.look = look;
    this.woven = weave(scene.data, COLUMN_STEP);
    this.painter.load(this.woven);
  }

  /** Whether anybody can see the picture. While nobody can, nothing wakes it. */
  allow(allowed: boolean): void {
    if (this.allowed === allowed) return;
    this.allowed = allowed;
    if (!allowed) {
      this.sleep();
      return;
    }
    if (this.outgrown) this.fit();
    this.wake();
  }

  /** Somebody is there: the picture moves again, at its full pace. */
  stir(): void {
    this.clock.stir();
    this.wake();
  }

  show(scene: NerveScene): void {
    const changed = scene.data !== this.scene.data;
    this.scene = scene;
    if (changed) {
      this.woven = weave(scene.data, COLUMN_STEP);
      this.painter.load(this.woven);
    }
    this.stir();
  }

  dress(look: NerveLook): void {
    this.look = look;
    this.wake();
  }

  resize(): void {
    this.outgrown = true;
    if (!this.allowed) return;
    this.fit();
    this.stir();
  }

  /** The pointer in clip space: fibres lean away from it and brighten. */
  point(x: number, y: number): void {
    if (this.pointer.x > 2) {
      this.pointer.x = x;
      this.pointer.y = y;
    }
    this.pointer.toX = x;
    this.pointer.toY = y;
    this.pointer.strength = this.look.still
      ? 0
      : Math.min(1, this.pointer.strength + 0.06);
    if (!this.look.still) this.stir();
  }

  /** Strikes the nerve like a string at a place given in clip space, and tells whether anybody sees it. */
  strike(clipX: number): boolean {
    const { pose } = this;
    if (pose === null || this.look.still || !this.allowed) return false;
    const stretch = stretchOf(pose, this.woven);
    const { width, height } = this.viewport();
    const reach =
      ((clipX - pose.shiftX) * pose.eyeZ * width) / (height * FOCAL);
    const lean = pose.fan > 0.5 ? 0 : pose.eyeX * 0.35;
    this.pluck = {
      x: (pose.focusX * stretch + lean + reach) / stretch,
      age: 0,
    };
    return true;
  }

  flash(column: number, strand: number | null): void {
    this.pulse = {
      x: column * COLUMN_STEP,
      strand: strand ?? -1,
      strength: 1.2,
    };
    this.stir();
  }

  travel(run: NerveRun): void {
    if (this.look.still) {
      run.onArrival();
      return;
    }
    this.run = { ...run, x: run.fromColumn * COLUMN_STEP };
    this.stir();
  }

  dispose(): void {
    this.sleep();
    this.painter.dispose();
  }

  private wake(): void {
    if (this.request !== 0 || !this.allowed) return;
    this.pace.restart();
    this.request = requestAnimationFrame(this.tick);
  }

  private sleep(): void {
    cancelAnimationFrame(this.request);
    this.request = 0;
  }

  /** A resized canvas is blank, and it would show black until the next frame. */
  private fit(): void {
    this.outgrown = false;
    this.painter.resize(this.pace.quality);
    this.paint();
  }

  private viewport(): Viewport {
    return {
      width: this.canvas.clientWidth,
      height: Math.max(1, this.canvas.clientHeight),
    };
  }

  private readonly tick = (now: number): void => {
    this.request = requestAnimationFrame(this.tick);
    const time = now / 1000;
    const band = this.isBand();
    const calm = band || this.clock.unattended;
    const raw = this.pace.next(time, calm);
    if (raw === null) return;
    if (this.pace.slowed(raw, calm)) this.fit();
    const step = Math.min(0.05, raw);
    const moved = this.look.still ? 0 : this.clock.advance(step, band);
    const target = this.advance(step, moved);
    this.paint();
    if (this.rests(target)) this.sleep();
  };

  /** The calm strip above a page that has no picture of its own. */
  private isBand(): boolean {
    return this.scene.view.kind === "hint" && this.run === null;
  }

  private rests(target: Pose): boolean {
    const { look, clock, pose } = this;
    return (
      (look.still || clock.stopped) && pose !== null && settled(pose, target)
    );
  }

  private target(): Pose {
    const viewport = this.viewport();
    const pose = {
      ...poseFor(this.scene.view, this.woven, viewport),
      ...this.scene.steer?.(viewport),
    };
    if (this.run !== null) {
      const near = poseFor({ kind: "near", column: 0 }, this.woven, viewport);
      return {
        ...near,
        focusX: this.run.x,
        eyeX: -5,
        eyeZ: isNarrow(viewport) ? 13 : 9.5,
        shiftX: 0,
        shiftY: 0,
      };
    }
    return this.scene.highlight !== null && pose.selected === 0
      ? { ...pose, selected: 0.8 }
      : pose;
  }

  private advance(step: number, moved: number): Pose {
    this.followRun(step);
    const target = this.target();
    const pace = this.scene.view.kind === "near" ? 4.4 : 3;
    const share = this.look.still ? 1 : 1 - Math.exp(-step * pace);
    this.pose = this.pose === null ? target : glide(this.pose, target, share);
    if (this.pluck.age >= 0) {
      this.pluck.age += step;
      if (this.pluck.age > 4) this.pluck.age = -1;
    }
    this.angle += moved * 0.22;
    const { pointer } = this;
    pointer.x += (pointer.toX - pointer.x) * 0.12;
    pointer.y += (pointer.toY - pointer.y) * 0.12;
    pointer.strength *= Math.exp(-step * 0.7);
    return target;
  }

  private followRun(step: number): void {
    const { run } = this;
    if (run === null) {
      this.pulse.strength *= Math.exp(-step * 2);
      return;
    }
    this.clock.stir();
    run.x += step * RUN_SPEED;
    this.pulse = { x: run.x, strand: run.strand, strength: 1 };
    if (run.x < run.toColumn * COLUMN_STEP) return;
    this.run = null;
    run.onArrival();
  }

  private paint(): void {
    const { pose, woven, pointer } = this;
    if (pose === null) return;
    const viewport = this.viewport();
    const away = this.look.still || Math.abs(pointer.x) > 1;
    const { view, highlight } = this.scene;
    const matrix = this.painter.draw({
      pose,
      woven,
      viewport,
      time: this.clock.time,
      dark: this.look.dark,
      quality: this.pace.quality,
      angle: this.angle,
      lean: away ? { x: 0, y: 0 } : { x: pointer.x, y: pointer.y },
      pointer,
      pluck: this.pluck,
      pulse: this.pulse,
      chosen: highlight ?? (view.kind === "strand" ? view.strand : 0),
    });
    this.onFrame({ matrix, pose, viewport }, woven);
  }
}
